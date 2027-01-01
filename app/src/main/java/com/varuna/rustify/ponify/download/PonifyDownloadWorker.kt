package com.varuna.rustify.ponify.download

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.ServiceInfo
import android.graphics.drawable.Icon
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.ForegroundInfo
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequest
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.varuna.rustify.ponify.PonifyRuntime
import com.varuna.rustify.spotik.core.AndroidSqliteSpotikStore
import com.varuna.rustify.spotik.core.HlcClock
import com.varuna.rustify.spotik.core.SpotikStore
import com.varuna.rustify.spotik.core.Track
import com.varuna.rustify.spotik.core.WantedRow
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Lazy, Hilt-free singleton container wiring the embedded Ponify Android downloader against
 * `:spotik-core`'s [AndroidSqliteSpotikStore].
 */
class PonifyDownloadRuntime private constructor(
    context: Context,
    val store: SpotikStore,
    private val customLibraryCallback: PonifyDownloadLibraryCallback? = null,
    private val deviceIdProvider: () -> String? = { store.getMeta("device_id") },
) {
    private val appContext = context.applicationContext
    private val isDebugBuild = (appContext.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0

    val prefs = SpotikDownloadPrefs(appContext)
    val libraryMutex = Mutex()
    val hlc = HlcClock()
    val storage = DownloadStorage()
    val progressStore = SpotikDownloadProgressStore()
    val queueController = SpotikDownloadQueueController()
    val resolver = SpotikSourceResolver(allowInsecureLocalHttp = isDebugBuild)
    val httpExecutor = HttpDownloadExecutor(
        SpotikHttpDownloadConfig(allowInsecureLocalHttp = isDebugBuild)
    )
    val youtubeExecutor = YoutubeDownloadExecutor(
        client = YoutubeDownloadExecutor.buildClient(allowInsecureLocalHttp = isDebugBuild),
        context = appContext,
    )
    val torrentEngine = LibtorrentTorrentEngine()
    val torrentExecutor = TorrentDownloadExecutor(
        engine = torrentEngine,
        client = TorrentDownloadExecutor.buildClient(allowInsecureLocalHttp = isDebugBuild),
        allowInsecureLocalHttp = isDebugBuild,
    )
    val registry = SpotikDownloadExecutorRegistry(
        mapOf(
            "http" to httpExecutor,
            "youtube" to youtubeExecutor,
            "torrent" to torrentExecutor,
        )
    )
    val verifier = SpotikAudioVerifier()
    val writer: SpotikMediaStoreWriter = AndroidSpotikMediaStoreWriter(appContext)
    val tagWriter: SpotikTagWriter = AndroidSpotikTagWriter()
    val coverDownloader: SpotikCoverDownloader = OkHttpSpotikCoverDownloader(
        client = OkHttpSpotikCoverDownloader.buildStrictClient(allowInsecureLocalHttp = isDebugBuild),
        urlPolicy = SpotikCoverUrlPolicy(allowInsecureLocalHttp = isDebugBuild),
    )
    val engine = SpotikDownloadEngine(
        context = appContext,
        store = store,
        resolver = resolver,
        executors = registry,
        verifier = verifier,
        writer = writer,
        libraryMutex = libraryMutex,
        hlc = hlc,
        progressStore = progressStore,
        queueController = queueController,
        storage = storage,
        tagWriter = tagWriter,
        pinnedProvider = NoPinnedRecipeProvider(),
        coverDownloader = coverDownloader,
        qualityProvider = prefs::getDownloadQuality,
        proxyModeProvider = prefs::getProxyMode,
        proxyConfigProvider = {
            val account = PonifyRuntime.accountStore(appContext)
            val url = account.serverUrl.trim()
            val token = account.getToken()?.trim().orEmpty()
            val mirrors = prefs.getProxyMirrorList()
            if (url.isNotEmpty() && token.isNotEmpty()) PonifyProxyConfig(url, token, mirrors) else null
        },
        libraryCallback = customLibraryCallback,
        deviceIdProvider = { deviceIdProvider() ?: store.getMeta("device_id") },
    )
    val scheduler = PonifyDownloadScheduler(
        context = appContext,
        store = store,
        libraryMutex = libraryMutex,
        progressStore = progressStore,
        queueController = queueController,
        canceller = engine,
    )

    val progress: StateFlow<Map<String, SpotikDownloadProgress>> get() = progressStore.progress
    val activeCount: StateFlow<Int> get() = progressStore.activeCount
    val summary: StateFlow<SpotikDownloadBatchSummary?> get() = progressStore.summary
    val queueSnapshot: StateFlow<SpotikDownloadQueueSnapshot> get() = queueController.snapshot

    companion object {
        @Volatile
        private var instance: PonifyDownloadRuntime? = null

        /** Returns the process-wide runtime, lazily opening [AndroidSqliteSpotikStore] if needed. */
        fun get(
            context: Context,
            storeOverride: SpotikStore? = null,
            libraryCallback: PonifyDownloadLibraryCallback? = null,
            deviceIdProvider: (() -> String?)? = null,
        ): PonifyDownloadRuntime {
            instance?.let { return it }
            return synchronized(this) {
                instance ?: run {
                    val resolvedStore = storeOverride ?: AndroidSqliteSpotikStore(context.applicationContext)
                    PonifyDownloadRuntime(
                        context = context.applicationContext,
                        store = resolvedStore,
                        customLibraryCallback = libraryCallback,
                        deviceIdProvider = deviceIdProvider ?: { resolvedStore.getMeta("device_id") },
                    ).also { instance = it }
                }
            }
        }

        /** Optional explicit initialization (e.g. from Application or Stream 2C services). */
        fun install(
            context: Context,
            store: SpotikStore,
            libraryCallback: PonifyDownloadLibraryCallback? = null,
            deviceIdProvider: (() -> String?)? = null,
        ): PonifyDownloadRuntime = synchronized(this) {
            PonifyDownloadRuntime(
                context = context.applicationContext,
                store = store,
                customLibraryCallback = libraryCallback,
                deviceIdProvider = deviceIdProvider ?: { store.getMeta("device_id") },
            ).also { instance = it }
        }
    }
}

/** Pure formatting helpers for Android 16/17 Live Updates (`Notification.ProgressStyle`). */
internal object PonifyLiveUpdateFormatter {
    private const val MAX_SHORT_CRITICAL_LENGTH = 7

    /**
     * Compact status-bar chip label (strictly <= 7 chars) for `setShortCriticalText`.
     */
    fun shortCriticalText(
        fraction: Float?,
        phase: String?,
        doneCount: Int,
        totalCount: Int,
    ): String {
        val normalizedPhase = phase?.trim()?.lowercase()
        val raw = when {
            normalizedPhase == SpotikWantedStates.SEARCHING -> "..."
            fraction != null -> "${(fraction.coerceIn(0f, 1f) * 100).toInt()}%"
            totalCount > 1 -> {
                val clampedDone = doneCount.coerceIn(0, totalCount)
                val queueLabel = "$clampedDone/$totalCount"
                if (queueLabel.length <= MAX_SHORT_CRITICAL_LENGTH) {
                    queueLabel
                } else {
                    "$clampedDone+"
                }
            }
            normalizedPhase == SpotikWantedStates.DONE -> "100%"
            else -> "..."
        }
        return raw.take(MAX_SHORT_CRITICAL_LENGTH)
    }

    /**
     * Maps downloader phase and byte fraction onto the `0..100` segmented `ProgressStyle` scale:
     * - `SEARCHING` -> `null` (indeterminate)
     * - `DOWNLOADING` -> `0..70`
     * - `VERIFYING` -> `78`
     * - `IMPORTING` -> `92`
     * - `DONE` -> `100`
     */
    fun progressStyleValue(phase: String?, fraction: Float?): Int? {
        return when (phase?.trim()?.lowercase()) {
            SpotikWantedStates.SEARCHING -> null
            SpotikWantedStates.DOWNLOADING ->
                fraction?.let { (it.coerceIn(0f, 1f) * 70f).toInt().coerceIn(0, 70) }
            SpotikWantedStates.VERIFYING -> 78
            SpotikWantedStates.IMPORTING -> 92
            SpotikWantedStates.DONE -> 100
            else -> fraction?.let { (it.coerceIn(0f, 1f) * 70f).toInt().coerceIn(0, 70) }
        }
    }

    /**
     * Human-readable shade content line, e.g. `"Скачивание · YouTube · 47% · ~14 сек"`.
     */
    fun buildContentText(
        phase: String?,
        source: String?,
        fraction: Float?,
        etaSeconds: Long?,
    ): String {
        val normalizedPhase = phase?.trim()?.lowercase()
        val phaseLabel = when (normalizedPhase) {
            SpotikWantedStates.SEARCHING -> "Поиск источника"
            SpotikWantedStates.DOWNLOADING -> "Скачивание"
            SpotikWantedStates.VERIFYING -> "Проверка"
            SpotikWantedStates.IMPORTING -> "Импорт"
            SpotikWantedStates.DONE -> "Готово"
            SpotikWantedStates.PENDING -> "В очереди"
            null, "" -> "Подготовка"
            else -> phase.trim()
        }
        val parts = mutableListOf(phaseLabel)
        source?.trim()?.takeIf { it.isNotEmpty() }?.let { parts += it }
        if (fraction != null && normalizedPhase != SpotikWantedStates.SEARCHING) {
            parts += "${(fraction.coerceIn(0f, 1f) * 100).toInt()}%"
        }
        if (etaSeconds != null && etaSeconds >= 0L) {
            parts += formatEta(etaSeconds)
        }
        return parts.joinToString(" · ")
    }

    private fun formatEta(etaSeconds: Long): String = when {
        etaSeconds < 60L -> "~$etaSeconds сек"
        etaSeconds < 3600L -> {
            val mins = etaSeconds / 60L
            val secs = etaSeconds % 60L
            if (secs == 0L) "~$mins мин" else "~$mins мин $secs сек"
        }
        else -> {
            val hours = etaSeconds / 3600L
            val mins = (etaSeconds % 3600L) / 60L
            if (mins == 0L) "~$hours ч" else "~$hours ч $mins мин"
        }
    }
}

/** Foreground `dataSync` notification builder for [PonifyDownloadWorker]. */
internal object PonifyDownloadNotification {
    const val CHANNEL_ID = "ponify_download_live"
    private const val TAG = "PonifyDownload"
    private const val CHANNEL_NAME = "Ponify Downloads"
    private const val DEFAULT_TITLE = "Downloading Ponify tracks"
    private const val NOTIFICATION_ID = 0x5702
    private const val PROGRESS_MAX = 100
    private val loggedLiveUpdateCapabilities = AtomicBoolean(false)

    fun foregroundInfo(
        context: Context,
        message: String? = null,
        fraction: Float? = null,
        trackLabel: String? = null,
        phase: String? = null,
        source: String? = null,
        etaSeconds: Long? = null,
        doneCount: Int = 0,
        totalCount: Int = 0,
    ): ForegroundInfo {
        val manager = context.getSystemService(NotificationManager::class.java)
        val channel = NotificationChannel(CHANNEL_ID, CHANNEL_NAME, NotificationManager.IMPORTANCE_DEFAULT).apply {
            setSound(null, null)
            enableVibration(false)
        }
        manager?.createNotificationChannel(channel)

        val title = trackLabel?.takeIf { it.isNotBlank() } ?: DEFAULT_TITLE
        val contentText = message?.takeIf { it.isNotBlank() }
            ?: PonifyLiveUpdateFormatter.buildContentText(phase, source, fraction, etaSeconds)
        val subText = if (totalCount > 1) {
            "${(doneCount + 1).coerceIn(1, totalCount)} из $totalCount"
        } else {
            null
        }
        val launchIntent = context.packageManager.getLaunchIntentForPackage(context.packageName)
        val contentIntent = launchIntent?.let {
            PendingIntent.getActivity(
                context,
                0,
                it,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        }

        val notification = if (Build.VERSION.SDK_INT >= 36) {
            val styleValue = PonifyLiveUpdateFormatter.progressStyleValue(phase, fraction)
            val shortText = PonifyLiveUpdateFormatter.shortCriticalText(fraction, phase, doneCount, totalCount)
            val progressStyle = Notification.ProgressStyle()
                .addProgressSegment(Notification.ProgressStyle.Segment(70))
                .addProgressSegment(Notification.ProgressStyle.Segment(15))
                .addProgressSegment(Notification.ProgressStyle.Segment(15))
                .addProgressPoint(Notification.ProgressStyle.Point(70))
                .addProgressPoint(Notification.ProgressStyle.Point(85))
                .setStyledByProgress(true)
                .setProgressTrackerIcon(
                    Icon.createWithResource(context, com.varuna.rustify.R.drawable.ic_ponify_download_stat),
                )
            if (styleValue != null) {
                progressStyle.setProgress(styleValue)
            } else {
                progressStyle.setProgressIndeterminate(true)
            }
            Notification.Builder(context, CHANNEL_ID)
                .setSmallIcon(com.varuna.rustify.R.drawable.ic_ponify_download_stat)
                .setContentTitle(title)
                .setContentText(contentText)
                .apply {
                    if (subText != null) setSubText(subText)
                    if (contentIntent != null) setContentIntent(contentIntent)
                }
                .setStyle(progressStyle)
                .setRequestPromotedOngoing(true)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setCategory(Notification.CATEGORY_PROGRESS)
                .setShortCriticalText(shortText)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .build()
                .also { built ->
                    if (loggedLiveUpdateCapabilities.compareAndSet(false, true)) {
                        Log.i(
                            TAG,
                            "live_update canPostPromoted=${manager?.canPostPromotedNotifications()} hasPromotable=${built.hasPromotableCharacteristics()}",
                        )
                    }
                }
        } else {
            val percent = ((fraction ?: 0f).coerceIn(0f, 1f) * PROGRESS_MAX).toInt()
            NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(com.varuna.rustify.R.drawable.ic_ponify_download_stat)
                .setContentTitle(title)
                .setContentText(contentText)
                .apply {
                    if (subText != null) setSubText(subText)
                    if (contentIntent != null) setContentIntent(contentIntent)
                }
                .setProgress(PROGRESS_MAX, percent, fraction == null)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setSilent(true)
                .setCategory(NotificationCompat.CATEGORY_PROGRESS)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .build()
        }
        return ForegroundInfo(
            NOTIFICATION_ID,
            notification,
            ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
        )
    }
}

enum class SpotikDownloadWorkerAction { SUCCESS, RETRY, FAILURE }

data class SpotikDownloadWorkerDecision(
    val action: SpotikDownloadWorkerAction,
    val status: String? = null,
    val errorCode: String? = null,
)

object SpotikDownloadWorkerDecider {
    fun decide(result: SpotikDownloadRunResult): SpotikDownloadWorkerDecision = when (result.action) {
        SpotikDownloadRunAction.SUCCESS, SpotikDownloadRunAction.SKIPPED ->
            SpotikDownloadWorkerDecision(SpotikDownloadWorkerAction.SUCCESS, status = result.status)
        SpotikDownloadRunAction.NEEDS_MANUAL -> SpotikDownloadWorkerDecision(
            SpotikDownloadWorkerAction.SUCCESS,
            status = SpotikWantedStates.NEEDS_MANUAL,
            errorCode = result.errorCode,
        )
        SpotikDownloadRunAction.CANCELLED -> SpotikDownloadWorkerDecision(
            SpotikDownloadWorkerAction.SUCCESS,
            status = result.status,
            errorCode = result.errorCode,
        )
        SpotikDownloadRunAction.RETRY ->
            SpotikDownloadWorkerDecision(SpotikDownloadWorkerAction.RETRY, errorCode = result.errorCode)
        SpotikDownloadRunAction.FAILED -> SpotikDownloadWorkerDecision(
            SpotikDownloadWorkerAction.FAILURE,
            status = SpotikWantedStates.FAILED,
            errorCode = result.errorCode ?: "download_failed",
        )
    }

    fun progressFraction(downloaded: Long, total: Long?): Float? =
        if (total != null && total > 0L) {
            (downloaded.toFloat() / total.toFloat()).coerceIn(0f, 1f)
        } else {
            null
        }
}

/**
 * WorkManager foreground (`dataSync`) download worker. Hilt-free: resolves its collaborators
 * lazily from [PonifyDownloadRuntime.get].
 */
class PonifyDownloadWorker(
    appContext: Context,
    workerParams: WorkerParameters,
) : CoroutineWorker(appContext, workerParams) {

    @Volatile
    private var currentJobId: String? = null
    @Volatile
    private var foregroundRefused = false
    @Volatile
    private var lastNotifiedPercent = -1
    @Volatile
    private var lastNotifiedPhase: String? = null
    @Volatile
    private var lastNotifiedEtaSeconds: Long? = null
    @Volatile
    private var lastNotifiedAtMs = 0L
    @Volatile
    private var queueDoneCount = 0
    @Volatile
    private var queueTotalCount = 0

    override suspend fun doWork(): Result {
        val runtime = PonifyDownloadRuntime.get(applicationContext)
        val trackId = inputData.getString(KEY_TRACK_ID)
        if (trackId != null) currentJobId = trackId
        runtime.progressStore.beginBatch()
        try {
            try {
                setForeground(PonifyDownloadNotification.foregroundInfo(applicationContext, null, null))
            } catch (e: IllegalStateException) {
                foregroundRefused = true
                Log.w(TAG, "could not enter foreground", e)
            }
            runCatching { runtime.writer.cleanupPending() }
                .onFailure { Log.w(TAG, "pending cleanup failed", it) }

            return if (trackId != null) {
                currentJobId = trackId
                runOne(runtime, trackId)
            } else {
                runQueue(runtime)
            }
        } catch (error: CancellationException) {
            withContext(NonCancellable) {
                currentJobId?.let { jobId ->
                    runtime.registry.cancelAll(jobId)
                    runtime.libraryMutex.withLock {
                        val rows = runtime.store.loadWanted()
                        val updated = rows.map { row ->
                            if (row.trackId == jobId &&
                                row.state != SpotikWantedStates.DONE &&
                                row.state != SpotikWantedStates.NEEDS_MANUAL &&
                                row.state != SpotikWantedStates.FAILED
                            ) {
                                row.copy(state = SpotikWantedStates.PENDING, lastError = null)
                            } else {
                                row
                            }
                        }
                        runtime.store.replaceWanted(updated)
                    }
                }
            }
            throw error
        } catch (error: Throwable) {
            if (error is CancellationException) throw error
            Log.e(TAG, "unexpected worker failure", error)
            withContext(NonCancellable) {
                val jobId = currentJobId
                if (jobId != null) {
                    runtime.registry.cancelAll(jobId)
                    runCatching {
                        runtime.libraryMutex.withLock {
                            val active = SpotikDownloadStatusAggregator.ACTIVE_STATES
                            val updated = runtime.store.loadWanted().map { row ->
                                if (row.trackId == jobId && row.state in active) {
                                    row.copy(
                                        state = SpotikWantedStates.FAILED,
                                        nextAt = null,
                                        lastError = error.message ?: error::class.java.simpleName,
                                    )
                                } else {
                                    row
                                }
                            }
                            runtime.store.replaceWanted(updated)
                        }
                    }
                } else {
                    runCatching { runtime.engine.resetStaleActiveToPending() }
                }
                runtime.progressStore.notifyWantedChanged()
            }
            return Result.failure(
                workDataOf(
                    OUTPUT_TRACK_ID to currentJobId,
                    OUTPUT_ERROR_CODE to (error.message ?: error::class.java.simpleName),
                )
            )
        } finally {
            runtime.progressStore.endBatch()
            currentJobId = null
        }
    }

    private suspend fun runOne(runtime: PonifyDownloadRuntime, trackId: String): Result {
        if (runtime.engine.activeDownloads == 0) {
            runCatching { runtime.engine.resetStaleActiveToPending() }
                .onFailure { Log.w(TAG, "stale active reset failed", it) }
        }
        queueDoneCount = 0
        queueTotalCount = 1
        val quality = inputData.getString(KEY_QUALITY)?.let(PonifyDownloadQuality::fromStorage)
        val result = processWithProgress(runtime, trackId, quality)
        return resultToWorkerResult(result)
    }

    private suspend fun processWithProgress(
        runtime: PonifyDownloadRuntime,
        trackId: String,
        qualityOverride: PonifyDownloadQuality? = null,
    ): SpotikDownloadRunResult = coroutineScope {
        val channel = Channel<SpotikDownloadProgress>(Channel.CONFLATED)
        val reporter = launch {
            for (progress in channel) reportProgress(trackId, progress)
        }
        try {
            runtime.engine.processTrack(trackId, qualityOverride = qualityOverride) { progress ->
                channel.trySend(progress)
            }
        } finally {
            channel.close()
            reporter.join()
        }
    }

    private suspend fun runQueue(runtime: PonifyDownloadRuntime): Result {
        if (runtime.engine.activeDownloads == 0) {
            runCatching { runtime.engine.resetStaleActiveToPending() }
                .onFailure { Log.w(TAG, "stale active reset failed", it) }
        }
        val quality = inputData.getString(KEY_QUALITY)?.let(PonifyDownloadQuality::fromStorage)
        val metered = isNetworkMetered(applicationContext)
        val attemptedIds = mutableSetOf<String>()
        queueDoneCount = 0
        queueTotalCount = 0
        var retry = false
        var failure: String? = null
        while (true) {
            val now = System.currentTimeMillis()
            val wanted = runtime.store.loadWanted()
            val tracksById = runtime.store.loadTracks().associateBy { it.id }
            val candidates = SpotikDownloadQueue.orderPending(wanted, now, metered, tracksById)
                .filter { it.trackId !in attemptedIds }
            if (candidates.isEmpty()) {
                if (attemptedIds.isEmpty()) {
                    scheduleUnmeteredFollowUpIfNeeded(wanted, metered, tracksById)
                    return Result.success(workDataOf(OUTPUT_STATUS to SpotikWantedStates.DONE))
                }
                break
            }
            queueTotalCount = maxOf(queueTotalCount, queueDoneCount + candidates.size)
            val stats = SpotikDownloadQueue.runPending(
                candidates = candidates,
                onStart = {
                    currentJobId = it
                    attemptedIds += it
                },
                process = { id ->
                    processWithProgress(runtime, id, quality).also {
                        queueDoneCount++
                    }
                },
            )
            if (stats.retry) retry = true
            if (stats.failure != null) failure = stats.failure
            if (stats.stoppedNoSpace) break
        }
        currentJobId = null
        val remaining = runtime.store.loadWanted()
        val remainingTracksById = runtime.store.loadTracks().associateBy { it.id }
        scheduleUnmeteredFollowUpIfNeeded(remaining, metered, remainingTracksById)
        val hasPending = SpotikDownloadQueue.hasAnyPending(remaining, metered, remainingTracksById)
        return when {
            retry || (hasPending && SpotikDownloadQueue.hasRunnablePending(remaining, System.currentTimeMillis(), metered, remainingTracksById)) ->
                Result.retry()
            remaining.any {
                it.state == SpotikWantedStates.PENDING && it.nextAt != null &&
                    !SpotikDownloadQueue.shouldDeferForMetered(it, metered, remainingTracksById[it.trackId])
            } -> Result.retry()
            else -> Result.success(
                workDataOf(
                    OUTPUT_STATUS to SpotikWantedStates.DONE,
                    OUTPUT_ERROR_CODE to failure.orEmpty(),
                )
            )
        }
    }

    private fun scheduleUnmeteredFollowUpIfNeeded(
        wanted: List<WantedRow>,
        metered: Boolean,
        tracksById: Map<String, Track> = emptyMap(),
    ): Boolean = SpotikDownloadQueueScheduler.scheduleUnmeteredFollowUp(
        workManagerProvider = { WorkManager.getInstance(applicationContext) },
        wanted = wanted,
        metered = metered,
        tracksById = tracksById,
    )

    private fun isNetworkMetered(context: Context): Boolean = runCatching {
        val cm = context.getSystemService(ConnectivityManager::class.java) ?: return@runCatching false
        val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return@runCatching false
        !caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
    }.getOrDefault(false)

    private fun resultToWorkerResult(result: SpotikDownloadRunResult): Result {
        val decision = SpotikDownloadWorkerDecider.decide(result)
        return when (decision.action) {
            SpotikDownloadWorkerAction.SUCCESS -> Result.success(
                workDataOf(
                    OUTPUT_STATUS to (decision.status ?: result.status),
                    OUTPUT_TRACK_ID to result.trackId,
                    OUTPUT_ERROR_CODE to decision.errorCode.orEmpty(),
                )
            )
            SpotikDownloadWorkerAction.RETRY -> {
                Log.w(TAG, "retry ${result.trackId} (${decision.errorCode})")
                Result.retry()
            }
            SpotikDownloadWorkerAction.FAILURE -> Result.failure(
                workDataOf(
                    OUTPUT_STATUS to SpotikWantedStates.FAILED,
                    ERROR_CODE to (decision.errorCode ?: "download_failed"),
                )
            )
        }
    }

    private suspend fun reportProgress(trackId: String, progress: SpotikDownloadProgress) {
        val total = progress.total
        val fraction = SpotikDownloadWorkerDecider.progressFraction(progress.downloaded, total)
        setProgress(
            workDataOf(
                PROGRESS_TRACK_ID to trackId,
                PROGRESS_PHASE to progress.phase,
                PROGRESS_DOWNLOADED to progress.downloaded,
                PROGRESS_TOTAL to (total ?: -1L),
                PROGRESS_FRACTION to (fraction ?: 0f),
            )
        )
        val percent = fraction?.let { (it * 100).toInt() } ?: -1
        val nowMs = System.currentTimeMillis()
        val phaseChanged = progress.phase != lastNotifiedPhase
        val percentChanged = percent != lastNotifiedPercent
        val etaChanged = progress.etaSeconds != lastNotifiedEtaSeconds
        val throttleElapsed = nowMs - lastNotifiedAtMs >= NOTIFY_THROTTLE_MS
        if (!foregroundRefused &&
            (phaseChanged || ((percentChanged || etaChanged) && (throttleElapsed || percent == 100)))
        ) {
            lastNotifiedPhase = progress.phase
            lastNotifiedPercent = percent
            lastNotifiedEtaSeconds = progress.etaSeconds
            lastNotifiedAtMs = nowMs
            try {
                val trackLabel = listOfNotNull(
                    progress.artist?.takeIf { it.isNotBlank() },
                    progress.title?.takeIf { it.isNotBlank() },
                ).joinToString(" — ").takeIf { it.isNotBlank() }
                setForeground(
                    PonifyDownloadNotification.foregroundInfo(
                        context = applicationContext,
                        message = null,
                        fraction = fraction,
                        trackLabel = trackLabel,
                        phase = progress.phase,
                        source = progress.source,
                        etaSeconds = progress.etaSeconds,
                        doneCount = queueDoneCount,
                        totalCount = queueTotalCount,
                    )
                )
            } catch (_: IllegalStateException) {
                foregroundRefused = true
            }
        }
    }

    override suspend fun getForegroundInfo(): ForegroundInfo =
        PonifyDownloadNotification.foregroundInfo(applicationContext, null, null)

    companion object {
        private const val TAG = "PonifyDownload"
        const val WORK_NAME_PREFIX = "ponify_download_"
        const val QUEUE_WORK_NAME = "ponify_download_queue"
        const val QUEUE_UNMETERED_WORK_NAME = "ponify_download_queue_unmetered"
        const val TAG_PONIFY_DOWNLOAD = "ponify_download_work"
        const val KEY_TRACK_ID = "track_id"
        const val KEY_UNMETERED = "unmetered"
        const val KEY_QUALITY = "download_quality"
        const val PROGRESS_TRACK_ID = "track_id"
        const val PROGRESS_PHASE = "phase"
        const val PROGRESS_DOWNLOADED = "downloaded"
        const val PROGRESS_TOTAL = "total"
        const val PROGRESS_FRACTION = "fraction"
        const val OUTPUT_STATUS = "status"
        const val OUTPUT_TRACK_ID = "track_id"
        const val OUTPUT_ERROR_CODE = "error_code"
        const val ERROR_CODE = "error_code"
        const val BACKOFF_SECONDS = 30L
        private const val NOTIFY_THROTTLE_MS = 1000L

        fun uniqueName(trackId: String): String = WORK_NAME_PREFIX + trackId

        fun buildRequest(
            trackId: String,
            unmetered: Boolean = false,
            quality: PonifyDownloadQuality? = null,
        ): OneTimeWorkRequest {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(if (unmetered) NetworkType.UNMETERED else NetworkType.CONNECTED)
                .setRequiresStorageNotLow(true)
                .build()
            val data = workDataOf(
                KEY_TRACK_ID to trackId,
                KEY_UNMETERED to unmetered,
                KEY_QUALITY to quality?.storageValue,
            )
            return OneTimeWorkRequestBuilder<PonifyDownloadWorker>()
                .setInputData(data)
                .setConstraints(constraints)
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, BACKOFF_SECONDS, TimeUnit.SECONDS)
                .addTag(TAG_PONIFY_DOWNLOAD)
                .build()
        }

        fun buildQueueRequest(
            unmetered: Boolean = false,
            quality: PonifyDownloadQuality? = null,
        ): OneTimeWorkRequest {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(if (unmetered) NetworkType.UNMETERED else NetworkType.CONNECTED)
                .setRequiresStorageNotLow(true)
                .build()
            val data = workDataOf(
                KEY_UNMETERED to unmetered,
                KEY_QUALITY to quality?.storageValue,
            )
            return OneTimeWorkRequestBuilder<PonifyDownloadWorker>()
                .setInputData(data)
                .setConstraints(constraints)
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, BACKOFF_SECONDS, TimeUnit.SECONDS)
                .addTag(TAG_PONIFY_DOWNLOAD)
                .build()
        }
    }
}

/** Schedules the follow-up UNMETERED queue for torrents deferred on a metered network. */
internal object SpotikDownloadQueueScheduler {
    private const val TAG = "PonifyDownload"

    fun scheduleUnmeteredFollowUp(
        workManagerProvider: () -> WorkManager,
        wanted: List<WantedRow>,
        metered: Boolean,
        tracksById: Map<String, Track> = emptyMap(),
    ): Boolean {
        if (!SpotikDownloadQueue.needsUnmeteredFollowUp(wanted, metered, tracksById)) return false
        return try {
            workManagerProvider().enqueueUniqueWork(
                PonifyDownloadWorker.QUEUE_UNMETERED_WORK_NAME,
                ExistingWorkPolicy.KEEP,
                PonifyDownloadWorker.buildQueueRequest(unmetered = true),
            )
            true
        } catch (error: Exception) {
            Log.w(TAG, "could not enqueue unmetered torrent queue", error)
            false
        }
    }
}

/** Public WorkManager scheduler used by UI/services to enqueue or cancel Ponify downloads. */
class PonifyDownloadScheduler(
    private val context: Context,
    private val store: SpotikStore,
    private val libraryMutex: Mutex,
    private val progressStore: SpotikDownloadProgressStore,
    private val queueController: SpotikDownloadQueueController,
    private val canceller: SpotikDownloadCanceller,
) {
    private val appContext = context.applicationContext

    suspend fun enqueuePendingDownloads(quality: PonifyDownloadQuality? = null) {
        val pending = store.loadWanted().filter { it.state == SpotikWantedStates.PENDING }
        if (pending.isEmpty()) return
        pending.forEach {
            canceller.clearCancellation(it.trackId)
            queueController.enqueue(it.trackId)
            if (quality != null) canceller.setTrackQuality(it.trackId, quality)
        }
        if (enqueueUniqueSmart(
                PonifyDownloadWorker.QUEUE_WORK_NAME,
                PonifyDownloadWorker.buildQueueRequest(quality = quality),
            )
        ) {
            progressStore.startNewQueueSummary()
        }
        progressStore.notifyWantedChanged()
    }

    suspend fun enqueueTrack(track: Track, quality: PonifyDownloadQuality? = null) {
        ensureWantedRow(track) ?: return
        canceller.clearCancellation(track.id)
        queueController.enqueue(track.id)
        if (quality != null) canceller.setTrackQuality(track.id, quality)
        val unmetered = false
        if (enqueueUniqueSmart(
                PonifyDownloadWorker.uniqueName(track.id),
                PonifyDownloadWorker.buildRequest(track.id, unmetered = unmetered, quality = quality),
                policyOverride = ExistingWorkPolicy.REPLACE,
            )
        ) {
            progressStore.startNewQueueSummary()
        }
        progressStore.notifyWantedChanged()
        Log.i(TAG, "enqueueTrack id=${track.id} quality=$quality")
    }

    suspend fun enqueueTracks(tracks: List<Track>, quality: PonifyDownloadQuality? = null) {
        var enqueued = 0
        for (track in tracks.distinctBy { it.id }) {
            val row = ensureWantedRow(track) ?: continue
            canceller.clearCancellation(track.id)
            queueController.enqueue(track.id)
            if (quality != null) canceller.setTrackQuality(track.id, quality)
            val unmetered = SpotikDownloadQueue.isTorrentRecipe(row.recipeJson) &&
                !SpotikDownloadQueue.hasNonTorrentAlternative(row, track) &&
                quality?.resolveEffective() != PonifyDownloadQuality.LOSSY_HIGH
            if (enqueueUniqueSmart(
                    PonifyDownloadWorker.uniqueName(track.id),
                    PonifyDownloadWorker.buildRequest(track.id, unmetered = unmetered, quality = quality),
                )
            ) {
                enqueued++
            }
        }
        if (enqueued > 0) progressStore.startNewQueueSummary()
        progressStore.notifyWantedChanged()
    }

    suspend fun cancelTrack(trackId: String) {
        val wasActive = canceller.cancelActive(trackId)
        queueController.cancel(trackId)
        runCatching {
            WorkManager.getInstance(appContext).cancelUniqueWork(PonifyDownloadWorker.uniqueName(trackId))
        }.onFailure { Log.w(TAG, "could not cancel download for $trackId", it) }
        libraryMutex.withLock {
            val rows = store.loadWanted()
            val updated = rows.map { row ->
                if (row.trackId == trackId) {
                    row.copy(
                        state = SpotikWantedStates.NEEDS_MANUAL,
                        nextAt = null,
                        lastError = SpotikDownloadEngine.REASON_CANCELLED,
                    )
                } else {
                    row
                }
            }
            store.replaceWanted(updated)
        }
        Log.d(TAG, "cancelTrack $trackId active=$wasActive")
    }

    suspend fun cancelAll() {
        queueController.cancelAll()
        runCatching {
            val wm = WorkManager.getInstance(appContext)
            wm.cancelAllWorkByTag(PonifyDownloadWorker.TAG_PONIFY_DOWNLOAD)
            wm.cancelUniqueWork(PonifyDownloadWorker.QUEUE_WORK_NAME)
            wm.cancelUniqueWork(PonifyDownloadWorker.QUEUE_UNMETERED_WORK_NAME)
        }.onFailure { Log.w(TAG, "could not cancel all downloads", it) }
        val activeIds = libraryMutex.withLock {
            val allRows = store.loadWanted()
            val active = allRows
                .filter { it.state in SpotikDownloadStatusAggregator.ACTIVE_STATES }
                .map { it.trackId }
            val remaining = allRows.filter { it.state == SpotikWantedStates.DONE }
            if (remaining.size != allRows.size) {
                store.replaceWanted(remaining)
            }
            active
        }
        activeIds.forEach { trackId -> canceller.cancelActive(trackId) }
        progressStore.startNewQueueSummary()
        progressStore.notifyWantedChanged()
    }

    private suspend fun ensureWantedRow(track: Track): WantedRow? = libraryMutex.withLock {
        if (track.deleted) return@withLock null
        val recipeJson = track.source?.let { RecipeDto.canonicalJsonString(it) }
            ?: track.altSources.firstNotNullOfOrNull { RecipeDto.canonicalJsonString(it) }
            ?: return@withLock null
        val relPath = track.path?.takeIf { it.isNotBlank() }
            ?: SpotikMediaStorePlanner.plan(track, track.format ?: "flac").relativePath
        val row = WantedRow(
            trackId = track.id,
            relPath = relPath,
            state = SpotikWantedStates.PENDING,
            recipeJson = recipeJson,
            attempts = 0,
            nextAt = null,
            lastError = null,
        )
        val existing = store.loadWanted()
        var replaced = false
        val updated = existing.map { current ->
            if (current.trackId == track.id) {
                replaced = true
                row
            } else {
                current
            }
        }
        store.replaceWanted(if (replaced) updated else updated + row)
        row
    }

    private fun enqueueUniqueSmart(
        workName: String,
        request: OneTimeWorkRequest,
        policyOverride: ExistingWorkPolicy? = null,
    ): Boolean = try {
        val wm = WorkManager.getInstance(appContext)
        val policy = policyOverride ?: run {
            val existingState = runCatching {
                wm.getWorkInfosForUniqueWork(workName).get().firstOrNull()?.state
            }.getOrNull()
            if (existingState == null || existingState == WorkInfo.State.RUNNING) {
                ExistingWorkPolicy.KEEP
            } else {
                ExistingWorkPolicy.REPLACE
            }
        }
        wm.enqueueUniqueWork(workName, policy, request)
        true
    } catch (error: Exception) {
        Log.w(TAG, "could not enqueue $workName", error)
        false
    }

    companion object {
        private const val TAG = "PonifyDownload"
    }
}
