package com.varuna.rustify.ponify.download

import com.varuna.rustify.spotik.core.Track
import com.varuna.rustify.spotik.core.WantedRow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** Optional display metadata for the track currently being downloaded. */
data class SpotikDownloadTrackInfo(
    val artist: String? = null,
    val title: String? = null,
)

/** Outcome counters for the latest download queue/session. */
data class SpotikDownloadBatchSummary(
    val done: Int = 0,
    val failed: Int = 0,
    val needsManual: Int = 0,
    val firstErrorCode: String? = null,
    val firstErrorTrackId: String? = null,
    val errors: List<SpotikDownloadErrorItem> = emptyList(),
) {
    val total: Int get() = done + failed + needsManual
}

data class SpotikDownloadErrorItem(
    val trackId: String,
    val code: String,
)

data class SpotikDownloadBannerState(
    val visible: Boolean = false,
    val running: Boolean = false,
    val completed: Boolean = false,
    val currentTrackId: String? = null,
    val currentArtist: String? = null,
    val currentTitle: String? = null,
    val currentPhase: String? = null,
    val currentProgress: Float? = null,
    val total: Int = 0,
    val processed: Int = 0,
    val done: Int = 0,
    val failed: Int = 0,
    val needsManual: Int = 0,
    val pending: Int = 0,
    val errors: List<SpotikDownloadErrorItem> = emptyList(),
    val firstErrorCode: String? = null,
    val firstErrorTrackId: String? = null,
    val summaryDone: Int = 0,
    val summaryFailed: Int = 0,
    val summaryNeedsManual: Int = 0,
    val summaryFirstErrorCode: String? = null,
    val summaryFirstErrorTrackId: String? = null,
)

/** In-process download progress/engine state observed by the UI. */
class SpotikDownloadProgressStore {
    private val _progress = MutableStateFlow<Map<String, SpotikDownloadProgress>>(emptyMap())
    val progress: StateFlow<Map<String, SpotikDownloadProgress>> = _progress.asStateFlow()

    private val _activeCount = MutableStateFlow(0)
    val activeCount: StateFlow<Int> = _activeCount.asStateFlow()

    private val _trackInfo = MutableStateFlow<Map<String, SpotikDownloadTrackInfo>>(emptyMap())
    val trackInfo: StateFlow<Map<String, SpotikDownloadTrackInfo>> = _trackInfo.asStateFlow()

    private val _summary = MutableStateFlow<SpotikDownloadBatchSummary?>(null)
    val summary: StateFlow<SpotikDownloadBatchSummary?> = _summary.asStateFlow()

    private val _summaryDismissed = MutableStateFlow(false)
    val summaryDismissed: StateFlow<Boolean> = _summaryDismissed.asStateFlow()

    private val _revision = MutableStateFlow(0L)
    val revision: StateFlow<Long> = _revision.asStateFlow()

    private var batchDepth = 0
    private val lock = Any()

    fun notifyWantedChanged() {
        _revision.update { it + 1L }
    }

    fun update(trackId: String, progress: SpotikDownloadProgress) {
        _progress.update { current -> current + (trackId to progress) }
    }

    fun remove(trackId: String) {
        _progress.update { current -> current - trackId }
        _trackInfo.update { current -> current - trackId }
    }

    fun started() {
        _activeCount.update { (it + 1).coerceAtLeast(0) }
    }

    fun finished() {
        _activeCount.update { (it - 1).coerceAtLeast(0) }
    }

    fun registerTrack(track: Track) {
        val info = SpotikDownloadTrackInfo(
            artist = track.artists.filter { it.isNotBlank() }.joinToString(", ").takeIf { it.isNotEmpty() },
            title = track.title?.takeIf { it.isNotBlank() },
        )
        _trackInfo.update { current -> current + (track.id to info) }
    }

    fun startNewQueueSummary() = synchronized(lock) {
        _summary.value = null
        _summaryDismissed.value = false
    }

    fun beginBatch() = synchronized(lock) {
        batchDepth++
        if (batchDepth == 1 && _summaryDismissed.value) {
            _summary.value = null
            _summaryDismissed.value = false
        }
    }

    fun endBatch() = synchronized(lock) {
        batchDepth = (batchDepth - 1).coerceAtLeast(0)
        if (batchDepth == 0 && _activeCount.value == 0 && _progress.value.isEmpty()) {
            _trackInfo.value = emptyMap()
        }
    }

    fun recordOutcome(trackId: String, action: SpotikDownloadRunAction, errorCode: String? = null) =
        synchronized(lock) {
            if (batchDepth == 0 && (_summary.value == null || _summaryDismissed.value)) {
                _summary.value = null
                _summaryDismissed.value = false
            }
            val current = _summary.value ?: SpotikDownloadBatchSummary()
            fun addError(base: SpotikDownloadBatchSummary): SpotikDownloadBatchSummary {
                val code = errorCode?.takeIf { it.isNotBlank() } ?: return base
                val item = SpotikDownloadErrorItem(trackId, code)
                val list = if (base.errors.any { it.trackId == trackId && it.code == code }) base.errors
                else (base.errors + item).takeLast(MAX_SUMMARY_ERRORS)
                return base.copy(
                    firstErrorCode = base.firstErrorCode ?: code,
                    firstErrorTrackId = base.firstErrorTrackId ?: trackId,
                    errors = list,
                )
            }
            val next = when (action) {
                SpotikDownloadRunAction.SUCCESS, SpotikDownloadRunAction.SKIPPED ->
                    current.copy(done = current.done + 1)
                SpotikDownloadRunAction.FAILED ->
                    addError(current.copy(failed = current.failed + 1))
                SpotikDownloadRunAction.NEEDS_MANUAL ->
                    addError(current.copy(needsManual = current.needsManual + 1))
                SpotikDownloadRunAction.RETRY, SpotikDownloadRunAction.CANCELLED -> current
            }
            _summary.value = next
        }

    fun dismissSummary() = synchronized(lock) {
        _summaryDismissed.value = true
    }

    companion object {
        private const val MAX_SUMMARY_ERRORS = 20
    }
}

/** Pure aggregation of wanted rows, live engine progress and the last batch summary. */
object SpotikDownloadStatusAggregator {
    val ACTIVE_STATES = setOf(
        SpotikWantedStates.SEARCHING,
        SpotikWantedStates.DOWNLOADING,
        SpotikWantedStates.VERIFYING,
        SpotikWantedStates.IMPORTING,
    )

    fun progressFraction(downloaded: Long, total: Long?): Float? =
        total?.takeIf { it > 0L }?.let { (downloaded.toFloat() / it.toFloat()).coerceIn(0f, 1f) }

    fun build(
        wanted: List<WantedRow>,
        progress: Map<String, SpotikDownloadProgress>,
        activeCount: Int,
        tracksById: Map<String, Track>,
        trackInfo: Map<String, SpotikDownloadTrackInfo> = emptyMap(),
        summary: SpotikDownloadBatchSummary? = null,
        summaryDismissed: Boolean = false,
    ): SpotikDownloadBannerState {
        val done = wanted.count { it.state == SpotikWantedStates.DONE }
        val failed = wanted.count { it.state == SpotikWantedStates.FAILED }
        val needsManual = wanted.count { it.state == SpotikWantedStates.NEEDS_MANUAL }
        val pending = wanted.count { it.state == SpotikWantedStates.PENDING }
        val activeWanted = wanted.filter { it.state in ACTIVE_STATES }
        val activeProgress = progress.filterValues { it.phase in ACTIVE_STATES }
        val running = activeCount > 0 || activeProgress.isNotEmpty()

        val currentProgressEntry = progress.entries.firstOrNull { it.value.phase == SpotikWantedStates.DOWNLOADING }
            ?: activeProgress.entries.firstOrNull()
            ?: progress.entries.firstOrNull()
        val currentTrackId = currentProgressEntry?.key
            ?: if (running) {
                activeWanted.firstOrNull()?.trackId
                    ?: wanted.firstOrNull { it.state == SpotikWantedStates.PENDING }?.trackId
            } else {
                null
            }
        val currentProgress = currentProgressEntry?.value
        val currentTrack = currentTrackId?.let(tracksById::get)
        val info = currentTrackId?.let(trackInfo::get)
        val artist = currentProgress?.artist
            ?: info?.artist
            ?: currentTrack?.artists?.filter { it.isNotBlank() }?.joinToString(", ")?.takeIf { it.isNotEmpty() }
        val title = currentProgress?.title
            ?: info?.title
            ?: currentTrack?.title?.takeIf { it.isNotBlank() }
        val currentPhase = currentProgress?.phase
            ?: activeWanted.firstOrNull { it.trackId == currentTrackId }?.state
            ?: if (currentTrackId != null) SpotikWantedStates.PENDING else null
        val fraction = currentProgress?.let {
            progressFraction(it.downloaded, it.total)
                ?: if (it.phase == SpotikWantedStates.VERIFYING ||
                    it.phase == SpotikWantedStates.IMPORTING
                ) 1f else null
        }

        val errors = summary?.errors.orEmpty()
        val summaryActive = summary != null && summary.total > 0
        val completed = !running && summaryActive && !summaryDismissed
        val visible = running || completed
        return SpotikDownloadBannerState(
            visible = visible,
            running = running,
            completed = completed,
            currentTrackId = currentTrackId,
            currentArtist = artist,
            currentTitle = title,
            currentPhase = currentPhase,
            currentProgress = fraction,
            total = wanted.size,
            processed = done + failed + needsManual,
            done = done,
            failed = failed,
            needsManual = needsManual,
            pending = pending,
            errors = errors,
            firstErrorCode = summary?.firstErrorCode ?: errors.firstOrNull()?.code,
            firstErrorTrackId = summary?.firstErrorTrackId ?: errors.firstOrNull()?.trackId,
            summaryDone = summary?.done ?: 0,
            summaryFailed = summary?.failed ?: 0,
            summaryNeedsManual = summary?.needsManual ?: 0,
            summaryFirstErrorCode = summary?.firstErrorCode,
            summaryFirstErrorTrackId = summary?.firstErrorTrackId,
        )
    }
}
