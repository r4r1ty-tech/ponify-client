package com.varuna.rustify.ui.spotik

import com.varuna.rustify.Screen
import com.varuna.rustify.platform.MemoryStore
import com.varuna.rustify.player.RepeatMode
import com.varuna.rustify.player.toggledShuffle
import com.varuna.rustify.ui.theme.Look
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SpotikUiLogicTest {
    private fun track(id: String, title: String, liked: Boolean = true, added: String? = null, top: Long? = null, album: String? = null) =
        PonifyTrackInfo(
            id = id, title = title, artists = listOf("Artist $id"), album = album, albumKey = album,
            addedAt = added, topRank = top, contexts = if (liked) listOf("liked") else emptyList(),
            relPath = null, localPath = null, durationMs = 1000, onDevice = true, isLiked = liked,
        )

    @Test
    fun likedFiltersOnlyLikedAndSortsAllModes() {
        val items = listOf(
            track("1", "Beta", added = "2026-01-02T00:00:00Z", top = 5),
            track("2", "Alpha", added = "2026-01-01T00:00:00Z", top = null),
            track("3", "Gamma", liked = false),
            track("4", "Delta", added = "2026-01-03T00:00:00Z", top = 1, album = "Recap"),
        )
        assertEquals(listOf("Delta", "Beta", "Alpha"), filterAndSortLiked(items, "", PonifyLikedSort.NEWEST).map { it.title })
        assertEquals(listOf("Alpha", "Beta", "Delta"), filterAndSortLiked(items, "", PonifyLikedSort.OLDEST).map { it.title })
        assertEquals(listOf("Delta", "Beta", "Alpha"), filterAndSortLiked(items, "", PonifyLikedSort.TOP).map { it.title })
        assertEquals(listOf("Alpha", "Beta", "Delta"), filterAndSortLiked(items, "", PonifyLikedSort.TITLE).map { it.title })
        assertEquals(listOf("Delta"), filterAndSortLiked(items, "recap", PonifyLikedSort.NEWEST).map { it.title })
        assertEquals(listOf("Alpha"), filterAndSortLiked(items, "artist 2", PonifyLikedSort.NEWEST).map { it.title })
        assertTrue(filterAndSortLiked(items, "nothing", PonifyLikedSort.NEWEST).isEmpty())
    }

    @Test
    fun wantedActionsFollowWantedState() {
        assertEquals(setOf("retry", "manual", "cancel"), wantedActions("pending"))
        assertEquals(setOf("retry", "manual", "cancel"), wantedActions("failed"))
        assertEquals(setOf("retry"), wantedActions("needs_manual"))
        assertEquals(setOf("manual"), wantedActions("done"))
    }

    @Test
    fun tokenMaskNeverShowsValue() {
        assertEquals("", maskToken(false))
        val masked = maskToken(true, "abcd1234")
        assertTrue("abcd1234" !in masked && "••••" in masked)
        assertEquals("••••", maskToken(true))
    }

    @Test
    fun ponifyNavigationMapsLegacyScreensAndSettingsCategories() {
        PonifyNavigation.consume()
        PonifyNavigation.requestLegacyScreen(Screen.Search)
        assertEquals(PonifyTarget("search"), PonifyNavigation.pending)
        assertEquals(PonifyTarget("search"), PonifyNavigation.consume())
        assertTrue(PonifyNavigation.pending == null)
        PonifyNavigation.requestLegacyScreen(Screen.Settings)
        assertEquals(PonifyTarget("settings"), PonifyNavigation.consume())
        PonifyNavigation.requestLegacyScreen(Screen.Settings, category = "SOUND", setting = "Equalizer")
        assertEquals(PonifyTarget("settings", "SOUND", "Equalizer"), PonifyNavigation.consume())
        PonifyNavigation.requestSettings("PLAYBACK", "Crossfade")
        assertEquals(PonifyTarget("settings", "PLAYBACK", "Crossfade"), PonifyNavigation.consume())
        PonifyNavigation.requestLegacyScreen(Screen.Home)
        assertEquals(PonifyTarget("home"), PonifyNavigation.consume())
        PonifyNavigation.requestLegacyScreen(Screen.Dj)
        assertTrue(PonifyNavigation.pending == null)
        PonifyNavigation.requestLegacyScreen(Screen.LogViewer)
        assertTrue(PonifyNavigation.pending == null)
        PonifyNavigation.request("liked")
        assertEquals(PonifyTarget("liked"), PonifyNavigation.consume())
    }

    @Test
    fun filterIdsAreStableLocaleIndependentEnums() {
        assertEquals(
            listOf("ALL", "TRACKS", "ALBUMS", "ARTISTS", "PLAYLISTS", "FAVORITES"),
            PonifyFilter.entries.map { it.name },
        )
    }

    @Test
    fun lookDefaultsToPixelSeedAndFollowSystem() {
        val prefs = MemoryStore()
        Look.load(prefs, null, null, systemDark = false)
        assertEquals("#ff6c4ff5", Look.named(Look.DEFAULT))
        assertEquals(Look.ThemeMode.SYSTEM, Look.mode)
        assertFalse(Look.dark)
        Look.setMode(prefs, Look.ThemeMode.DARK)
        assertTrue(Look.dark)
        Look.setBlack(prefs, true)
        assertTrue(prefs.getBoolean("look_black", false))
        Look.setBlack(prefs, false)
        Look.setMode(prefs, Look.ThemeMode.LIGHT)
        assertFalse(Look.dark)
    }

    @Test
    fun playbackModeButtonsCycleIndependentlyAndNeverEnableShuffleFromRepeat() {
        // Repeat button: OFF -> ALL -> ONE -> OFF, and the cycle never yields shuffle.
        assertEquals(RepeatMode.ALL, RepeatMode.OFF.next())
        assertEquals(RepeatMode.ONE, RepeatMode.ALL.next())
        assertEquals(RepeatMode.OFF, RepeatMode.ONE.next())
        assertEquals("off", RepeatMode.OFF.wire())
        assertEquals("all", RepeatMode.ALL.wire())
        assertEquals("one", RepeatMode.ONE.wire())
        assertEquals(RepeatMode.ALL, RepeatMode.fromWire("all"))
        assertEquals(RepeatMode.ONE, RepeatMode.fromWire("one"))
        assertEquals(RepeatMode.OFF, RepeatMode.fromWire("off"))
        // Shuffle button: pure on/off toggle independent of repeat.
        assertTrue(toggledShuffle(false))
        assertFalse(toggledShuffle(true))
    }
}
