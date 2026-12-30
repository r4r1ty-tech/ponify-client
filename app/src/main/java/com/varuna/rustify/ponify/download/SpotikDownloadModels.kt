package com.varuna.rustify.ponify.download

import com.varuna.rustify.spotik.core.Track
import java.io.File

/** Download quality policy for Ponify tracks. */
enum class PonifyDownloadQuality(val storageValue: String) {
    ASK_EVERY_TIME("ask_every_time"),
    BEST_AVAILABLE("best_available"),
    LOSSLESS_ONLY("lossless_only"),
    LOSSY_HIGH("lossy_high");

    fun resolveEffective(): PonifyDownloadQuality =
        if (this == ASK_EVERY_TIME) BEST_AVAILABLE else this

    companion object {
        fun fromStorage(raw: String?): PonifyDownloadQuality =
            when (raw?.trim()?.lowercase()) {
                "ask", "ask_every_time" -> ASK_EVERY_TIME
                "best", "best_available" -> BEST_AVAILABLE
                "lossless", "lossless_only" -> LOSSLESS_ONLY
                "lossy", "lossy_high" -> LOSSY_HIGH
                else -> entries.firstOrNull {
                    it.storageValue.equals(raw?.trim(), ignoreCase = true) ||
                        it.name.equals(raw?.trim(), ignoreCase = true)
                } ?: ASK_EVERY_TIME
            }
    }
}

typealias SpotikDownloadQuality = PonifyDownloadQuality

data class DownloadResult(
    val stagingFile: File,
    val format: String,
    val quality: String?,
    val sha256: String,
    val sizeBytes: Long,
    val durationMs: Long,
    val lossy: Boolean,
    val recipe: RecipeDto,
)

sealed interface DownloadOutcome {
    data class Done(val result: DownloadResult) : DownloadOutcome
    data class NeedsManual(val reason: String) : DownloadOutcome
    data class Retry(val reason: String, val backoffMs: Long) : DownloadOutcome
    data class Failed(val reason: String) : DownloadOutcome
}

interface SpotikDownloadExecutor {
    val type: String

    suspend fun download(
        jobId: String,
        recipe: RecipeDto,
        pinned: PinnedRecipe?,
        targetDir: File,
        onProgress: (downloaded: Long, total: Long?) -> Unit,
    ): DownloadOutcome

    /** Cancels only this executor's job with [jobId]; unknown or foreign ids are a no-op. */
    fun cancel(jobId: String)
}

/** Addressable cancellation of an active/queued engine job. */
interface SpotikDownloadCanceller {
    fun cancelActive(trackId: String): Boolean
    fun clearCancellation(trackId: String) = Unit
    fun activeCount(): Int = 0
    fun setTrackQuality(trackId: String, quality: PonifyDownloadQuality) = Unit
}

/** Registry of source executors keyed by recipe type (`http`, `youtube`, `torrent`). */
class SpotikDownloadExecutorRegistry(
    private val executors: Map<String, SpotikDownloadExecutor>,
) {
    fun executorFor(type: String): SpotikDownloadExecutor? =
        executors[type.trim().lowercase()]

    fun cancel(type: String, jobId: String) {
        executorFor(type)?.cancel(jobId)
    }

    fun cancelAll(jobId: String) {
        executors.values.forEach { it.cancel(jobId) }
    }
}

/** Placeholder executor for manual-only sources (e.g. soulseek). */
class UnsupportedDownloadExecutor(
    override val type: String,
    private val reason: String = "manual_required",
) : SpotikDownloadExecutor {
    override suspend fun download(
        jobId: String,
        recipe: RecipeDto,
        pinned: PinnedRecipe?,
        targetDir: File,
        onProgress: (downloaded: Long, total: Long?) -> Unit,
    ): DownloadOutcome = DownloadOutcome.NeedsManual(reason)

    override fun cancel(jobId: String) = Unit
}

/** Runtime-only source of pinned recipe context; never persisted. */
interface SpotikPinnedRecipeProvider {
    fun pinnedFor(track: Track, recipe: RecipeDto): PinnedRecipe?
}

class NoPinnedRecipeProvider : SpotikPinnedRecipeProvider {
    override fun pinnedFor(track: Track, recipe: RecipeDto): PinnedRecipe? = null
}
