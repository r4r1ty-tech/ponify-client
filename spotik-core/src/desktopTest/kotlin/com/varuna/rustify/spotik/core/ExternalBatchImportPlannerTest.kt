package com.varuna.rustify.spotik.core

import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ExternalBatchImportPlannerTest {

    @Test
    fun deduplicatesTracksAcrossPlaylistsInSameBatch() {
        val shared = ImportedTrackDto(
            title = "Midnight City",
            artists = listOf("M83"),
            album = "Hurry Up, We're Dreaming",
            durationMs = 243_000L,
            isrc = "FRUM71100232",
            externalId = "sp_shared_1",
            externalSource = "spotify",
        )
        val onlyFirst = ImportedTrackDto(
            title = "Intro",
            artists = listOf("M83"),
            durationMs = 322_000L,
            externalId = "sp_only_1",
            externalSource = "spotify",
        )
        val onlySecond = ImportedTrackDto(
            title = "Wait",
            artists = listOf("M83"),
            durationMs = 343_000L,
            externalId = "sp_only_2",
            externalSource = "spotify",
        )

        val pl1 = ExternalPlaylistTracks(
            summary = ExternalPlaylistSummary(
                id = "pl1",
                name = "Night Drive",
                description = "Synthwave vibes",
                sourceUrl = "https://open.spotify.com/playlist/pl1",
            ),
            tracks = listOf(shared, onlyFirst),
        )
        val pl2 = ExternalPlaylistTracks(
            summary = ExternalPlaylistSummary(
                id = "pl2",
                name = "Favorites Mix",
                sourceUrl = "https://open.spotify.com/playlist/pl2",
            ),
            tracks = listOf(shared, onlySecond),
        )

        val hlc = HlcClock { 1_760_000_000_000L }
        val plan = ExternalBatchImportPlanner.plan(
            playlists = listOf(pl1, pl2),
            existingTracks = emptyList(),
            deviceId = "dev_test",
            hlc = hlc,
            sourceKind = "spotify",
            addLikedToFavorites = true,
            nowMs = 1_760_000_000_000L,
            random = Random(42),
        )

        // Only 3 unique SetAdd ops must be created instead of 4.
        assertEquals(3, plan.ops.size)
        assertEquals(3, plan.ops.map { it.trackId }.distinct().size)
        assertTrue(plan.ops.all { it.set.containsKey("add") })

        assertEquals(2, plan.playlistItems.size)
        val planned1 = plan.playlistItems[0]
        val planned2 = plan.playlistItems[1]

        assertEquals("Night Drive", planned1.name)
        assertEquals("Synthwave vibes", planned1.description)
        assertEquals("spotify", planned1.sourceKind)
        assertEquals(2, planned1.trackIds.size)
        assertEquals(2, planned1.newTrackIds.size)

        assertEquals("Favorites Mix", planned2.name)
        assertEquals(2, planned2.trackIds.size)
        assertEquals(1, planned2.newTrackIds.size)

        // The shared track must resolve to the exact same generated trackId in both playlists.
        assertEquals(planned1.trackIds[0], planned2.trackIds[0])
        assertFalse(planned2.newTrackIds.contains(planned1.trackIds[0]))
        assertTrue(planned2.newTrackIds.contains(planned2.trackIds[1]))
    }

    @Test
    fun addsLikedContextToNewAndExistingTracksWhenEnabled() {
        val existingNotLiked = Track(
            id = "trk_01EXISTING00000000000000",
            title = "Existing Song",
            artists = listOf("Artist A"),
            durationMs = 200_000L,
            contexts = listOf("library"),
        )
        val existingAlreadyLiked = Track(
            id = "trk_01LIKED00000000000000000",
            title = "Already Liked",
            artists = listOf("Artist B"),
            durationMs = 180_000L,
            contexts = listOf("liked"),
        )
        val brandNewInNormal = ImportedTrackDto(
            title = "Fresh Track",
            artists = listOf("Artist C"),
            durationMs = 210_000L,
            externalId = "ym_100",
            externalSource = "yandex",
        )
        val brandNewInLiked = ImportedTrackDto(
            title = "Hearted Track",
            artists = listOf("Artist D"),
            durationMs = 190_000L,
            externalId = "ym_200",
            externalSource = "yandex",
        )

        val normalPlaylist = ExternalPlaylistTracks(
            summary = ExternalPlaylistSummary(id = "normal", name = "Normal", isLiked = false),
            tracks = listOf(brandNewInNormal),
        )
        val likedPlaylist = ExternalPlaylistTracks(
            summary = ExternalPlaylistSummary(id = "liked", name = "Liked Songs", isLiked = true),
            tracks = listOf(
                ImportedTrackDto(title = "Existing Song", artists = listOf("Artist A"), durationMs = 200_000L),
                ImportedTrackDto(title = "Already Liked", artists = listOf("Artist B"), durationMs = 180_000L),
                brandNewInNormal,
                brandNewInLiked,
            ),
        )

        val hlc = HlcClock { 1_760_000_000_000L }
        val plan = ExternalBatchImportPlanner.plan(
            playlists = listOf(normalPlaylist, likedPlaylist),
            existingTracks = listOf(existingNotLiked, existingAlreadyLiked),
            deviceId = "dev_test",
            hlc = hlc,
            sourceKind = "yandex",
            addLikedToFavorites = true,
            nowMs = 1_760_000_000_000L,
            random = Random(7),
        )

        val freshTrackId = plan.playlistItems[0].trackIds[0]
        val heartedTrackId = plan.playlistItems[1].trackIds[3]

        // Expect:
        // 1) SetAdd for Fresh Track (no liked context yet)
        // 2) Sets.update for existingNotLiked -> ["library", "liked"]
        // 3) Sets.update for Fresh Track -> ["liked"] (deduped from normalPlaylist, then promoted)
        // 4) SetAdd for Hearted Track with contexts: ["liked"]
        // No op for existingAlreadyLiked.
        assertEquals(4, plan.ops.size)

        val freshAdd = plan.ops.firstOrNull { it.trackId == freshTrackId && it.set.containsKey("add") }
        assertNotNull(freshAdd)
        assertNull(freshAdd.set["add"]?.jsonObject?.get("contexts"))

        val freshUpdate = plan.ops.firstOrNull { it.trackId == freshTrackId && it.set.containsKey("update") }
        assertNotNull(freshUpdate)
        assertEquals(
            listOf("liked"),
            freshUpdate.set["update"]?.jsonObject?.get("contexts")?.jsonArray?.mapNotNull { it.jsonPrimitive.contentOrNull },
        )

        val existingUpdate = plan.ops.firstOrNull { it.trackId == existingNotLiked.id && it.set.containsKey("update") }
        assertNotNull(existingUpdate)
        assertEquals(
            listOf("library", "liked"),
            existingUpdate.set["update"]?.jsonObject?.get("contexts")?.jsonArray?.mapNotNull { it.jsonPrimitive.contentOrNull },
        )

        assertTrue(plan.ops.none { it.trackId == existingAlreadyLiked.id })

        val heartedAdd = plan.ops.firstOrNull { it.trackId == heartedTrackId && it.set.containsKey("add") }
        assertNotNull(heartedAdd)
        assertEquals(
            listOf("liked"),
            heartedAdd.set["add"]?.jsonObject?.get("contexts")?.jsonArray?.mapNotNull { it.jsonPrimitive.contentOrNull },
        )
    }

    @Test
    fun doesNotAddLikedContextWhenDisabled() {
        val existing = Track(
            id = "trk_01EXISTING00000000000001",
            title = "Keep Unliked",
            artists = listOf("Artist X"),
            durationMs = 180_000L,
            contexts = emptyList(),
        )
        val likedPlaylist = ExternalPlaylistTracks(
            summary = ExternalPlaylistSummary(id = "liked", name = "Liked", isLiked = true),
            tracks = listOf(
                ImportedTrackDto(title = "Keep Unliked", artists = listOf("Artist X"), durationMs = 180_000L),
                ImportedTrackDto(title = "New Unliked", artists = listOf("Artist Y"), durationMs = 175_000L),
            ),
        )

        val plan = ExternalBatchImportPlanner.plan(
            playlists = listOf(likedPlaylist),
            existingTracks = listOf(existing),
            deviceId = "dev_test",
            hlc = HlcClock { 1_760_000_000_000L },
            sourceKind = "deezer",
            addLikedToFavorites = false,
            nowMs = 1_760_000_000_000L,
            random = Random(1),
        )

        assertEquals(1, plan.ops.size)
        assertTrue(plan.ops[0].set.containsKey("add"))
        assertNull(plan.ops[0].set["add"]?.jsonObject?.get("contexts"))
    }
}
