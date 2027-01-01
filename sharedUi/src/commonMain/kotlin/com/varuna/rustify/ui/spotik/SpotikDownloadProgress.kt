package com.varuna.rustify.ui.spotik

import com.varuna.rustify.platform.SpotikMode
import kotlin.math.roundToInt
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull

/** Fetcher stdout event categories we parse for the download banner. */
enum class PonifyFetcherEventKind {
    RUN_START,
    TRACK_START,
    PROGRESS,
    HTTP_DOWNLOADED,
    TAGS_WRITTEN,
    TRACK_IMPORTED,
    ATTEMPT_FAILED,
    MANUAL_REQUIRED,
    SUMMARY,
    EXIT,
}

data class PonifyFetcherEvent(
    val kind: PonifyFetcherEventKind,
    val trackKey: String? = null,
    val recipeType: String? = null,
    val message: String? = null,
    val error: String? = null,
    val processed: Int? = null,
    val done: Int? = null,
    val needsManual: Int? = null,
    val failed: Int? = null,
    val retryScheduled: Int? = null,
    val exitCode: Int? = null,
    val downloadedBytes: Long? = null,
    val totalBytes: Long? = null,
    val percent: Int? = null,
    val speedBytesPerSec: Long? = null,
    val etaSeconds: Long? = null,
)

enum class PonifyDownloadErrorKind {
    YOUTUBE_BOT,
    QBIT_NOT_CONFIGURED,
    SOULSEEK_NOT_CONFIGURED,
    TORRENT_NO_PEERS,
    TORRENT_METADATA_TIMEOUT,
    TORRENT_DOWNLOAD_TIMEOUT,
    YOUTUBE_RATE_LIMITED,
    YOUTUBE_NOT_FOUND,
    YOUTUBE_UNAVAILABLE,
    HTTP_403,
    NETWORK_ERROR,
    TIMEOUT,
    NO_SPACE,
    LOSSLESS_UNAVAILABLE,
    MANUAL_REQUIRED,
    CANCELLED,
    UNKNOWN,
}

private val json = Json { ignoreUnknownKeys = true; isLenient = true }
private val urlQueryRegex = Regex("""(https?://[^\s?]+)\?[^\s]*""")
private val bearerRegex = Regex("""(?i)\bbearer\s+\S+""")
private val secretRegex = Regex("""(?i)\b(?:token|access_token|refresh_token|password|secret|authorization)\s*[=:]\s*[^\s,;]+""")

/** Sanitize arbitrary fetcher/UI error text: strip URL queries and secret-looking values, cap length. */
fun sanitizePonifyDownloadError(raw: String?): String? {
    if (raw.isNullOrBlank()) return null
    var s = raw.replace('\r', ' ').replace('\n', ' ').replace(Regex("\\s+"), " ").trim()
    s = s.replace(urlQueryRegex, "$1?<скрыто>")
    s = s.replace(bearerRegex, "<скрыто>")
    s = s.replace(secretRegex, "<скрыто>")
    if (s.length > 320) s = s.take(317).trimEnd() + "..."
    return s.takeIf { it.isNotBlank() }
}

/** Classify a raw fetcher/error string into a human-actionable error kind. */
fun classifyPonifyDownloadError(raw: String?): PonifyDownloadErrorKind {
    val s = raw.orEmpty().lowercase()
    if (s.isBlank()) return PonifyDownloadErrorKind.UNKNOWN
    return when {
        "cancelled" in s || "canceled" in s || "отмен" in s -> PonifyDownloadErrorKind.CANCELLED
        "sign in to confirm" in s || "not a bot" in s || "cookies" in s || "bot check" in s -> PonifyDownloadErrorKind.YOUTUBE_BOT
        "qbittorrent" in s || "qbt." in s || "qbt_" in s || "qbit" in s -> PonifyDownloadErrorKind.QBIT_NOT_CONFIGURED
        "slskd" in s || "soulseek" in s || "peer" in s && "не настроен" in s -> PonifyDownloadErrorKind.SOULSEEK_NOT_CONFIGURED
        "torrent_no_peers" in s -> PonifyDownloadErrorKind.TORRENT_NO_PEERS
        "torrent_metadata_timeout" in s -> PonifyDownloadErrorKind.TORRENT_METADATA_TIMEOUT
        "torrent_download_timeout" in s -> PonifyDownloadErrorKind.TORRENT_DOWNLOAD_TIMEOUT
        "youtube_rate_limited" in s -> PonifyDownloadErrorKind.YOUTUBE_RATE_LIMITED
        "youtube_not_found" in s -> PonifyDownloadErrorKind.YOUTUBE_NOT_FOUND
        "youtube_unavailable" in s -> PonifyDownloadErrorKind.YOUTUBE_UNAVAILABLE
        "http_403" in s -> PonifyDownloadErrorKind.HTTP_403
        "network_error" in s -> PonifyDownloadErrorKind.NETWORK_ERROR
        "timeout" in s || "timed out" in s -> PonifyDownloadErrorKind.TIMEOUT
        "no_space" in s || "no space" in s -> PonifyDownloadErrorKind.NO_SPACE
        "lossless_unavailable" in s -> PonifyDownloadErrorKind.LOSSLESS_UNAVAILABLE
        "manual_required" in s || "needs_manual" in s || "требует ручного разбора" in s ||
            "нет рецептов" in s || "unsupported" in s || "recipe \"local\"" in s -> PonifyDownloadErrorKind.MANUAL_REQUIRED
        else -> PonifyDownloadErrorKind.UNKNOWN
    }
}

/** `[00:01.00] text` etc. parser for fetcher JSON log line into a typed progress event. */
fun parsePonifyFetcherLine(rawLine: String): PonifyFetcherEvent? {
    val line = rawLine.trim().removePrefix("fetcher ").trim()
    if (line.isEmpty()) return null
    if (line.startsWith("fetcher_exit")) {
        val code = Regex("""code=(-?\d+)""").find(line)?.groupValues?.getOrNull(1)?.toIntOrNull()
        return PonifyFetcherEvent(PonifyFetcherEventKind.EXIT, exitCode = code)
    }
    if (line.startsWith("fetcher_run")) return PonifyFetcherEvent(PonifyFetcherEventKind.RUN_START)
    val start = line.indexOf('{')
    if (start < 0) return null
    val obj = runCatching { json.parseToJsonElement(line.substring(start)) as? JsonObject }.getOrNull() ?: return null
    fun str(key: String): String? = (obj[key] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }
    fun int(key: String): Int? = (obj[key] as? JsonPrimitive)?.intOrNull
    fun long(key: String): Long? = (obj[key] as? JsonPrimitive)?.longOrNull
    val msg = str("msg") ?: return null
    val key = str("isrc") ?: str("id")
    val recipe = str("recipe_type")
    return when {
        msg == "ponify-fetcher запуск" -> PonifyFetcherEvent(PonifyFetcherEventKind.RUN_START, message = msg)
        msg == "старт загрузки" -> PonifyFetcherEvent(
            PonifyFetcherEventKind.TRACK_START, trackKey = key, recipeType = recipe, message = msg,
        )
        msg == "прогресс загрузки" -> PonifyFetcherEvent(
            PonifyFetcherEventKind.PROGRESS,
            trackKey = key,
            recipeType = recipe,
            message = msg,
            downloadedBytes = long("downloaded_bytes"),
            totalBytes = long("total_bytes"),
            percent = int("percent"),
            speedBytesPerSec = long("speed_bps"),
            etaSeconds = long("eta_sec"),
        )
        msg.contains("http") && msg.contains("скачан") -> PonifyFetcherEvent(
            PonifyFetcherEventKind.HTTP_DOWNLOADED, trackKey = key, recipeType = recipe, message = msg,
        )
        msg == "теги записаны" -> PonifyFetcherEvent(
            PonifyFetcherEventKind.TAGS_WRITTEN, trackKey = key, recipeType = recipe, message = msg,
        )
        msg == "трек импортирован" -> PonifyFetcherEvent(
            PonifyFetcherEventKind.TRACK_IMPORTED,
            trackKey = key,
            recipeType = recipe,
            message = msg,
            error = str("error"),
        )
        msg == "ошибка попытки, возврат в очередь с backoff" || msg == "рецепт исчерпал попытки" ->
            PonifyFetcherEvent(
                PonifyFetcherEventKind.ATTEMPT_FAILED,
                trackKey = key,
                recipeType = recipe,
                message = msg,
                error = str("error") ?: str("last_error"),
            )
        msg == "трек требует ручного разбора" || msg.startsWith("трек помечен needs_manual") ->
            PonifyFetcherEvent(
                PonifyFetcherEventKind.MANUAL_REQUIRED,
                trackKey = key,
                recipeType = recipe,
                message = msg,
                error = str("reason") ?: str("error") ?: msg,
            )
        msg == "проход завершён" -> PonifyFetcherEvent(
            PonifyFetcherEventKind.SUMMARY,
            message = msg,
            processed = int("processed"),
            done = int("done"),
            needsManual = int("needs_manual"),
            failed = int("failed"),
            retryScheduled = int("retry_scheduled"),
        )
        else -> null
    }
}

/** Lookup map for matching fetcher log ids/ISRCs to manifest track metadata. */
fun ponifyTrackLookup(tracks: List<PonifyTrackInfo>): Map<String, PonifyTrackInfo> {
    val out = HashMap<String, PonifyTrackInfo>()
    for (t in tracks) {
        fun put(key: String?) {
            key?.trim()?.takeIf { it.isNotEmpty() }?.let {
                out.putIfAbsent(it.lowercase(), t)
                out.putIfAbsent(it.uppercase(), t)
            }
        }
        put(t.id)
        put(t.isrc)
        t.isrc?.let { put("trk_$it") }
    }
    return out
}

private fun lookupTrack(lookup: Map<String, PonifyTrackInfo>, key: String?): PonifyTrackInfo? {
    if (key.isNullOrBlank()) return null
    return lookup[key] ?: lookup[key.lowercase()] ?: lookup[key.uppercase()]
}

private fun formatFetcherSourceLabel(raw: String?): String? {
    val s = raw?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    return when (s.lowercase()) {
        "youtube" -> "YouTube"
        "http" -> "HTTP"
        "torrent" -> "Torrent"
        "soulseek" -> "Soulseek"
        "local" -> "Local"
        else -> s.replaceFirstChar { it.uppercase() }
    }
}

private fun upsertDownloadItem(
    items: List<PonifyDownloadItem>,
    trackId: String,
    title: String,
    artist: String,
    update: (PonifyDownloadItem?) -> PonifyDownloadItem,
): List<PonifyDownloadItem> {
    val idx = items.indexOfFirst { it.trackId == trackId }
    return if (idx >= 0) {
        val next = items.toMutableList()
        next[idx] = update(next[idx])
        next
    } else {
        items + update(
            PonifyDownloadItem(
                trackId = trackId,
                title = title,
                artist = artist,
            ),
        )
    }
}

/** Pure reducer for fetcher events -> live download progress. */
fun reducePonifyDownloadProgress(
    current: PonifyDownloadProgress,
    event: PonifyFetcherEvent,
    lookup: Map<String, PonifyTrackInfo> = emptyMap(),
    nowMs: Long = 0L,
): PonifyDownloadProgress {
    fun withError(base: PonifyDownloadProgress, raw: String?): PonifyDownloadProgress {
        if (base.lastError != null) return base
        val detail = sanitizePonifyDownloadError(raw) ?: return base
        val kind = classifyPonifyDownloadError(raw)
        return base.copy(
            lastError = detail,
            lastErrorCode = kind.name,
            lastErrorHint = detail,
        )
    }
    fun updateItemForEvent(
        items: List<PonifyDownloadItem>,
        track: PonifyTrackInfo?,
        transform: (PonifyDownloadItem) -> PonifyDownloadItem,
    ): List<PonifyDownloadItem> {
        val key = track?.id ?: event.trackKey?.takeIf { it.isNotBlank() } ?: return items
        val title = track?.title?.takeIf { it.isNotBlank() } ?: key
        val artist = track?.artists?.filter { it.isNotBlank() }?.joinToString(", ").orEmpty()
        return upsertDownloadItem(items, key, title, artist) { existing ->
            val base = existing ?: PonifyDownloadItem(trackId = key, title = title, artist = artist)
            transform(
                base.copy(
                    title = if (base.title.isBlank() || base.title == key) title else base.title,
                    artist = if (base.artist.isBlank()) artist else base.artist,
                ),
            )
        }
    }
    return when (event.kind) {
        PonifyFetcherEventKind.RUN_START -> current
        PonifyFetcherEventKind.TRACK_START -> {
            val t = lookupTrack(lookup, event.trackKey)
            val src = formatFetcherSourceLabel(event.recipeType)
            val nextItems = updateItemForEvent(current.items, t) { item ->
                item.copy(
                    phase = PonifyDownloadItemPhase.DOWNLOADING,
                    source = src ?: item.source,
                )
            }
            if (t != null || event.trackKey != null) {
                current.copy(
                    currentTrackId = t?.id ?: event.trackKey ?: current.currentTrackId,
                    currentTitle = t?.title ?: current.currentTitle,
                    currentArtist = t?.artists?.joinToString(", ")?.takeIf { it.isNotBlank() } ?: current.currentArtist,
                    items = nextItems,
                )
            } else current.copy(items = nextItems)
        }
        PonifyFetcherEventKind.PROGRESS -> {
            val t = lookupTrack(lookup, event.trackKey)
            val src = formatFetcherSourceLabel(event.recipeType)
            val dl = event.downloadedBytes?.takeIf { it >= 0L }
            val tot = event.totalBytes?.takeIf { it > 0L }
            val spd = event.speedBytesPerSec?.takeIf { it > 0L }
            val pctProgress = when {
                event.percent != null && event.percent >= 0 -> (event.percent.coerceIn(0, 100) / 100f)
                dl != null && tot != null && tot > 0L -> (dl.toFloat() / tot.toFloat()).coerceIn(0f, 1f)
                else -> null
            }
            val nextItems = updateItemForEvent(current.items, t) { item ->
                val nextDownloaded = dl ?: item.downloadedBytes
                val nextTotal = tot ?: item.totalBytes
                val nextSpeed = spd ?: item.speedBytesPerSec
                val nextProgress = pctProgress ?: item.progress
                val nextEta = event.etaSeconds?.takeIf { it >= 0L }
                    ?: if (nextTotal != null && nextTotal > nextDownloaded && nextSpeed != null && nextSpeed > 0L) {
                        (nextTotal - nextDownloaded) / nextSpeed
                    } else {
                        item.etaSeconds
                    }
                item.copy(
                    phase = PonifyDownloadItemPhase.DOWNLOADING,
                    progress = nextProgress,
                    downloadedBytes = nextDownloaded,
                    totalBytes = nextTotal,
                    speedBytesPerSec = nextSpeed,
                    etaSeconds = nextEta,
                    source = src ?: item.source,
                )
            }
            if (t != null || event.trackKey != null) {
                current.copy(
                    currentTrackId = t?.id ?: event.trackKey ?: current.currentTrackId,
                    currentTitle = t?.title ?: current.currentTitle,
                    currentArtist = t?.artists?.joinToString(", ")?.takeIf { it.isNotBlank() } ?: current.currentArtist,
                    items = nextItems,
                )
            } else current.copy(items = nextItems)
        }
        PonifyFetcherEventKind.HTTP_DOWNLOADED -> {
            val t = lookupTrack(lookup, event.trackKey)
            val nextItems = updateItemForEvent(current.items, t) { item ->
                item.copy(
                    phase = PonifyDownloadItemPhase.TAGGING,
                    progress = 0.75f,
                    source = formatFetcherSourceLabel(event.recipeType) ?: item.source,
                )
            }
            if (t != null || event.trackKey != null) {
                current.copy(
                    currentTrackId = t?.id ?: event.trackKey ?: current.currentTrackId,
                    currentTitle = t?.title ?: current.currentTitle,
                    currentArtist = t?.artists?.joinToString(", ")?.takeIf { it.isNotBlank() } ?: current.currentArtist,
                    items = nextItems,
                )
            } else current.copy(items = nextItems)
        }
        PonifyFetcherEventKind.TAGS_WRITTEN -> {
            val t = lookupTrack(lookup, event.trackKey)
            val nextItems = updateItemForEvent(current.items, t) { item ->
                item.copy(
                    phase = PonifyDownloadItemPhase.IMPORTING,
                    progress = 0.9f,
                    source = formatFetcherSourceLabel(event.recipeType) ?: item.source,
                )
            }
            if (t != null || event.trackKey != null) {
                current.copy(
                    currentTrackId = t?.id ?: event.trackKey ?: current.currentTrackId,
                    currentTitle = t?.title ?: current.currentTitle,
                    currentArtist = t?.artists?.joinToString(", ")?.takeIf { it.isNotBlank() } ?: current.currentArtist,
                    items = nextItems,
                )
            } else current.copy(items = nextItems)
        }
        PonifyFetcherEventKind.TRACK_IMPORTED -> {
            val t = lookupTrack(lookup, event.trackKey)
            val nextItems = updateItemForEvent(current.items, t) { item ->
                item.copy(
                    phase = PonifyDownloadItemPhase.DONE,
                    progress = 1f,
                    error = null,
                    source = formatFetcherSourceLabel(event.recipeType) ?: item.source,
                )
            }
            current.copy(
                running = true,
                total = current.total.coerceAtLeast(1),
                done = current.done + 1,
                processed = current.processed + 1,
                currentTrackId = t?.id ?: current.currentTrackId,
                currentTitle = t?.title ?: current.currentTitle,
                currentArtist = t?.artists?.joinToString(", ")?.takeIf { it.isNotBlank() } ?: current.currentArtist,
                items = nextItems,
            )
        }
        PonifyFetcherEventKind.ATTEMPT_FAILED -> {
            val t = lookupTrack(lookup, event.trackKey)
            val err = sanitizePonifyDownloadError(event.error ?: event.message)
            val nextItems = updateItemForEvent(current.items, t) { item ->
                item.copy(
                    phase = PonifyDownloadItemPhase.FAILED,
                    error = err,
                    source = formatFetcherSourceLabel(event.recipeType) ?: item.source,
                )
            }
            val next = current.copy(
                running = true,
                total = current.total.coerceAtLeast(1),
                failed = current.failed + 1,
                processed = current.processed + 1,
                items = nextItems,
            )
            withError(next, event.error ?: event.message)
        }
        PonifyFetcherEventKind.MANUAL_REQUIRED -> {
            val t = lookupTrack(lookup, event.trackKey)
            val err = sanitizePonifyDownloadError(event.error ?: event.message)
            val nextItems = updateItemForEvent(current.items, t) { item ->
                item.copy(
                    phase = PonifyDownloadItemPhase.NEEDS_MANUAL,
                    error = err,
                    source = formatFetcherSourceLabel(event.recipeType) ?: item.source,
                )
            }
            val next = current.copy(
                running = true,
                total = current.total.coerceAtLeast(1),
                needsManual = current.needsManual + 1,
                processed = current.processed + 1,
                items = nextItems,
            )
            withError(next, event.error ?: event.message)
        }
        PonifyFetcherEventKind.SUMMARY -> {
            val done = event.done ?: current.done
            val manual = event.needsManual ?: current.needsManual
            val failed = (event.failed ?: 0) + (event.retryScheduled ?: 0)
            val processed = event.processed ?: (done + manual + failed)
            val total = if (current.total > 0) current.total else processed
            current.copy(
                total = total,
                processed = processed,
                done = done,
                failed = failed,
                needsManual = manual,
            )
        }
        PonifyFetcherEventKind.EXIT -> current.copy(
            running = false,
            finishedAt = current.finishedAt ?: nowMs.takeIf { it > 0L } ?: com.varuna.rustify.platform.currentTimeMillis(),
        )
    }
}

/** Formats the desktop window title dynamically from live download progress. */
fun formatDesktopWindowTitle(
    progress: PonifyDownloadProgress,
    baseTitle: String = SpotikMode.APP_NAME,
): String {
    if (!progress.running) return baseTitle
    val total = progress.total.coerceAtLeast(progress.items.size)
    if (total <= 0) return "$baseTitle · Загрузка..."
    val completed = (progress.done + progress.failed + progress.needsManual).coerceAtLeast(0)
    val currentIndex = (completed + if (completed < total) 1 else 0).coerceIn(1, total)
    val activeItem = progress.items.firstOrNull { it.trackId == progress.currentTrackId }
        ?: progress.items.firstOrNull { it.phase == PonifyDownloadItemPhase.DOWNLOADING }
    val pct = ((activeItem?.progress ?: progress.progress) * 100f).roundToInt().coerceIn(0, 100)
    val eta = activeItem?.etaSeconds?.takeIf { it >= 0L }
    val detail = if (eta != null) {
        val etaText = if (eta >= 60L) "${eta / 60L}м ${eta % 60L}с" else "${eta}с"
        "$pct% · ~$etaText"
    } else {
        "$pct%"
    }
    return "$baseTitle · Загрузка $currentIndex/$total ($detail)"
}
