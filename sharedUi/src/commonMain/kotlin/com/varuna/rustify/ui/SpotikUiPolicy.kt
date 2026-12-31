package com.varuna.rustify.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.varuna.rustify.Screen
import com.varuna.rustify.platform.KeyValueStore
import com.varuna.rustify.platform.SpotikMode
import com.varuna.rustify.ui.screens.LibraryTab
import com.varuna.rustify.ui.spotik.PonifyShellSupported

/**
 * Which parts of the upstream Rustify UI are visible in Spotik mode (P0).
 *
 * Kept pure so the visibility contract is unit-tested (`SpotikP0ContractTest`) and every real
 * screen/guard reads the same policy. Nothing is deleted deeply: upstream integrations stay in
 * the codebase but hidden and unreachable while [SpotikMode.ENABLED].
 */
object SpotikUiPolicy {
    const val PREF_ALLOW_EXTERNAL_SOURCES: String = "ponify_allow_external_sources"

    var allowExternalSources: Boolean by mutableStateOf(false)
        private set

    fun loadExternalSources(prefs: KeyValueStore) {
        allowExternalSources = prefs.getBoolean(PREF_ALLOW_EXTERNAL_SOURCES, false)
    }

    fun setAllowExternalSources(prefs: KeyValueStore, enabled: Boolean) {
        prefs.putBoolean(PREF_ALLOW_EXTERNAL_SOURCES, enabled)
        allowExternalSources = enabled
    }

    /** Settings categories shown on Linux in Spotik mode; upstream accounts/AI/backup/devices hidden. */
    fun settingsSlots(): List<SettingsSlot> =
        if (!SpotikMode.ENABLED) SettingsSlot.entries
        else listOf(
            SettingsSlot.LOOK,
            SettingsSlot.PLAYBACK,
            SettingsSlot.SOUND,
            SettingsSlot.SOURCES,
            SettingsSlot.DOWNLOADS,
            SettingsSlot.ADVANCED,
        )

    fun showSettingsSlot(slot: SettingsSlot): Boolean = slot in settingsSlots()

    fun showLibraryTab(tab: LibraryTab): Boolean =
        if (!SpotikMode.ENABLED) true else tab == LibraryTab.LOCAL

    /** Spotik mode always keeps local music on (the only visible library source). */
    fun forceLocalMusicEnabled(): Boolean = SpotikMode.ENABLED

    fun showLibraryMenu(): Boolean = !SpotikMode.ENABLED

    /** On Linux the Home tab is hidden, so Library carries the Settings gear. */
    val showSettingsShortcutInLibrary: Boolean get() = SpotikMode.ENABLED

    fun showNavDestination(screen: Screen): Boolean =
        if (!SpotikMode.ENABLED) true else screen == Screen.Home || screen == Screen.Search || screen == Screen.Library

    val startScreen: Screen get() = if (SpotikMode.ENABLED) Screen.Library else Screen.Home

    /** Screens reachable from the command palette (Ctrl+K); upstream destinations stay hidden. */
    fun showPaletteDestination(screen: Screen): Boolean =
        if (!SpotikMode.ENABLED) true
        else screen in setOf(Screen.Home, Screen.Search, Screen.Library, Screen.Settings)

    /** The palette's "search for ..." fallback navigates to the hidden Search tab, so disable it. */
    fun showPaletteGlobalSearch(): Boolean = true

    /** Upstream sheets (song story, goes-with, listening calendar); palette/visualizer stay. */
    fun showUpstreamOverlays(): Boolean = !SpotikMode.ENABLED

    fun showCrashPrompt(): Boolean = !SpotikMode.ENABLED

    /** Upstream startup work: Spotify session restore, Drive sync, update check, device presence. */
    fun showStartupEffects(): Boolean = !SpotikMode.ENABLED

    fun showKaraokeAndDj(): Boolean = !SpotikMode.ENABLED
    fun showRadioAndPodcasts(): Boolean = !SpotikMode.ENABLED
    fun showYoutubeMusic(): Boolean = !SpotikMode.ENABLED || allowExternalSources
    fun showRustifyLinkSettings(): Boolean = !SpotikMode.ENABLED
    fun showAutoDownloads(): Boolean = !SpotikMode.ENABLED
    fun showUpstreamSources(): Boolean = !SpotikMode.ENABLED || allowExternalSources
    fun showAdvancedTools(): Boolean = !SpotikMode.ENABLED
    fun showAlarm(): Boolean = !SpotikMode.ENABLED

    /** Settings-only desktop sections hidden in Spotik mode (updates, MCP, casting, ...). */
    fun showDesktopSection(name: String): Boolean = when (name) {
        "updates", "mcp", "casting", "customDownload", "spotifyHashInspector" -> !SpotikMode.ENABLED
        else -> true
    }

    fun useSpotikVersionLine(): Boolean = SpotikMode.ENABLED

    /** Desktop shell with the PixelPlayer 1:1 layout (Ponify UI). */
    fun usePonifyDesktopShell(): Boolean = PonifyShellSupported()
}
