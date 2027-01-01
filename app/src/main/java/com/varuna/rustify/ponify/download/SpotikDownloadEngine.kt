package com.varuna.rustify.ponify.download

import android.content.Context
import android.net.Uri
import android.util.Log
import com.varuna.rustify.audio.AudioSourceRegistry
import com.varuna.rustify.audio.DownloadFormat
import com.varuna.rustify.audio.StreamRouting
import com.varuna.rustify.bridge.FullTrack
import com.varuna.rustify.bridge.SimpleAlbum
import com.varuna.rustify.bridge.SimpleArtist
import com.varuna.rustify.spotik.core.HlcClock
import com.varuna.rustify.spotik.core.LocalTrackRow
import com.varuna.rustify.spotik.core.Sets
import com.varuna.rustify.spotik.core.SpotikJson
import com.varuna.rustify.spotik.core.SpotikStore
import com.varuna.rustify.spotik.core.Track
import com.varuna.rustify.spotik.core.WantedRow
import com.varuna.rustify.spotik.core.WireOp
import com.varuna.rustify.ui.spotik.PonifyProxyMode
import java.io.File
import java.io.IOException
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import okhttp3.Call
import okhttp3.Callback
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response

data class SpotikDownloadProgress(
    val phase: String,
    val downloaded: Long = 0L,
    val total: Long? = null,
    val artist: String? = null,
    val title: String? = null,
    val source: String? = null,
    val speedBytesPerSec: Long? = null,
    val etaSeconds: Long? = null,
)

internal fun formatSpotikSourceLabel(type: String?, quality: String?): String? {
    val cleanType = type?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    val base = when (cleanType.lowercase()) {
        "youtube" -> "YouTube"
        "http" -> "HTTP"
        "torrent" -> "Torrent"
        "soulseek" -> "Soulseek"
        "local" -> "Local"
        else -> cleanType.replaceFirstChar { it.uppercase() }
    }
    val q = quality?.trim()?.takeIf { it.isNotEmpty() }?.uppercase()
    return if (q != null && cleanType.lowercase() != "youtube") "$base · $q" else base
}

enum class SpotikDownloadRunAction { SUCCESS, RETRY, FAILED, NEEDS_MANUAL, CANCELLED, SKIPPED }

data class SpotikDownloadRunResult(
    val trackId: String,
    val action: SpotikDownloadRunAction,
    val status: String,
    val errorCode: String? = null,
    val retryDelayMs: Long? = null,
)

/** Optional callback fired after a downloaded track is published to MediaStore and `SpotikStore`. */
fun interface PonifyDownloadLibraryCallback {
    suspend fun onTrackPublished(track: Track, published: SpotikPublishedFile, info: SpotikAudioInfo)
}

/** Server proxy credentials/endpoint used when downloading via `/v1/proxy/download`. */
data class PonifyProxyConfig(
    val serverUrl: String,
    val token: String,
    val mirrorUrls: List<String> = emptyList(),
)

/**
 * Queue/recipe/verification/publication state machine backed by `:spotik-core` [SpotikStore].
 * Network staging happens outside [libraryMutex]; MediaStore publication, SQLite updates and
 * outbox enqueue happen under it (single writer).
 */
class SpotikDownloadEngine(
    private val context: Context? = null,
    private val store: SpotikStore,
    private val resolver: SpotikSourceResolver,
    private val executors: SpotikDownloadExecutorRegistry,
    private val verifier: SpotikAudioVerifier,
    private val writer: SpotikMediaStoreWriter,
    private val libraryMutex: Mutex = Mutex(),
    private val hlc: HlcClock = HlcClock(),
    private val progressStore: SpotikDownloadProgressStore = SpotikDownloadProgressStore(),
    private val queueController: SpotikDownloadQueueController = SpotikDownloadQueueController(),
    private val storage: DownloadStorage = DownloadStorage(),
    private val tagWriter: SpotikTagWriter = AndroidSpotikTagWriter(),
    private val pinnedProvider: SpotikPinnedRecipeProvider = NoPinnedRecipeProvider(),
    private val coverDownloader: SpotikCoverDownloader = OkHttpSpotikCoverDownloader(),
    private val qualityProvider: () -> PonifyDownloadQuality = { PonifyDownloadQuality.BEST_AVAILABLE },
    private val proxyModeProvider: () -> PonifyProxyMode = { PonifyProxyMode.AUTO },
    private val proxyConfigProvider: () -> PonifyProxyConfig? = { null },
    private val proxyClient: OkHttpClient? = null,
    private val proxyChunkedClient: ChunkedDownloadClient? = null,
    private val webmRemuxer: (File, File) -> Boolean = YoutubeOpusRemuxer::remuxWebmToOgg,
    private val libraryCallback: PonifyDownloadLibraryCallback? = null,
    private val deviceId: String? = null,
    private val deviceIdProvider: () -> String? = { deviceId },
) : SpotikDownloadCanceller {
    internal var stagingRoot: File? = null
    internal var nowMs: () -> Long = System::currentTimeMillis
    internal var retryBaseMs: Long = 30_000L

    private val queueMutex = Mutex()
    private val downloadingCount = AtomicInteger(0)
    private val cancelRequests = ConcurrentHashMap.newKeySet<String>()
    private val perTrackQuality = ConcurrentHashMap<String, PonifyDownloadQuality>()
    private val activeProxyCalls = ConcurrentHashMap<String, Call>()
    @Volatile
    private var cachedProxyPoolKey: String? = null
    @Volatile
    private var cachedProxyPool: ProxyRelayPool? = null
    @Volatile
    private var activeTrackId: String? = null

    val activeDownloads: Int get() = downloadingCount.get()

    override fun activeCount(): Int = downloadingCount.get()

    /** Resets any stale active rows (`searching`/`downloading`/`verifying`/`importing`) to `pending`. */
    suspend fun resetStaleActiveToPending(): Int = libraryMutex.withLock {
        val active = SpotikDownloadStatusAggregator.ACTIVE_STATES
        val current = store.loadWanted()
        var reset = 0
        val updated = current.map { row ->
            if (row.state in active) {
                reset++
                row.copy(state = SpotikWantedStates.PENDING, nextAt = null, lastError = null)
            } else {
                row
            }
        }
        if (reset > 0) {
            store.replaceWanted(updated)
        }
        reset
    }

    override fun cancelActive(trackId: String): Boolean {
        val active = activeTrackId == trackId
        queueController.cancel(trackId)
        if (active || downloadingCount.get() > 0) {
            cancelRequests += trackId
            executors.cancelAll(trackId)
            activeProxyCalls.remove(trackId)?.cancel()
        }
        return active
    }

    override fun clearCancellation(trackId: String) {
        cancelRequests.remove(trackId)
    }

    override fun setTrackQuality(trackId: String, quality: PonifyDownloadQuality) {
        perTrackQuality[trackId] = quality.resolveEffective()
    }

    suspend fun processTrack(
        trackId: String,
        qualityOverride: PonifyDownloadQuality? = null,
        onProgress: (SpotikDownloadProgress) -> Unit = {},
    ): SpotikDownloadRunResult {
        val preCancelled = cancelRequests.remove(trackId) || queueController.isCancelled(trackId)
        val track = store.loadTracks().firstOrNull { it.id == trackId }
            ?: return SpotikDownloadRunResult(trackId, SpotikDownloadRunAction.SKIPPED, SpotikWantedStates.DONE)
        if (track.deleted) {
            return SpotikDownloadRunResult(trackId, SpotikDownloadRunAction.SKIPPED, SpotikWantedStates.NEEDS_MANUAL)
        }
        val wanted = store.loadWanted().firstOrNull { it.trackId == trackId }
            ?: return SpotikDownloadRunResult(trackId, SpotikDownloadRunAction.SKIPPED, SpotikWantedStates.PENDING)
        if (wanted.state == SpotikWantedStates.DONE || wanted.state == SpotikWantedStates.NEEDS_MANUAL) {
            return SpotikDownloadRunResult(trackId, SpotikDownloadRunAction.SKIPPED, wanted.state)
        }
        if (preCancelled) {
            return markCancelled(track.id, wanted)
        }
        downloadingCount.incrementAndGet()
        progressStore.started()
        progressStore.registerTrack(track)
        var result: SpotikDownloadRunResult? = null
        try {
            val artist = track.artists.filter { it.isNotBlank() }.joinToString(", ").takeIf { it.isNotEmpty() }
            val title = track.title?.takeIf { it.isNotBlank() }
            val effectiveQuality = (
                perTrackQuality[track.id]
                    ?: qualityOverride
                    ?: qualityProvider()
                ).resolveEffective()
            result = queueMutex.withLock {
                activeTrackId = track.id
                try {
                    if (cancelRequests.contains(track.id)) {
                        markCancelled(track.id, wanted)
                    } else {
                        runTrack(track, wanted, effectiveQuality) { progress ->
                            if (cancelRequests.contains(track.id)) {
                                throw CancellationException("download cancelled")
                            }
                            val enriched = progress.copy(artist = artist, title = title)
                            progressStore.update(track.id, enriched)
                            queueController.updateProgress(track.id, enriched)
                            onProgress(enriched)
                        }
                    }
                } finally {
                    if (activeTrackId == track.id) activeTrackId = null
                }
            }
            if (result.action != SpotikDownloadRunAction.RETRY) {
                perTrackQuality.remove(track.id)
            }
            return result
        } catch (error: CancellationException) {
            throw error
        } catch (error: Throwable) {
            Log.e(TAG, "processTrack fatal failure (${track.id})", error)
            val fallbackResult = runCatching {
                val now = nowMs()
                val state = SpotikDownloadStateStore.load(store, track.id)
                    ?: SpotikDownloadStateRecord(trackId = track.id, createdAt = now, updatedAt = now)
                val latestWanted = store.loadWanted().firstOrNull { it.trackId == track.id } ?: wanted
                val errorReason = error.message?.takeIf { it.isNotBlank() }
                    ?: error::class.java.simpleName
                    ?: "download_error"
                markFailed(track.id, latestWanted, state, state.cycles.coerceAtLeast(0), errorReason)
            }.getOrElse {
                SpotikDownloadRunResult(
                    trackId = track.id,
                    action = SpotikDownloadRunAction.FAILED,
                    status = SpotikWantedStates.FAILED,
                    errorCode = "download_error",
                )
            }
            result = fallbackResult
            perTrackQuality.remove(track.id)
            return fallbackResult
        } finally {
            cancelRequests.remove(trackId)
            result?.let { progressStore.recordOutcome(it.trackId, it.action, it.errorCode) }
            downloadingCount.updateAndGet { (it - 1).coerceAtLeast(0) }
            progressStore.remove(trackId)
            progressStore.finished()
            progressStore.notifyWantedChanged()
            queueController.finish(trackId)
        }
    }

    private suspend fun runTrack(
        track: Track,
        initialWanted: WantedRow,
        quality: PonifyDownloadQuality,
        onProgress: (SpotikDownloadProgress) -> Unit,
    ): SpotikDownloadRunResult {
        val localPresent = store.loadLocalTracks().values.firstOrNull {
            it.trackId == track.id && it.state == SpotikLocalTrackState.PRESENT &&
                !needsLosslessUpgrade(track, it, quality)
        }
        if (localPresent != null) {
            upsertWantedLocked(
                initialWanted.copy(
                    state = SpotikWantedStates.DONE,
                    nextAt = null,
                    lastError = null,
                )
            )
            return SpotikDownloadRunResult(
                trackId = track.id,
                action = SpotikDownloadRunAction.SKIPPED,
                status = SpotikWantedStates.DONE,
            )
        }
        val keptResult = tryStageKeptFile(track, quality)
        if (keptResult != null) {
            val published = verifyAndPublishStandalone(
                track = track,
                initialWanted = initialWanted,
                result = keptResult,
                quality = quality,
                sourceLabel = "Cache",
                onProgress = onProgress,
            )
            if (published != null) return published
            clearStaging(track.id)
        }
        val proxyMode = proxyModeProvider()
        if (proxyMode == PonifyProxyMode.ALWAYS) {
            val proxyOutcome = downloadViaProxy(track, quality, stagingDir(track.id), onProgress)
            return when (proxyOutcome) {
                is DownloadOutcome.Done -> {
                    verifyAndPublishStandalone(
                        track = track,
                        initialWanted = initialWanted,
                        result = proxyOutcome.result,
                        quality = quality,
                        sourceLabel = "Proxy",
                        onProgress = onProgress,
                    ) ?: markFailed(
                        track.id,
                        initialWanted,
                        SpotikDownloadStateRecord(trackId = track.id, createdAt = nowMs(), updatedAt = nowMs()),
                        0,
                        "decode_failed",
                    )
                }
                is DownloadOutcome.NeedsManual -> markNeedsManual(track.id, initialWanted, proxyOutcome.reason)
                is DownloadOutcome.Retry -> {
                    val state = SpotikDownloadStateStore.load(store, track.id) ?: SpotikDownloadStateRecord(
                        trackId = track.id,
                        createdAt = nowMs(),
                        updatedAt = nowMs(),
                    )
                    val nextAttempts = state.attempts.coerceAtLeast(0) + 1
                    val next = handleFailure(
                        track = track,
                        wanted = initialWanted,
                        recipeJson = initialWanted.recipeJson.orEmpty(),
                        state = state,
                        recipeIndex = state.recipeIndex,
                        attempts = nextAttempts,
                        cycles = state.cycles.coerceAtLeast(0),
                        strictRetried = false,
                        failureReason = proxyOutcome.reason,
                        clearStaging = true,
                        retryDelayMs = proxyOutcome.backoffMs,
                    )
                    next.result ?: markFailed(track.id, initialWanted, next.state, state.cycles.coerceAtLeast(0), proxyOutcome.reason)
                }
                is DownloadOutcome.Failed -> {
                    val state = SpotikDownloadStateStore.load(store, track.id) ?: SpotikDownloadStateRecord(
                        trackId = track.id,
                        createdAt = nowMs(),
                        updatedAt = nowMs(),
                    )
                    markFailed(track.id, initialWanted, state, state.cycles.coerceAtLeast(0), proxyOutcome.reason)
                }
            }
        }
        val resolution = resolver.resolve(track, quality)
        if (resolution.recipes.isEmpty()) {
            val reason = resolution.manualReason ?: REASON_NO_SOURCE
            tryFallbackProvidersAndProxy(
                track = track,
                initialWanted = initialWanted,
                quality = quality,
                proxyMode = proxyMode,
                skipRegistry = reason == "lossless_unavailable" && !hasLosslessChainProvider(),
                onProgress = onProgress,
            )?.let { return it }
            return markNeedsManual(track.id, initialWanted, reason)
        }
        val recipes = resolution.recipes
        var state = SpotikDownloadStateStore.load(store, track.id) ?: SpotikDownloadStateRecord(
            trackId = track.id,
            createdAt = nowMs(),
            updatedAt = nowMs(),
        )
        var recipeIndex = if (state.recipeIndex in recipes.indices) state.recipeIndex else 0
        var attempts = state.attempts.coerceAtLeast(0)
        var cycles = state.cycles.coerceAtLeast(0)
        var strictRetried = state.strictRetried
        var lastDisposition: RecipeDisposition? = null

        try {
            while (recipeIndex < recipes.size) {
                val recipe = recipes[recipeIndex].normalize()
                val preManual = resolver.validateForDownload(track, recipe, quality)
                if (preManual != null) {
                    lastDisposition = RecipeDisposition.Manual(preManual)
                    recipeIndex++
                    attempts = 0
                    strictRetried = false
                    clearStaging(track.id)
                    state = persistState(
                        state = state.copy(
                            recipeIndex = recipeIndex,
                            attempts = 0,
                            cycles = cycles,
                            strictRetried = false,
                            errorCode = preManual,
                            updatedAt = nowMs(),
                        ),
                        wanted = null,
                    )
                    continue
                }
                val executor = executors.executorFor(recipe.type)
                if (executor == null) {
                    lastDisposition = RecipeDisposition.Manual(REASON_MANUAL_REQUIRED)
                    recipeIndex++
                    attempts = 0
                    strictRetried = false
                    clearStaging(track.id)
                    state = persistState(
                        state = state.copy(
                            recipeIndex = recipeIndex,
                            attempts = 0,
                            cycles = cycles,
                            strictRetried = false,
                            errorCode = REASON_MANUAL_REQUIRED,
                            updatedAt = nowMs(),
                        ),
                        wanted = null,
                    )
                    continue
                }
                val recipeJson = SpotikJson.encodeToString(RecipeDto.serializer(), recipe.canonical())
                val sourceLabel = formatSpotikSourceLabel(recipe.type, recipe.quality)
                onProgress(SpotikDownloadProgress(SpotikWantedStates.SEARCHING, source = sourceLabel))
                state = persistState(
                    state = state.copy(
                        recipeIndex = recipeIndex,
                        attempts = attempts,
                        cycles = cycles,
                        strictRetried = strictRetried,
                        errorCode = null,
                        updatedAt = nowMs(),
                    ),
                    wanted = initialWanted.copy(
                        state = SpotikWantedStates.SEARCHING,
                        recipeJson = recipeJson,
                        attempts = attempts,
                        nextAt = null,
                        lastError = null,
                    ),
                )
                state = persistState(
                    state = state,
                    wanted = initialWanted.copy(
                        state = SpotikWantedStates.DOWNLOADING,
                        recipeJson = recipeJson,
                        attempts = attempts,
                        nextAt = null,
                        lastError = null,
                    ),
                )
                onProgress(SpotikDownloadProgress(SpotikWantedStates.DOWNLOADING, 0L, null, source = sourceLabel))
                val targetDir = stagingDir(track.id)
                if (!targetDir.exists() && !targetDir.mkdirs()) {
                    lastDisposition = RecipeDisposition.Failure(REASON_STORAGE_UNAVAILABLE)
                    attempts += 1
                    val next = handleFailure(
                        track = track, wanted = initialWanted, recipeJson = recipeJson,
                        state = state, recipeIndex = recipeIndex, attempts = attempts, cycles = cycles,
                        strictRetried = strictRetried, failureReason = REASON_STORAGE_UNAVAILABLE,
                        clearStaging = false,
                    )
                    state = next.state; attempts = next.attempts; recipeIndex = next.recipeIndex
                    strictRetried = next.strictRetried; next.result?.let { return it }
                    continue
                }
                val alreadyStaged = targetDir.listFiles()
                    ?.filterNot { it.name.startsWith("cover.") }
                    ?.sumOf { it.length() }
                    ?: 0L
                val remainingBytes = track.sizeBytes
                    ?.let { (it - alreadyStaged).coerceAtLeast(0L) }
                    ?: 0L
                if (!storage.hasRoomFor(remainingBytes, targetDir)) {
                    lastDisposition = RecipeDisposition.Failure(REASON_NO_SPACE)
                    attempts += 1
                    val next = handleFailure(
                        track = track, wanted = initialWanted, recipeJson = recipeJson,
                        state = state, recipeIndex = recipeIndex, attempts = attempts, cycles = cycles,
                        strictRetried = strictRetried, failureReason = REASON_NO_SPACE,
                        clearStaging = false,
                    )
                    state = next.state; attempts = next.attempts; recipeIndex = next.recipeIndex
                    strictRetried = next.strictRetried; next.result?.let { return it }
                    continue
                }
                val recipePinned = pinnedProvider.pinnedFor(track, recipe)
                var lastSpaceCheckBytes = 0L
                var lastSpaceCheckMs = nowMs()
                var lastSpeedBytes = 0L
                var lastSpeedMs = lastSpaceCheckMs
                var emaSpeed = 0.0
                var currentSpeed: Long? = null
                var currentEta: Long? = null
                val outcome = try {
                    executor.download(
                        jobId = track.id,
                        recipe = recipe,
                        pinned = recipePinned,
                        targetDir = targetDir,
                        onProgress = { downloaded, total ->
                            val now = nowMs()
                            if (downloaded - lastSpaceCheckBytes >= SPACE_CHECK_BYTES ||
                                now - lastSpaceCheckMs >= SPACE_CHECK_INTERVAL_MS
                            ) {
                                lastSpaceCheckBytes = downloaded
                                lastSpaceCheckMs = now
                                if (!storage.hasRoomFor(0L, targetDir)) throw SpotikNoSpaceException()
                            }
                            val deltaMs = now - lastSpeedMs
                            if (deltaMs >= 300L && downloaded >= lastSpeedBytes) {
                                val deltaBytes = downloaded - lastSpeedBytes
                                val instantSpeed = (deltaBytes * 1000.0) / deltaMs.toDouble()
                                emaSpeed = if (emaSpeed <= 0.0) instantSpeed else (0.3 * instantSpeed + 0.7 * emaSpeed)
                                lastSpeedBytes = downloaded
                                lastSpeedMs = now
                                val speedRounded = emaSpeed.toLong()
                                if (speedRounded > 0L) {
                                    currentSpeed = speedRounded
                                    currentEta = if (total != null && total > downloaded) {
                                        ((total - downloaded) / speedRounded).coerceAtLeast(1L)
                                    } else {
                                        null
                                    }
                                } else {
                                    currentSpeed = null
                                    currentEta = null
                                }
                            } else if (currentSpeed != null && total != null && total > downloaded) {
                                val s = currentSpeed ?: 0L
                                currentEta = if (s > 0L) ((total - downloaded) / s).coerceAtLeast(1L) else null
                            } else if (total != null && downloaded >= total) {
                                currentEta = null
                            }
                            onProgress(
                                SpotikDownloadProgress(
                                    phase = SpotikWantedStates.DOWNLOADING,
                                    downloaded = downloaded,
                                    total = total,
                                    source = sourceLabel,
                                    speedBytesPerSec = currentSpeed,
                                    etaSeconds = currentEta,
                                )
                            )
                        },
                    )
                } catch (error: CancellationException) {
                    if (cancelRequests.contains(track.id)) {
                        return markCancelled(track.id, initialWanted)
                    }
                    markPendingAfterCancel(track.id, initialWanted, recipeJson)
                    throw error
                } catch (_: SpotikNoSpaceException) {
                    DownloadOutcome.Failed(REASON_NO_SPACE)
                } catch (error: Exception) {
                    Log.w(TAG, "download executor threw (${recipe.type})", error)
                    DownloadOutcome.Retry("download_error", retryBaseMs)
                }
                if (cancelRequests.contains(track.id)) {
                    return markCancelled(track.id, initialWanted)
                }

                when (outcome) {
                    is DownloadOutcome.NeedsManual -> {
                        lastDisposition = RecipeDisposition.Manual(outcome.reason)
                        recipeIndex++
                        attempts = 0
                        strictRetried = false
                        clearStaging(track.id)
                        state = persistState(
                            state = state.copy(
                                recipeIndex = recipeIndex,
                                attempts = 0,
                                cycles = cycles,
                                strictRetried = false,
                                errorCode = outcome.reason,
                                updatedAt = nowMs(),
                            ),
                            wanted = null,
                        )
                        continue
                    }
                    is DownloadOutcome.Retry, is DownloadOutcome.Failed -> {
                        val reason = when (outcome) {
                            is DownloadOutcome.Retry -> outcome.reason
                            is DownloadOutcome.Failed -> outcome.reason
                            else -> "download_failed"
                        }
                        lastDisposition = RecipeDisposition.Failure(reason)
                        val strictReason = reason == "sha_mismatch" || reason == "size_mismatch"
                        if (strictReason && !strictRetried) {
                            clearStaging(track.id)
                            strictRetried = true
                            state = persistState(
                                state = state.copy(
                                    attempts = attempts,
                                    strictRetried = true,
                                    errorCode = reason,
                                    updatedAt = nowMs(),
                                ),
                                wanted = initialWanted.copy(
                                    state = SpotikWantedStates.PENDING,
                                    recipeJson = recipeJson,
                                    attempts = attempts,
                                    lastError = reason,
                                ),
                            )
                            continue
                        }
                        if (strictReason) attempts = MAX_ATTEMPTS else attempts += 1
                        val canFailOverToNextRecipe = !strictReason &&
                            reason != REASON_NO_SPACE &&
                            reason != REASON_STORAGE_UNAVAILABLE &&
                            recipeIndex + 1 < recipes.size
                        if (canFailOverToNextRecipe) {
                            recipeIndex++
                            attempts = 0
                            strictRetried = false
                            clearStaging(track.id)
                            state = persistState(
                                state = state.copy(
                                    recipeIndex = recipeIndex,
                                    attempts = 0,
                                    cycles = cycles,
                                    strictRetried = false,
                                    errorCode = reason,
                                    updatedAt = nowMs(),
                                ),
                                wanted = null,
                            )
                            continue
                        }
                        if (!strictReason &&
                            reason != REASON_NO_SPACE &&
                            reason != REASON_STORAGE_UNAVAILABLE &&
                            recipeIndex + 1 >= recipes.size
                        ) {
                            tryFallbackProvidersAndProxy(
                                track = track,
                                initialWanted = initialWanted,
                                quality = quality,
                                proxyMode = proxyMode,
                                skipRegistry = quality.resolveEffective() == PonifyDownloadQuality.LOSSLESS_ONLY &&
                                    !hasLosslessChainProvider(),
                                onProgress = onProgress,
                            )?.let { return it }
                        }
                        val preservePartial = !strictReason &&
                            isPreservableRetryReason(reason) &&
                            attempts < MAX_ATTEMPTS
                        val next = handleFailure(
                            track = track,
                            wanted = initialWanted,
                            recipeJson = recipeJson,
                            state = state,
                            recipeIndex = recipeIndex,
                            attempts = attempts,
                            cycles = cycles,
                            strictRetried = strictRetried,
                            failureReason = reason,
                            clearStaging = !preservePartial,
                            retryDelayMs = (outcome as? DownloadOutcome.Retry)?.backoffMs,
                        )
                        state = next.state
                        attempts = next.attempts
                        recipeIndex = next.recipeIndex
                        strictRetried = next.strictRetried
                        next.result?.let { return it }
                        continue
                    }
                    is DownloadOutcome.Done -> {
                        onProgress(
                            SpotikDownloadProgress(
                                SpotikWantedStates.VERIFYING,
                                outcome.result.sizeBytes,
                                outcome.result.sizeBytes,
                                source = sourceLabel,
                            )
                        )
                        state = persistState(
                            state = state.copy(
                                attempts = attempts,
                                recipeIndex = recipeIndex,
                                updatedAt = nowMs(),
                            ),
                            wanted = initialWanted.copy(
                                state = SpotikWantedStates.VERIFYING,
                                recipeJson = recipeJson,
                                attempts = attempts,
                                lastError = null,
                            ),
                        )
                        if (cancelRequests.contains(track.id)) {
                            return markCancelled(track.id, initialWanted)
                        }
                        val verification = verifier.verify(
                            track = track,
                            recipe = recipe,
                            result = outcome.result,
                            pinned = recipePinned,
                            quality = quality,
                        )
                        if (cancelRequests.contains(track.id)) {
                            return markCancelled(track.id, initialWanted)
                        }
                        if (!verification.ok || verification.info == null) {
                            val reason = verification.errorCode ?: "decode_failed"
                            clearStaging(track.id)
                            if (reason == "lossy_refused_lossless") {
                                lastDisposition = RecipeDisposition.Manual(reason)
                                recipeIndex++
                                attempts = 0
                                strictRetried = false
                                state = persistState(
                                    state = state.copy(
                                        recipeIndex = recipeIndex,
                                        attempts = 0,
                                        strictRetried = false,
                                        errorCode = reason,
                                        updatedAt = nowMs(),
                                    ),
                                    wanted = null,
                                )
                                continue
                            }
                            if (reason == "sha_mismatch" || reason == "size_mismatch") {
                                lastDisposition = RecipeDisposition.Failure(reason)
                                if (!strictRetried) {
                                    strictRetried = true
                                    state = persistState(
                                        state = state.copy(
                                            attempts = attempts,
                                            strictRetried = true,
                                            errorCode = reason,
                                            updatedAt = nowMs(),
                                        ),
                                        wanted = initialWanted.copy(
                                            state = SpotikWantedStates.PENDING,
                                            recipeJson = recipeJson,
                                            attempts = attempts,
                                            lastError = reason,
                                        ),
                                    )
                                    continue
                                }
                                attempts = MAX_ATTEMPTS
                            } else {
                                lastDisposition = RecipeDisposition.Failure(reason)
                                attempts += 1
                            }
                            val next = handleFailure(
                                track = track,
                                wanted = initialWanted,
                                recipeJson = recipeJson,
                                state = state,
                                recipeIndex = recipeIndex,
                                attempts = attempts,
                                cycles = cycles,
                                strictRetried = strictRetried,
                                failureReason = reason,
                                clearStaging = true,
                            )
                            state = next.state
                            attempts = next.attempts
                            recipeIndex = next.recipeIndex
                            strictRetried = next.strictRetried
                            next.result?.let { return it }
                            continue
                        }
                        val info = verification.info
                        onProgress(SpotikDownloadProgress(SpotikWantedStates.IMPORTING, info.sizeBytes, info.sizeBytes, source = sourceLabel))
                        state = persistState(
                            state = state,
                            wanted = initialWanted.copy(
                                state = SpotikWantedStates.IMPORTING,
                                recipeJson = recipeJson,
                                attempts = 0,
                                lastError = null,
                            ),
                        )
                        val cover = try {
                            coverDownloader.fetch(track, targetDir)
                        } catch (error: CancellationException) {
                            throw error
                        } catch (error: Exception) {
                            Log.w(TAG, "cover fetch failed for ${track.id}", error)
                            null
                        }
                        if (cancelRequests.contains(track.id)) {
                            return markCancelled(track.id, initialWanted)
                        }
                        val published = libraryMutex.withLock {
                            publishLocked(
                                track = track,
                                recipeJson = recipeJson,
                                result = outcome.result,
                                info = info,
                                wanted = initialWanted,
                                state = state,
                                recipeIndex = recipeIndex,
                                cycles = cycles,
                                cover = cover,
                            )
                        }
                        when (published) {
                            is SpotikPublishOutcome.Written -> {
                                clearStaging(track.id)
                                onProgress(
                                    SpotikDownloadProgress(
                                        SpotikWantedStates.DONE,
                                        published.file.sizeBytes,
                                        published.file.sizeBytes,
                                        source = sourceLabel,
                                    )
                                )
                                runCatching {
                                    libraryCallback?.onTrackPublished(track, published.file, info)
                                }.onFailure { Log.w(TAG, "onTrackPublished callback failed", it) }
                                return SpotikDownloadRunResult(
                                    trackId = track.id,
                                    action = SpotikDownloadRunAction.SUCCESS,
                                    status = SpotikWantedStates.DONE,
                                )
                            }
                            SpotikPublishOutcome.PermissionRequired -> {
                                clearStaging(track.id)
                                return markNeedsManual(track.id, initialWanted, "storage_permission_required")
                            }
                            is SpotikPublishOutcome.Failed -> {
                                clearStaging(track.id)
                                lastDisposition = RecipeDisposition.Failure(published.reason)
                                attempts += 1
                                val next = handleFailure(
                                    track = track,
                                    wanted = initialWanted,
                                    recipeJson = recipeJson,
                                    state = state,
                                    recipeIndex = recipeIndex,
                                    attempts = attempts,
                                    cycles = cycles,
                                    strictRetried = strictRetried,
                                    failureReason = published.reason,
                                    clearStaging = true,
                                )
                                state = next.state
                                attempts = next.attempts
                                recipeIndex = next.recipeIndex
                                strictRetried = next.strictRetried
                                next.result?.let { return it }
                                continue
                            }
                        }
                    }
                }
            }
            val noSpaceFailure = (lastDisposition as? RecipeDisposition.Failure)?.reason == REASON_NO_SPACE
            if (!noSpaceFailure) {
                tryFallbackProvidersAndProxy(
                    track = track,
                    initialWanted = initialWanted,
                    quality = quality,
                    proxyMode = proxyMode,
                    skipRegistry = false,
                    onProgress = onProgress,
                )?.let { return it }
            }
            return when (val disposition = lastDisposition) {
                is RecipeDisposition.Manual -> markNeedsManual(track.id, initialWanted, disposition.reason)
                is RecipeDisposition.Failure ->
                    markFailed(track.id, initialWanted, state, cycles, disposition.reason)
                null -> markFailed(track.id, initialWanted, state, cycles, "download_failed")
            }
        } catch (error: CancellationException) {
            throw error
        } catch (error: Throwable) {
            Log.w(TAG, "download engine failure (${track.id})", error)
            return markFailed(track.id, initialWanted, state, cycles, "download_error")
        }
    }

    private suspend fun tryStageKeptFile(
        track: Track,
        quality: PonifyDownloadQuality,
    ): DownloadResult? {
        val ctx = context ?: return null
        val uri = runCatching { StreamRouting.keptFile(ctx, track.id, waitMs = 0L) }.getOrNull() ?: return null
        val sourceFile = uri.path?.let(::File)?.takeIf { it.isFile && it.length() > 0L } ?: return null
        val format = DownloadFormat.sniff(sourceFile)?.extension
            ?: SpotikAudioFormatDetector.detectMagic(sourceFile)
            ?: return null
        val lossy = SpotikDownloadPolicy.isLossyFormat(format)
        val effective = quality.resolveEffective()
        val qualityOk = when (effective) {
            PonifyDownloadQuality.LOSSLESS_ONLY -> !lossy
            PonifyDownloadQuality.BEST_AVAILABLE,
            PonifyDownloadQuality.ASK_EVERY_TIME -> !lossy || !SpotikDownloadPolicy.expectsLossless(track)
            PonifyDownloadQuality.LOSSY_HIGH -> true
        }
        if (!qualityOk) return null
        val targetDir = stagingDir(track.id)
        if (!targetDir.exists() && !targetDir.mkdirs()) return null
        val staged = File(targetDir, "audio.$format")
        if (staged.exists()) staged.delete()
        return runCatching {
            sourceFile.copyTo(staged, overwrite = true)
            val sha = SpotikDigest.sha256(staged) ?: return null
            DownloadResult(
                stagingFile = staged,
                format = format,
                quality = format,
                sha256 = sha,
                sizeBytes = staged.length(),
                durationMs = 0L,
                lossy = lossy,
                recipe = RecipeDto(type = "http", quality = format),
            )
        }.getOrNull()
    }

    private fun hasLosslessChainProvider(): Boolean {
        if (AudioSourceRegistry.environment == null) return false
        return runCatching {
            AudioSourceRegistry.catalog().any { cap ->
                val maxKbps = cap.maxQualityKbps
                cap.canDownload && (maxKbps == null || maxKbps >= 1411)
            }
        }.getOrDefault(false)
    }

    private suspend fun tryFallbackProvidersAndProxy(
        track: Track,
        initialWanted: WantedRow,
        quality: PonifyDownloadQuality,
        proxyMode: PonifyProxyMode,
        skipRegistry: Boolean,
        onProgress: (SpotikDownloadProgress) -> Unit,
    ): SpotikDownloadRunResult? {
        if (!skipRegistry) {
            val registryResult = tryAudioSourceRegistryFallback(track, quality, stagingDir(track.id), onProgress)
            if (registryResult != null) {
                verifyAndPublishStandalone(
                    track = track,
                    initialWanted = initialWanted,
                    result = registryResult,
                    quality = quality,
                    sourceLabel = "AudioChain",
                    onProgress = onProgress,
                )?.let { return it }
                clearStaging(track.id)
            }
        }
        if (proxyMode == PonifyProxyMode.AUTO) {
            val proxyOutcome = downloadViaProxy(track, quality, stagingDir(track.id), onProgress)
            if (proxyOutcome is DownloadOutcome.Done) {
                verifyAndPublishStandalone(
                    track = track,
                    initialWanted = initialWanted,
                    result = proxyOutcome.result,
                    quality = quality,
                    sourceLabel = "Proxy",
                    onProgress = onProgress,
                )?.let { return it }
                clearStaging(track.id)
            }
        }
        return null
    }

    private suspend fun tryAudioSourceRegistryFallback(
        track: Track,
        quality: PonifyDownloadQuality,
        targetDir: File,
        onProgress: (SpotikDownloadProgress) -> Unit,
    ): DownloadResult? {
        if (context == null || AudioSourceRegistry.environment == null) return null
        if (!targetDir.exists() && !targetDir.mkdirs()) return null
        val tmpFile = File(targetDir, "audio.chain.tmp")
        if (tmpFile.exists()) tmpFile.delete()
        val fullTrack = FullTrack(
            id = track.id,
            name = track.title.orEmpty().ifBlank { track.id },
            artists = track.artists.map { SimpleArtist(name = it) },
            album = track.album?.takeIf { it.isNotBlank() }?.let { SimpleAlbum(name = it) },
            durationMs = (track.durationMs ?: 0L).coerceAtMost(Int.MAX_VALUE.toLong()).toInt(),
        )
        onProgress(SpotikDownloadProgress(SpotikWantedStates.SEARCHING, source = "AudioChain"))
        val chainRes = runCatching {
            AudioSourceRegistry.downloadChain().downloadTo(fullTrack, tmpFile) { pct ->
                if (pct >= 0) {
                    onProgress(
                        SpotikDownloadProgress(
                            phase = SpotikWantedStates.DOWNLOADING,
                            downloaded = pct.coerceIn(0, 100).toLong() * 10L,
                            total = 1000L,
                            source = "AudioChain",
                        )
                    )
                }
            }
        }.getOrNull()
        if (chainRes == null || chainRes.isFailure || !tmpFile.isFile || tmpFile.length() <= 0L) {
            tmpFile.delete()
            return null
        }
        val sniffed = DownloadFormat.sniff(tmpFile)
        val format = sniffed?.extension ?: SpotikAudioFormatDetector.detectMagic(tmpFile)
        if (format.isNullOrBlank()) {
            tmpFile.delete()
            return null
        }
        val lossy = SpotikDownloadPolicy.isLossyFormat(format)
        if (quality.resolveEffective() == PonifyDownloadQuality.LOSSLESS_ONLY && lossy) {
            tmpFile.delete()
            return null
        }
        val (finalFile, finalFormat) = if (format == "webm") {
            val ogg = File(targetDir, "audio.opus")
            if (ogg.exists()) ogg.delete()
            val ok = webmRemuxer(tmpFile, ogg)
            tmpFile.delete()
            if (!ok || !ogg.isFile || ogg.length() <= 0L) return null
            ogg to "opus"
        } else {
            val target = File(targetDir, "audio.$format")
            if (target.exists()) target.delete()
            if (!tmpFile.renameTo(target)) {
                tmpFile.copyTo(target, overwrite = true)
                tmpFile.delete()
            }
            target to format
        }
        val finalLossy = SpotikDownloadPolicy.isLossyFormat(finalFormat)
        if (quality.resolveEffective() == PonifyDownloadQuality.LOSSLESS_ONLY && finalLossy) {
            finalFile.delete()
            return null
        }
        val sha = SpotikDigest.sha256(finalFile) ?: return null
        return DownloadResult(
            stagingFile = finalFile,
            format = finalFormat,
            quality = finalFormat,
            sha256 = sha,
            sizeBytes = finalFile.length(),
            durationMs = 0L,
            lossy = finalLossy,
            recipe = RecipeDto(type = "http", quality = finalFormat),
        )
    }

    private fun getOrCreateProxyPool(cfg: PonifyProxyConfig): ProxyRelayPool {
        val key = "${cfg.serverUrl.trim().trimEnd('/')}|${cfg.mirrorUrls.joinToString(",")}"
        val existing = cachedProxyPool
        if (existing != null && cachedProxyPoolKey == key) return existing
        return synchronized(this) {
            val current = cachedProxyPool
            if (current != null && cachedProxyPoolKey == key) {
                current
            } else {
                ProxyRelayPool(
                    primaryUrl = cfg.serverUrl,
                    mirrorUrls = cfg.mirrorUrls,
                    nowMs = nowMs,
                ).also {
                    cachedProxyPool = it
                    cachedProxyPoolKey = key
                }
            }
        }
    }

    private suspend fun downloadViaProxy(
        track: Track,
        quality: PonifyDownloadQuality,
        targetDir: File,
        onProgress: (SpotikDownloadProgress) -> Unit,
    ): DownloadOutcome {
        val cfg = proxyConfigProvider() ?: return DownloadOutcome.NeedsManual("proxy_not_configured")
        val pool = getOrCreateProxyPool(cfg)
        if (pool.isEmpty()) return DownloadOutcome.NeedsManual("proxy_not_configured")
        val token = cfg.token.trim().takeIf { it.isNotEmpty() }
            ?: return DownloadOutcome.NeedsManual("proxy_not_configured")
        if (!targetDir.exists() && !targetDir.mkdirs()) {
            return DownloadOutcome.Failed(REASON_NO_SPACE)
        }
        val qualityParam = when (quality.resolveEffective()) {
            PonifyDownloadQuality.LOSSLESS_ONLY -> "lossless"
            PonifyDownloadQuality.LOSSY_HIGH -> "lossy"
            PonifyDownloadQuality.BEST_AVAILABLE,
            PonifyDownloadQuality.ASK_EVERY_TIME -> "best"
        }
        val sourceKey = "proxy:${track.id}:$qualityParam"
        val stem = "audio.proxy"
        val partStore = ChunkedPartStore(targetDir, stem)
        val chunked = proxyChunkedClient ?: ChunkedDownloadClient(proxyClient ?: defaultProxyClient)
        val buildProxyUrl: (String) -> String = { base ->
            base.toHttpUrlOrNull()!!
                .newBuilder()
                .addPathSegments("v1/proxy/download")
                .addQueryParameter("track_id", track.id)
                .addQueryParameter("quality", qualityParam)
                .build()
                .toString()
        }
        onProgress(SpotikDownloadProgress(SpotikWantedStates.DOWNLOADING, 0L, null, source = "Proxy"))
        return try {
            val outcome = chunked.download(
                ChunkedDownloadRequest(
                    jobId = track.id,
                    trackId = track.id,
                    sourceKey = sourceKey,
                    initialUrl = buildProxyUrl(pool.selectRelay()!!),
                    targetDir = targetDir,
                    stem = stem,
                    headers = mapOf("Authorization" to "Bearer $token"),
                    relayPool = pool,
                    relayUrlBuilder = buildProxyUrl,
                    onProgress = { downloaded, total ->
                        onProgress(
                            SpotikDownloadProgress(
                                phase = SpotikWantedStates.DOWNLOADING,
                                downloaded = downloaded,
                                total = total,
                                source = "Proxy",
                            )
                        )
                    },
                    isCancelled = { cancelRequests.contains(track.id) },
                    onCallCreated = { call -> activeProxyCalls[track.id] = call },
                    onCallFinished = { call -> activeProxyCalls.remove(track.id, call) },
                )
            )
            when (outcome) {
                is ChunkedDownloadOutcome.Done -> {
                    val tmpFile = File(targetDir, "audio.proxy.tmp")
                    partStore.moveTo(tmpFile)
                    if (!tmpFile.isFile || tmpFile.length() <= 0L) {
                        tmpFile.delete()
                        return DownloadOutcome.Failed("empty_file")
                    }
                    val sniffed = DownloadFormat.sniff(tmpFile)?.extension
                        ?: SpotikAudioFormatDetector.detectMagic(tmpFile)
                    val mimeFormat = outcome.contentType
                        ?.substringAfter('/')
                        ?.substringBefore(';')
                        ?.trim()
                        ?.lowercase(Locale.ROOT)
                    val rawFormat = sniffed ?: mimeFormat ?: "opus"
                    val isWebm = rawFormat == "webm" ||
                        outcome.contentType?.contains("webm", ignoreCase = true) == true
                    val (finalFile, format) = if (isWebm) {
                        val ogg = File(targetDir, "audio.opus")
                        if (ogg.exists()) ogg.delete()
                        val ok = webmRemuxer(tmpFile, ogg)
                        tmpFile.delete()
                        if (!ok || !ogg.isFile || ogg.length() <= 0L) {
                            return DownloadOutcome.Failed("remux_failed")
                        }
                        ogg to "opus"
                    } else {
                        val target = File(targetDir, "audio.$rawFormat")
                        if (target.exists()) target.delete()
                        if (!tmpFile.renameTo(target)) {
                            tmpFile.copyTo(target, overwrite = true)
                            tmpFile.delete()
                        }
                        target to rawFormat
                    }
                    val lossy = SpotikDownloadPolicy.isLossyFormat(format)
                    if (quality.resolveEffective() == PonifyDownloadQuality.LOSSLESS_ONLY && lossy) {
                        finalFile.delete()
                        return DownloadOutcome.NeedsManual("lossless_unavailable")
                    }
                    val sha = SpotikDigest.sha256(finalFile) ?: return DownloadOutcome.Failed("sha_error")
                    if (!outcome.proxySource.isNullOrBlank()) {
                        Log.d(TAG, "proxy download track=${track.id} source=${outcome.proxySource} format=$format")
                    }
                    DownloadOutcome.Done(
                        DownloadResult(
                            stagingFile = finalFile,
                            format = format,
                            quality = format,
                            sha256 = sha,
                            sizeBytes = finalFile.length(),
                            durationMs = 0L,
                            lossy = lossy,
                            recipe = RecipeDto(
                                type = "http",
                                url = outcome.finalUrl,
                                quality = outcome.proxySource?.takeIf { it.isNotBlank() } ?: format,
                            ),
                        )
                    )
                }
                is ChunkedDownloadOutcome.Permanent -> {
                    when (outcome.httpCode) {
                        401, 403 -> DownloadOutcome.NeedsManual("http_403")
                        404 -> DownloadOutcome.NeedsManual(REASON_NO_SOURCE)
                        else -> if (outcome.needsManual) {
                            DownloadOutcome.NeedsManual(outcome.reason)
                        } else {
                            DownloadOutcome.Failed(outcome.reason)
                        }
                    }
                }
                is ChunkedDownloadOutcome.Transient -> {
                    val reason = outcome.httpCode?.let { if (it == 429) "http_429" else "http_$it" } ?: outcome.reason
                    DownloadOutcome.Retry(reason, retryBaseMs)
                }
            }
        } catch (error: CancellationException) {
            partStore.delete()
            throw error
        } catch (_: IOException) {
            if (cancelRequests.contains(track.id) || !currentCoroutineContext().isActive) {
                partStore.delete()
                throw CancellationException("download cancelled")
            }
            DownloadOutcome.Retry("network_error", retryBaseMs)
        } finally {
            activeProxyCalls.remove(track.id)
        }
    }

    private suspend fun verifyAndPublishStandalone(
        track: Track,
        initialWanted: WantedRow,
        result: DownloadResult,
        quality: PonifyDownloadQuality,
        sourceLabel: String,
        onProgress: (SpotikDownloadProgress) -> Unit,
    ): SpotikDownloadRunResult? {
        val recipe = result.recipe.canonical()
        val recipeJson = SpotikJson.encodeToString(RecipeDto.serializer(), recipe)
        onProgress(
            SpotikDownloadProgress(
                SpotikWantedStates.VERIFYING,
                result.sizeBytes,
                result.sizeBytes,
                source = sourceLabel,
            )
        )
        val state = SpotikDownloadStateStore.load(store, track.id) ?: SpotikDownloadStateRecord(
            trackId = track.id,
            createdAt = nowMs(),
            updatedAt = nowMs(),
        )
        val verification = verifier.verify(
            track = track,
            recipe = recipe,
            result = result,
            pinned = null,
            quality = quality,
        )
        if (cancelRequests.contains(track.id)) {
            return markCancelled(track.id, initialWanted)
        }
        if (!verification.ok || verification.info == null) {
            return null
        }
        val info = verification.info
        onProgress(SpotikDownloadProgress(SpotikWantedStates.IMPORTING, info.sizeBytes, info.sizeBytes, source = sourceLabel))
        val cover = runCatching { coverDownloader.fetch(track, stagingDir(track.id)) }.getOrNull()
        if (cancelRequests.contains(track.id)) {
            return markCancelled(track.id, initialWanted)
        }
        val published = libraryMutex.withLock {
            publishLocked(
                track = track,
                recipeJson = recipeJson,
                result = result,
                info = info,
                wanted = initialWanted,
                state = state,
                recipeIndex = state.recipeIndex,
                cycles = state.cycles,
                cover = cover,
            )
        }
        return when (published) {
            is SpotikPublishOutcome.Written -> {
                clearStaging(track.id)
                onProgress(
                    SpotikDownloadProgress(
                        SpotikWantedStates.DONE,
                        published.file.sizeBytes,
                        published.file.sizeBytes,
                        source = sourceLabel,
                    )
                )
                runCatching {
                    libraryCallback?.onTrackPublished(track, published.file, info)
                }.onFailure { Log.w(TAG, "onTrackPublished callback failed", it) }
                SpotikDownloadRunResult(
                    trackId = track.id,
                    action = SpotikDownloadRunAction.SUCCESS,
                    status = SpotikWantedStates.DONE,
                )
            }
            SpotikPublishOutcome.PermissionRequired -> {
                clearStaging(track.id)
                markNeedsManual(track.id, initialWanted, "storage_permission_required")
            }
            is SpotikPublishOutcome.Failed -> null
        }
    }

    private val defaultProxyClient: OkHttpClient by lazy {
        HttpDownloadExecutor.buildStrictClient(
            SpotikHttpDownloadConfig(
                allowInsecureLocalHttp = resolver.allowInsecureLocalHttp,
                connectTimeoutMs = 15_000L,
                readTimeoutMs = 60_000L,
            )
        )
    }

    private fun needsLosslessUpgrade(
        track: Track,
        local: LocalTrackRow,
        quality: PonifyDownloadQuality,
    ): Boolean =
        quality.resolveEffective() != PonifyDownloadQuality.LOSSY_HIGH &&
            SpotikDownloadPolicy.expectsLossless(track) &&
            local.format?.let { SpotikDownloadPolicy.isLossyFormat(it) } == true

    private suspend fun handleFailure(
        track: Track,
        wanted: WantedRow,
        recipeJson: String,
        state: SpotikDownloadStateRecord,
        recipeIndex: Int,
        attempts: Int,
        cycles: Int,
        strictRetried: Boolean,
        failureReason: String,
        clearStaging: Boolean,
        retryDelayMs: Long? = null,
    ): FailureContinuation {
        if (clearStaging || attempts >= MAX_ATTEMPTS) clearStaging(track.id)
        if (attempts >= MAX_ATTEMPTS) {
            val nextIndex = recipeIndex + 1
            val updated = persistState(
                state = state.copy(
                    recipeIndex = nextIndex,
                    attempts = 0,
                    cycles = cycles,
                    strictRetried = false,
                    errorCode = failureReason,
                    updatedAt = nowMs(),
                ),
                wanted = null,
            )
            return FailureContinuation(updated, 0, nextIndex, false, null)
        }
        val computedDelay = backoffMs(attempts.coerceAtLeast(1))
        val delay = if (retryDelayMs != null && retryDelayMs > 0L) {
            maxOf(computedDelay, retryDelayMs).coerceAtMost(MAX_BACKOFF_MS)
        } else {
            computedDelay
        }
        val updated = persistState(
            state = state.copy(
                recipeIndex = recipeIndex,
                attempts = attempts,
                cycles = cycles,
                strictRetried = strictRetried,
                errorCode = failureReason,
                updatedAt = nowMs(),
            ),
            wanted = wanted.copy(
                state = SpotikWantedStates.PENDING,
                recipeJson = recipeJson,
                attempts = attempts,
                nextAt = SpotikTimeCodec.formatIsoUtc(nowMs() + delay),
                lastError = failureReason,
            ),
        )
        return FailureContinuation(
            updated,
            attempts,
            recipeIndex,
            strictRetried,
            SpotikDownloadRunResult(
                trackId = track.id,
                action = SpotikDownloadRunAction.RETRY,
                status = SpotikWantedStates.PENDING,
                errorCode = failureReason,
                retryDelayMs = delay,
            ),
        )
    }

    private data class FailureContinuation(
        val state: SpotikDownloadStateRecord,
        val attempts: Int,
        val recipeIndex: Int,
        val strictRetried: Boolean,
        val result: SpotikDownloadRunResult?,
    )

    private suspend fun publishLocked(
        track: Track,
        recipeJson: String,
        result: DownloadResult,
        info: SpotikAudioInfo,
        wanted: WantedRow,
        state: SpotikDownloadStateRecord,
        recipeIndex: Int,
        cycles: Int,
        cover: SpotikTagCover?,
    ): SpotikPublishOutcome {
        val tagsWritten = tagWriter.writeTags(result.stagingFile, track, cover)
        if (!tagsWritten) {
            Log.w(TAG, "could not write staging tags for ${track.id}")
        }
        val staging = result.stagingFile
        val finalSize = if (staging.isFile) staging.length() else 0L
        val finalSha = if (finalSize > 0L) SpotikDigest.sha256(staging) else null
        if (finalSize <= 0L || finalSha.isNullOrBlank()) {
            return SpotikPublishOutcome.Failed("staging_changed")
        }
        val previousLocal = store.localTrackByTrackId(track.id)
        val outcome = writer.publish(
            track = track,
            stagingFile = staging,
            format = info.format,
            volumeName = SpotikMediaStoreWriter.DEFAULT_VOLUME,
        )
        if (outcome !is SpotikPublishOutcome.Written) return outcome
        val published = outcome.file
        val now = nowMs()
        val nowIso = SpotikTimeCodec.formatIsoUtc(now)
        val previousState = SpotikDownloadStateStore.load(store, track.id)
        if (previousState?.localUri != null && previousState.localUri != published.contentUri) {
            writer.deleteOwnedTrack(previousState.localUri)
        }
        if (previousLocal != null && previousLocal.relPath != published.relativePath) {
            store.deleteLocalTrack(previousLocal.relPath)
        }
        val localPathFile = File(published.absolutePath)
        val local = LocalTrackRow(
            relPath = published.relativePath,
            trackId = track.id,
            absPath = published.absolutePath,
            sizeBytes = finalSize,
            mtimeMs = runCatching { localPathFile.lastModified() }.getOrDefault(now).takeIf { it > 0L } ?: now,
            sha256 = finalSha,
            format = info.format,
            durationMs = info.durationMs,
            isrc = track.isrc,
            updatedAt = nowIso,
            state = SpotikLocalTrackState.PRESENT,
            missingScans = 0,
            missingSince = null,
        )
        val fields = JsonObject(
            mapOf(
                "path" to JsonPrimitive(published.relativePath),
                "format" to JsonPrimitive(info.format),
                "size_bytes" to JsonPrimitive(finalSize),
                "sha256" to JsonPrimitive(finalSha),
                "source" to result.recipe.canonical().toCanonicalJson(),
            )
        )
        val op = WireOp(
            opId = "op-android-${UUID.randomUUID()}",
            deviceId = deviceIdProvider()?.takeIf { it.isNotBlank() },
            trackId = track.id,
            ts = hlc.next(),
            set = Sets.update(fields),
        )
        store.upsertLocalTrack(local)
        store.enqueueOutbox(op, nowIso)
        upsertWantedUnsafe(
            wanted.copy(
                relPath = published.relativePath,
                state = SpotikWantedStates.DONE,
                recipeJson = recipeJson,
                attempts = 0,
                nextAt = null,
                lastError = null,
            )
        )
        SpotikDownloadStateStore.save(
            store,
            state.copy(
                recipeIndex = recipeIndex,
                attempts = 0,
                cycles = cycles,
                strictRetried = false,
                errorCode = null,
                localUri = published.contentUri,
                sha256 = finalSha,
                format = info.format,
                resultQuality = result.quality,
                lossy = info.lossy,
                sizeBytes = finalSize,
                updatedAt = now,
            ),
        )
        val gen = SpotikDownloadStateStore.nextScanGeneration(store)
        SpotikDownloadStateStore.saveScanGeneration(store, gen)
        Log.i(
            TAG,
            "download done track=${track.id} format=${info.format} size=$finalSize lossy=${info.lossy}",
        )
        return outcome
    }

    private suspend fun markNeedsManual(
        trackId: String,
        wanted: WantedRow,
        reason: String,
    ): SpotikDownloadRunResult {
        val now = nowMs()
        val state = SpotikDownloadStateStore.load(store, trackId)
            ?: SpotikDownloadStateRecord(trackId = trackId, createdAt = now, updatedAt = now)
        clearStaging(trackId)
        persistState(
            state = state.copy(errorCode = reason, attempts = 0, strictRetried = false, updatedAt = now),
            wanted = wanted.copy(
                state = SpotikWantedStates.NEEDS_MANUAL,
                attempts = 0,
                nextAt = null,
                lastError = reason,
            ),
        )
        return SpotikDownloadRunResult(
            trackId = trackId,
            action = SpotikDownloadRunAction.NEEDS_MANUAL,
            status = SpotikWantedStates.NEEDS_MANUAL,
            errorCode = reason,
        )
    }

    private suspend fun markFailed(
        trackId: String,
        wanted: WantedRow,
        state: SpotikDownloadStateRecord,
        cycles: Int,
        reason: String,
    ): SpotikDownloadRunResult {
        val now = nowMs()
        persistState(
            state = state.copy(
                attempts = 0,
                cycles = cycles + 1,
                errorCode = reason,
                updatedAt = now,
            ),
            wanted = wanted.copy(
                state = SpotikWantedStates.FAILED,
                attempts = 0,
                nextAt = null,
                lastError = reason,
            ),
        )
        return SpotikDownloadRunResult(
            trackId = trackId,
            action = SpotikDownloadRunAction.FAILED,
            status = SpotikWantedStates.FAILED,
            errorCode = reason,
            retryDelayMs = null,
        )
    }

    private suspend fun markCancelled(
        trackId: String,
        wanted: WantedRow,
    ): SpotikDownloadRunResult {
        val now = nowMs()
        clearStaging(trackId)
        val state = SpotikDownloadStateStore.load(store, trackId)
            ?: SpotikDownloadStateRecord(trackId = trackId, createdAt = now, updatedAt = now)
        persistState(
            state = state.copy(errorCode = REASON_CANCELLED, updatedAt = now),
            wanted = wanted.copy(
                state = SpotikWantedStates.NEEDS_MANUAL,
                attempts = 0,
                nextAt = null,
                lastError = REASON_CANCELLED,
            ),
        )
        cancelRequests.remove(trackId)
        return SpotikDownloadRunResult(
            trackId = trackId,
            action = SpotikDownloadRunAction.CANCELLED,
            status = SpotikWantedStates.NEEDS_MANUAL,
            errorCode = REASON_CANCELLED,
        )
    }

    private suspend fun markPendingAfterCancel(
        trackId: String,
        wanted: WantedRow,
        recipeJson: String,
    ) {
        libraryMutex.withLock {
            val existing = store.loadWanted().firstOrNull { it.trackId == trackId } ?: wanted
            upsertWantedUnsafe(
                existing.copy(
                    state = SpotikWantedStates.PENDING,
                    recipeJson = recipeJson,
                    lastError = null,
                )
            )
        }
    }

    private suspend fun persistState(
        state: SpotikDownloadStateRecord,
        wanted: WantedRow?,
    ): SpotikDownloadStateRecord = libraryMutex.withLock {
        SpotikDownloadStateStore.save(store, state)
        if (wanted != null) upsertWantedUnsafe(wanted)
        state
    }

    private suspend fun upsertWantedLocked(row: WantedRow) = libraryMutex.withLock {
        upsertWantedUnsafe(row)
    }

    private fun upsertWantedUnsafe(row: WantedRow) {
        val existing = store.loadWanted()
        var replaced = false
        val next = existing.map { current ->
            if (current.trackId == row.trackId) {
                replaced = true
                row
            } else {
                current
            }
        }
        store.replaceWanted(if (replaced) next else next + row)
    }

    private fun isPreservableRetryReason(reason: String): Boolean =
        reason == "incomplete_download" ||
            reason == "network_error" ||
            reason == "timeout" ||
            reason == "download_error" ||
            reason == REASON_NO_SPACE ||
            reason == "rate_limited" ||
            reason == "http_429" ||
            (reason.startsWith("http_5") && reason.removePrefix("http_").toIntOrNull() in 500..599)

    private fun backoffMs(attempts: Int): Long {
        val exp = (attempts - 1).coerceIn(0, 10)
        return (retryBaseMs shl exp).coerceAtMost(MAX_BACKOFF_MS)
    }

    private fun stagingDir(trackId: String): File {
        val base = stagingRoot
            ?: context?.let { File(it.filesDir, "ponify/staging") }
            ?: File(System.getProperty("java.io.tmpdir"), "ponify/staging")
        return File(base, trackId)
    }

    private fun clearStaging(trackId: String) {
        val dir = stagingDir(trackId)
        runCatching {
            if (dir.exists()) dir.deleteRecursively()
        }.onFailure { Log.w(TAG, "could not clear staging for $trackId", it) }
    }

    companion object {
        private const val TAG = "PonifyDownload"
        const val MAX_ATTEMPTS = 3
        const val MAX_BACKOFF_MS = 30L * 60L * 1000L
        const val REASON_NO_SOURCE = "no_source_recipe"
        const val REASON_MANUAL_REQUIRED = "manual_required"
        const val REASON_NO_SPACE = "no_space"
        const val REASON_STORAGE_UNAVAILABLE = "storage_unavailable"
        const val REASON_CANCELLED = "cancelled_by_user"
        const val SPACE_CHECK_BYTES = 1024L * 1024L
        const val SPACE_CHECK_INTERVAL_MS = 1_000L
    }

    private sealed interface RecipeDisposition {
        data class Manual(val reason: String) : RecipeDisposition
        data class Failure(val reason: String) : RecipeDisposition
    }

    private class SpotikNoSpaceException : Exception("not enough space")
}
