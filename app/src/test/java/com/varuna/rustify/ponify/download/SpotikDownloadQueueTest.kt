package com.varuna.rustify.ponify.download

import com.varuna.rustify.spotik.core.Track
import com.varuna.rustify.spotik.core.WantedRow
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SpotikDownloadQueueTest {

    private fun row(
        id: String,
        state: String = SpotikWantedStates.PENDING,
        recipe: String = """{"type":"http","url":"https://example.com/$id.flac"}""",
        nextAt: String? = null,
    ) = WantedRow(
        trackId = id,
        relPath = "Artist/Album/$id.flac",
        state = state,
        recipeJson = recipe,
        attempts = 0,
        nextAt = nextAt,
    )

    @Test
    fun ordersPendingFifoDefersTorrentsOnMeteredAndSkipsFutureRetry() {
        val now = 1_000_000L
        val wanted = listOf(
            row("trk_1"),
            row("trk_torrent", recipe = """{"type":"torrent","infohash":"${"a".repeat(40)}"}"""),
            row("trk_future", nextAt = SpotikTimeCodec.formatIsoUtc(now + 60_000L)),
            row("trk_done", state = SpotikWantedStates.DONE),
            row("trk_2"),
        )
        val metered = SpotikDownloadQueue.orderPending(wanted, now, metered = true)
        assertEquals(listOf("trk_1", "trk_2"), metered.map { it.trackId })
        assertTrue(SpotikDownloadQueue.needsUnmeteredFollowUp(wanted, metered = true))
        assertFalse(SpotikDownloadQueue.needsUnmeteredFollowUp(wanted, metered = false))

        val unmetered = SpotikDownloadQueue.orderPending(wanted, now, metered = false)
        assertEquals(listOf("trk_1", "trk_torrent", "trk_2"), unmetered.map { it.trackId })
    }

    @Test
    fun fifoControllerSupportsCancelAndStateFlowProgress() {
        val controller = SpotikDownloadQueueController()
        controller.enqueueAll(listOf("trk_a", "trk_b", "trk_c"))
        assertEquals(listOf("trk_a", "trk_b", "trk_c"), controller.snapshot.value.pendingIds)

        assertTrue(controller.cancel("trk_b"))
        assertEquals(listOf("trk_a", "trk_c"), controller.snapshot.value.pendingIds)

        assertEquals("trk_a", controller.pollNext())
        assertEquals("trk_a", controller.snapshot.value.activeTrackId)
        controller.updateProgress("trk_a", SpotikDownloadProgress("downloading", 50L, 100L))
        assertEquals(50L, controller.snapshot.value.progress["trk_a"]?.downloaded)

        assertTrue(controller.cancel("trk_a"))
        assertTrue(controller.isCancelled("trk_a"))
        controller.finish("trk_a")
        assertNull(controller.snapshot.value.activeTrackId)
        assertTrue(controller.snapshot.value.progress.isEmpty())

        assertEquals("trk_c", controller.pollNext())
    }

    @Test
    fun runPendingStopsImmediatelyOnNoSpaceAndWorkerDeciderMapsCancelledToSuccess() = runBlocking {
        val started = mutableListOf<String>()
        val stats = SpotikDownloadQueue.runPending(
            candidates = listOf(row("trk_1"), row("trk_2"), row("trk_3")),
            onStart = { started += it },
            process = { id ->
                SpotikDownloadRunResult(
                    trackId = id,
                    action = SpotikDownloadRunAction.FAILED,
                    status = SpotikWantedStates.FAILED,
                    errorCode = SpotikDownloadEngine.REASON_NO_SPACE,
                )
            },
        )
        assertEquals(listOf("trk_1"), started)
        assertEquals(1, stats.processed)
        assertTrue(stats.stoppedNoSpace)
        assertEquals(SpotikDownloadEngine.REASON_NO_SPACE, stats.failure)

        val decision = SpotikDownloadWorkerDecider.decide(
            SpotikDownloadRunResult(
                trackId = "trk_1",
                action = SpotikDownloadRunAction.CANCELLED,
                status = SpotikWantedStates.NEEDS_MANUAL,
                errorCode = SpotikDownloadEngine.REASON_CANCELLED,
            )
        )
        assertEquals(SpotikDownloadWorkerAction.SUCCESS, decision.action)
        assertEquals(SpotikWantedStates.NEEDS_MANUAL, decision.status)
    }

    @Test
    fun meteredNetworkDoesNotDeferTorrentTrackWithNonTorrentAltSources() {
        val now = 1_000_000L
        val torrentJson = """{"type":"torrent","infohash":"${"a".repeat(40)}"}"""
        val wanted = listOf(
            row("trk_only_torrent", recipe = torrentJson),
            row("trk_with_yt_alt", recipe = torrentJson),
        )
        val tracksById = mapOf(
            "trk_only_torrent" to Track(
                id = "trk_only_torrent",
                source = buildJsonObject { put("type", "torrent"); put("infohash", "a".repeat(40)) },
            ),
            "trk_with_yt_alt" to Track(
                id = "trk_with_yt_alt",
                source = buildJsonObject { put("type", "torrent"); put("infohash", "a".repeat(40)) },
                altSources = listOf(buildJsonObject { put("type", "youtube"); put("video_id", "dQw4w9WgXcQ") }),
            ),
        )
        val ordered = SpotikDownloadQueue.orderPending(wanted, now, metered = true, tracksById = tracksById)
        assertEquals(listOf("trk_with_yt_alt"), ordered.map { it.trackId })
        assertTrue(SpotikDownloadQueue.needsUnmeteredFollowUp(listOf(wanted[0]), metered = true, tracksById = tracksById))
        assertFalse(SpotikDownloadQueue.needsUnmeteredFollowUp(listOf(wanted[1]), metered = true, tracksById = tracksById))
    }
}
