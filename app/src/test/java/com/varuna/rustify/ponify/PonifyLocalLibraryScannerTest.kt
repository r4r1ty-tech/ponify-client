package com.varuna.rustify.ponify

import com.varuna.rustify.ponify.download.SpotikLocalTrackState
import com.varuna.rustify.spotik.core.FieldClock
import com.varuna.rustify.spotik.core.ListeningEvent
import com.varuna.rustify.spotik.core.LocalTrackRow
import com.varuna.rustify.spotik.core.OutboxRow
import com.varuna.rustify.spotik.core.SpotikStore
import com.varuna.rustify.spotik.core.Track
import com.varuna.rustify.spotik.core.TrashRow
import com.varuna.rustify.spotik.core.WantedRow
import com.varuna.rustify.spotik.core.WireOp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PonifyLocalLibraryScannerTest {

    private class FakeStore : SpotikStore {
        override val schemaVersion: Int = SpotikStore.CURRENT_SCHEMA_VERSION
        val locals = LinkedHashMap<String, LocalTrackRow>()
        var trackList: List<Track> = emptyList()
        override var cursor: Long = 0L
        override var initialized: Boolean = false
        override val tracks: Map<String, Track> get() = trackList.associateBy { it.id }

        override fun fieldClocks(): List<FieldClock> = emptyList()
        override fun replaceState(tracks: List<Track>, clocks: List<FieldClock>, cursor: Long, initialized: Boolean) {
            trackList = tracks; this.cursor = cursor; this.initialized = initialized
        }
        override fun getMeta(key: String): String? = null
        override fun setMeta(key: String, value: String) = Unit
        override fun setMetaBatch(values: Map<String, String>) = Unit
        override fun removeMeta(key: String) = Unit
        override fun isInitialized(): Boolean = initialized
        override fun cursorValue(): Long = cursor
        override fun loadTracks(): List<Track> = trackList
        override fun loadFieldClocks(): List<FieldClock> = emptyList()
        override fun saveMaterialized(tracks: List<Track>, clocks: List<FieldClock>, cursor: Long, firstSyncCompleted: Boolean) = Unit
        override fun saveState(tracks: List<Track>, clocks: List<FieldClock>, cursor: Long) = Unit
        override fun loadLocalTracks(): Map<String, LocalTrackRow> = locals.toMap()
        override fun upsertLocalTrack(row: LocalTrackRow) { locals[row.relPath] = row }
        override fun deleteLocalTrack(relPath: String) { locals.remove(relPath) }
        override fun localTrackByTrackId(trackId: String): LocalTrackRow? = locals.values.firstOrNull { it.trackId == trackId }
        override fun enqueueOutbox(op: WireOp, createdAt: String): Boolean = true
        override fun pendingOutbox(): List<OutboxRow> = emptyList()
        override fun outboxByState(state: String): List<OutboxRow> = emptyList()
        override fun allOutbox(): List<OutboxRow> = emptyList()
        override fun pendingOutboxCount(): Int = 0
        override fun markOutboxAttempt(opIds: List<String>) = Unit
        override fun markOutboxAcked(opIds: List<String>, nowIso: String) = Unit
        override fun markOutboxFailure(opId: String, error: String, state: String) = Unit
        override fun deleteOutboxForTrack(trackId: String, pendingOnly: Boolean) = Unit
        override fun replaceWanted(rows: List<WantedRow>) = Unit
        override fun loadWanted(): List<WantedRow> = emptyList()
        override fun insertTrash(row: TrashRow) = Unit
        override fun loadTrash(): List<TrashRow> = emptyList()
        override fun updateTrashState(relPath: String, state: String, restoredAt: String?) = Unit
        override fun deleteTrash(relPath: String) = Unit
        override fun recordListeningEvent(event: ListeningEvent) = Unit
        override fun pendingListeningEvents(limit: Int): List<ListeningEvent> = emptyList()
        override fun markListeningEventsSynced(eventIds: List<String>) = Unit
        override fun loadListeningEvents(sinceMs: Long?, untilMs: Long?): List<ListeningEvent> = emptyList()
        override fun clearListeningEvents() = Unit
        override fun close() = Unit
    }

    private fun row(
        relPath: String,
        trackId: String = "trk_e2e",
        absPath: String = "/storage/emulated/0/Music/Ponify/$relPath",
        state: String = SpotikLocalTrackState.PRESENT,
    ) = LocalTrackRow(
        relPath = relPath,
        trackId = trackId,
        absPath = absPath,
        sizeBytes = 4096L,
        mtimeMs = 1_700_000_000_000L,
        sha256 = "abc",
        format = "wav",
        durationMs = 5_000L,
        isrc = null,
        updatedAt = "2026-12-30T00:00:00Z",
        state = state,
    )

    @Test
    fun `resolveRelativePath handles trailing slash, missing slash, and DATA fallback`() {
        assertEquals(
            "Ponify Tester/E2E Album/Ponify E2E Tone.wav",
            PonifyLocalLibraryScanner.resolveRelativePath(
                "Music/Ponify/Ponify Tester/E2E Album/",
                "Ponify E2E Tone.wav",
                null,
            ),
        )
        assertEquals(
            "Ponify Tester/E2E Album/Ponify E2E Tone.wav",
            PonifyLocalLibraryScanner.resolveRelativePath(
                "Music/Ponify/Ponify Tester/E2E Album",
                "Ponify E2E Tone.wav",
                null,
            ),
        )
        assertEquals(
            "Ponify Tester/E2E Album/Ponify E2E Tone.wav",
            PonifyLocalLibraryScanner.resolveRelativePath(
                null,
                null,
                "/storage/emulated/0/Music/Ponify/Ponify Tester/E2E Album/Ponify E2E Tone.wav",
            ),
        )
        assertNull(
            PonifyLocalLibraryScanner.resolveRelativePath(
                null,
                null,
                "/storage/emulated/0/Download/other.mp3",
            ),
        )
        assertNull(
            PonifyLocalLibraryScanner.resolveRelativePath(
                "Music/PonifyExtra/Artist/Album/",
                "a.wav",
                null,
            ),
        )
        assertNull(
            PonifyLocalLibraryScanner.resolveRelativePath(
                "Music/Other/Artist/Album/",
                "b.wav",
                "/storage/emulated/0/Music/Other/Artist/Album/b.wav",
            ),
        )
        assertEquals(
            "root.wav",
            PonifyLocalLibraryScanner.resolveRelativePath(
                "Music/Ponify",
                "root.wav",
                null,
            ),
        )
    }

    @Test
    fun `keeps downloaded wav PRESENT and schedules rescan when MediaStore misses it`() {
        val store = FakeStore()
        val rel = "Ponify Tester/E2E Album/Ponify E2E Tone.wav"
        val existing = row(rel, state = SpotikLocalTrackState.PRESENT)
        store.upsertLocalTrack(existing)

        val result = PonifyLocalLibraryScanner.reconcileLocalTracks(
            store = store,
            found = emptyMap(),
            nowIso = "2026-12-30T23:25:00Z",
            mediaStoreQuerySucceeded = true,
            fileExistsOnDisk = { it == existing.absPath },
        )

        assertEquals(SpotikLocalTrackState.PRESENT, store.locals[rel]?.state)
        assertEquals(0, store.locals[rel]?.missingScans)
        assertEquals(1, result.summary.presentCount)
        assertEquals(0, result.summary.missingCount)
        assertEquals(listOf(existing.absPath), result.pathsToRescan)
    }

    @Test
    fun `does not mark tracks MISSING when MediaStore query fails`() {
        val store = FakeStore()
        val rel = "Ponify Tester/E2E Album/Ponify E2E Tone.wav"
        store.upsertLocalTrack(row(rel, state = SpotikLocalTrackState.PRESENT))

        val result = PonifyLocalLibraryScanner.reconcileLocalTracks(
            store = store,
            found = emptyMap(),
            nowIso = "2026-12-30T23:25:00Z",
            mediaStoreQuerySucceeded = false,
            fileExistsOnDisk = { false },
        )

        assertEquals(SpotikLocalTrackState.PRESENT, store.locals[rel]?.state)
        assertEquals(0, result.summary.missingCount)
        assertTrue(result.pathsToRescan.isEmpty())
    }

    @Test
    fun `marks track MISSING only when absent from both MediaStore and disk`() {
        val store = FakeStore()
        val rel = "Ponify Tester/E2E Album/Gone.wav"
        store.upsertLocalTrack(row(rel, state = SpotikLocalTrackState.PRESENT))

        val result = PonifyLocalLibraryScanner.reconcileLocalTracks(
            store = store,
            found = emptyMap(),
            nowIso = "2026-12-30T23:25:00Z",
            mediaStoreQuerySucceeded = true,
            fileExistsOnDisk = { false },
        )

        assertEquals(SpotikLocalTrackState.MISSING, store.locals[rel]?.state)
        assertEquals(1, store.locals[rel]?.missingScans)
        assertEquals(1, result.summary.missingCount)
    }

    @Test
    fun `preserves TRASHED rows regardless of scan result`() {
        val store = FakeStore()
        val rel = "Ponify Tester/E2E Album/Trashed.wav"
        store.upsertLocalTrack(row(rel, state = SpotikLocalTrackState.TRASHED))

        val result = PonifyLocalLibraryScanner.reconcileLocalTracks(
            store = store,
            found = mapOf(rel to row(rel, state = SpotikLocalTrackState.PRESENT)),
            nowIso = "2026-12-30T23:25:00Z",
            mediaStoreQuerySucceeded = true,
            fileExistsOnDisk = { true },
        )

        assertEquals(SpotikLocalTrackState.TRASHED, store.locals[rel]?.state)
        assertEquals(0, result.summary.missingCount)
    }
}
