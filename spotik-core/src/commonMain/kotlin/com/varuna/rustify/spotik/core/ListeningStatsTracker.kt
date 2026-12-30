package com.varuna.rustify.spotik.core

import kotlinx.coroutines.CancellationException
import kotlin.concurrent.Volatile

/**
 * Offline-first listening stats tracker backed by [SpotikStore] (SQLite v4 `listening_events`).
 *
 * When [statsEnabled] is `false`, nothing is written locally and nothing is sent to the server.
 */
class ListeningStatsTracker(
    private val store: SpotikStore,
    private val api: ListeningStatsApi? = null,
    private val serverUrlProvider: () -> String? = { null },
    private val tokenProvider: () -> String? = { null },
    private val nowMs: () -> Long = ::spotikNowMs,
    private val minSegmentMs: Long = DEFAULT_MIN_SEGMENT_MS,
    private val batchSize: Int = DEFAULT_BATCH_SIZE,
) {
    @Volatile
    private var seqCounter: Long = 0L

    var statsEnabled: Boolean
        get() = store.isStatsEnabled()
        set(value) {
            store.setStatsEnabled(value)
        }

    /**
     * Records a listening segment if [statsEnabled] is true and [listenedMs] >= [minSegmentMs].
     * Always persists locally with `synced = false` first, then attempts a best-effort flush.
     */
    suspend fun recordSegment(
        trackId: String,
        title: String? = null,
        artists: List<String> = emptyList(),
        album: String? = null,
        genres: List<String> = emptyList(),
        startedAt: String? = null,
        listenedMs: Long,
        durationMs: Long? = null,
        completed: Boolean = false,
        sourceContext: String? = null,
        eventId: String? = null,
    ): Boolean {
        if (!statsEnabled) return false
        if (listenedMs < minSegmentMs) return false
        val tsMs = nowMs()
        val id = eventId ?: generateEventId(tsMs, trackId)
        val event = ListeningEvent(
            eventId = id,
            trackId = trackId,
            title = title,
            artists = artists,
            album = album,
            genres = genres,
            startedAt = startedAt ?: formatIsoUtc(tsMs),
            listenedMs = listenedMs,
            durationMs = durationMs,
            completed = completed,
            sourceContext = sourceContext,
            synced = false,
        )
        store.recordListeningEvent(event)
        flushPending()
        return true
    }

    /**
     * Sends pending (`synced = false`) events to `POST /v1/stats/events` and marks them
     * `synced = true` on success. Transient failures keep rows pending for a later retry.
     */
    suspend fun flushPending(
        serverUrl: String? = serverUrlProvider(),
        token: String? = tokenProvider(),
    ): Int {
        if (!statsEnabled) return 0
        val client = api ?: return 0
        val url = serverUrl?.takeIf { it.isNotBlank() } ?: return 0
        val tok = token?.takeIf { it.isNotBlank() } ?: return 0
        val pending = store.pendingListeningEvents(limit = batchSize)
        if (pending.isEmpty()) return 0
        return try {
            client.postEvents(url, tok, pending)
            store.markListeningEventsSynced(pending.map { it.eventId })
            pending.size
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            0
        }
    }

    /** Aggregates listening events stored locally for [period]. */
    fun localSummary(period: StatsPeriod = StatsPeriod.ALL, limit: Int = 50): ListeningStatsSummary {
        val now = nowMs()
        val sinceMs = period.windowMs?.let { now - it }
        val events = store.loadListeningEvents(sinceMs = sinceMs, untilMs = null)
        return aggregate(period, events, limit)
    }

    /** Fetches aggregated listening statistics from the server. */
    suspend fun fetchServerSummary(
        period: StatsPeriod = StatsPeriod.DAYS_30,
        serverUrl: String? = serverUrlProvider(),
        token: String? = tokenProvider(),
    ): ListeningStatsSummary {
        val client = api ?: throw IllegalStateException("ListeningStatsApi is not configured")
        val url = serverUrl?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("server URL is not configured")
        val tok = token?.takeIf { it.isNotBlank() }
            ?: throw SpotikApiException(401, "unauthorized", "token is not configured")
        return client.fetchServerSummary(url, tok, period)
    }

    /** Clears local listening history and optionally sends `DELETE /v1/stats/events` to the server. */
    suspend fun clearStats(
        serverUrl: String? = serverUrlProvider(),
        token: String? = tokenProvider(),
        includeServer: Boolean = false,
    ) {
        store.clearListeningEvents()
        if (includeServer) {
            val client = api ?: return
            val url = serverUrl?.takeIf { it.isNotBlank() } ?: return
            val tok = token?.takeIf { it.isNotBlank() } ?: return
            client.clearServerStats(url, tok)
        }
    }

    private fun generateEventId(tsMs: Long, trackId: String): String {
        val seq = ++seqCounter
        return "evt_${tsMs}_${seq}_${trackId.hashCode().toUInt()}"
    }

    companion object {
        const val DEFAULT_MIN_SEGMENT_MS: Long = 5_000L
        const val DEFAULT_BATCH_SIZE: Int = 200

        /** Pure-Kotlin aggregation helper matching server `store.GetStatsSummary` output shape. */
        fun aggregate(
            period: StatsPeriod,
            events: List<ListeningEvent>,
            limit: Int = 50,
        ): ListeningStatsSummary {
            val cap = limit.coerceAtLeast(1)
            var totalMs = 0L

            class TrackAcc(
                val trackId: String,
                var title: String = "",
                var artists: List<String> = emptyList(),
                var album: String = "",
                var plays: Long = 0L,
                var ms: Long = 0L,
            )

            class NameAcc(val name: String, var plays: Long = 0L, var ms: Long = 0L)

            val byTrack = LinkedHashMap<String, TrackAcc>()
            val byArtist = LinkedHashMap<String, NameAcc>()
            val byAlbum = LinkedHashMap<String, NameAcc>()
            val byGenre = LinkedHashMap<String, NameAcc>()

            for (ev in events) {
                totalMs += ev.listenedMs

                val cleanArtists = ev.artists.map { it.trim() }.filter { it.isNotEmpty() }
                val cleanAlbum = ev.album?.trim().orEmpty()
                val cleanTitle = ev.title?.trim().orEmpty()

                val tr = byTrack.getOrPut(ev.trackId) {
                    TrackAcc(
                        trackId = ev.trackId,
                        title = cleanTitle,
                        artists = cleanArtists,
                        album = cleanAlbum,
                    )
                }
                if (tr.title.isEmpty() && cleanTitle.isNotEmpty()) tr.title = cleanTitle
                if (tr.artists.isEmpty() && cleanArtists.isNotEmpty()) tr.artists = cleanArtists
                if (tr.album.isEmpty() && cleanAlbum.isNotEmpty()) tr.album = cleanAlbum
                tr.plays += 1L
                tr.ms += ev.listenedMs

                for (artist in cleanArtists.distinct()) {
                    val ar = byArtist.getOrPut(artist) { NameAcc(artist) }
                    ar.plays += 1L
                    ar.ms += ev.listenedMs
                }

                if (cleanAlbum.isNotEmpty()) {
                    val al = byAlbum.getOrPut(cleanAlbum) { NameAcc(cleanAlbum) }
                    al.plays += 1L
                    al.ms += ev.listenedMs
                }

                for (genre in ev.genres.map { it.trim() }.filter { it.isNotEmpty() }.distinct()) {
                    val ge = byGenre.getOrPut(genre) { NameAcc(genre) }
                    ge.plays += 1L
                    ge.ms += ev.listenedMs
                }
            }

            val topTracks = byTrack.values
                .sortedWith(
                    compareByDescending<TrackAcc> { it.ms }
                        .thenByDescending { it.plays }
                        .thenBy { it.trackId },
                )
                .take(cap)
                .map {
                    TopTrackStat(
                        trackId = it.trackId,
                        title = it.title,
                        artists = it.artists,
                        album = it.album,
                        plays = it.plays,
                        listenedMs = it.ms,
                    )
                }

            fun Map<String, NameAcc>.top(): List<TopNameStat> = values
                .sortedWith(
                    compareByDescending<NameAcc> { it.ms }
                        .thenByDescending { it.plays }
                        .thenBy { it.name },
                )
                .take(cap)
                .map { TopNameStat(name = it.name, plays = it.plays, listenedMs = it.ms) }

            return ListeningStatsSummary(
                period = period.key,
                totalListenedMs = totalMs,
                totalPlays = events.size.toLong(),
                topTracks = topTracks,
                topArtists = byArtist.top(),
                topAlbums = byAlbum.top(),
                topGenres = byGenre.top(),
                byDevice = emptyList(),
            )
        }

        /** Formats epoch milliseconds as UTC ISO-8601 (`YYYY-MM-DDTHH:mm:ss.SSSZ`) without JVM APIs. */
        fun formatIsoUtc(epochMs: Long): String {
            val totalSeconds = floorDiv(epochMs, 1_000L)
            val millis = floorMod(epochMs, 1_000L).toInt()
            val days = floorDiv(totalSeconds, 86_400L)
            val secsOfDay = floorMod(totalSeconds, 86_400L).toInt()
            val hour = secsOfDay / 3600
            val minute = (secsOfDay % 3600) / 60
            val second = secsOfDay % 60
            val (year, month, day) = civilFromDays(days)
            return buildString(24) {
                append(year.toString().padStart(4, '0')).append('-')
                append(month.toString().padStart(2, '0')).append('-')
                append(day.toString().padStart(2, '0')).append('T')
                append(hour.toString().padStart(2, '0')).append(':')
                append(minute.toString().padStart(2, '0')).append(':')
                append(second.toString().padStart(2, '0')).append('.')
                append(millis.toString().padStart(3, '0')).append('Z')
            }
        }

        /** Parses UTC ISO-8601 timestamps (with optional fractional seconds and `Z` suffix). */
        fun parseIsoUtcMs(iso: String): Long? {
            val m = Regex("""^(\d{4})-(\d{2})-(\d{2})T(\d{2}):(\d{2}):(\d{2})(?:\.(\d{1,9}))?Z$""")
                .matchEntire(iso.trim()) ?: return null
            val year = m.groupValues[1].toLongOrNull() ?: return null
            val month = m.groupValues[2].toLongOrNull() ?: return null
            val day = m.groupValues[3].toLongOrNull() ?: return null
            val hour = m.groupValues[4].toLongOrNull() ?: return null
            val minute = m.groupValues[5].toLongOrNull() ?: return null
            val second = m.groupValues[6].toLongOrNull() ?: return null
            val fracRaw = m.groupValues[7]
            val millis = if (fracRaw.isEmpty()) 0L else fracRaw.padEnd(3, '0').take(3).toLongOrNull() ?: 0L
            val days = daysFromCivil(year, month, day)
            return days * 86_400_000L + hour * 3_600_000L + minute * 60_000L + second * 1_000L + millis
        }

        private fun floorDiv(a: Long, b: Long): Long {
            val q = a / b
            return if ((a xor b) < 0 && q * b != a) q - 1 else q
        }

        private fun floorMod(a: Long, b: Long): Long = a - floorDiv(a, b) * b

        private fun daysFromCivil(year: Long, month: Long, day: Long): Long {
            val y = if (month <= 2) year - 1 else year
            val era = (if (y >= 0) y else y - 399) / 400
            val yoe = y - era * 400
            val mp = month + if (month > 2) -3 else 9
            val doy = (153 * mp + 2) / 5 + day - 1
            val doe = yoe * 365 + yoe / 4 - yoe / 100 + doy
            return era * 146_097 + doe - 719_468
        }

        private fun civilFromDays(zIn: Long): Triple<Int, Int, Int> {
            val z = zIn + 719_468
            val era = (if (z >= 0) z else z - 146_096) / 146_097
            val doe = z - era * 146_097
            val yoe = (doe - doe / 1460 + doe / 36524 - doe / 146096) / 365
            val y = yoe + era * 400
            val doy = doe - (365 * yoe + yoe / 4 - yoe / 100)
            val mp = (5 * doy + 2) / 153
            val d = doy - (153 * mp + 2) / 5 + 1
            val m = mp + if (mp < 10) 3 else -9
            val year = y + if (m <= 2) 1 else 0
            return Triple(year.toInt(), m.toInt(), d.toInt())
        }
    }
}
