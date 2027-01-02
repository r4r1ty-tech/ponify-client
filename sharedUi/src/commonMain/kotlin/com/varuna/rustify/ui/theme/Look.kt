package com.varuna.rustify.ui.theme

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import com.varuna.rustify.platform.KeyValueStore

/** The colour of what is on, chosen or playing (follows the active M3 primary role). */
val AccentColor: Color get() = SpotikPalette.current.primary

/** What the screens are drawn on (the active M3 surface role). */
val AppBackground: Color get() = SpotikPalette.current.surface

/**
 * How the app looks (Settings, Appearance). [accent], [black], [dark], [choice] and [matugen] are
 * snapshot state: whatever drew with them is drawn again when they change.
 *
 * PixelPlayer parity: default seed #6C4FF5 (Tonal Spot), Pixel preset seeds, follow-system theme
 * mode (with migration from the old `look_dark` boolean), AMOLED black surfaces, cover/matugen.
 */
object Look {
    /** PixelPlayer Tonal Spot brand seed. */
    val DEFAULT = Color(0xFF6C4FF5)
    /** Legacy Spotik green, kept as an optional preset. */
    val GREEN = Color(0xFF1DB954)

    enum class ThemeMode(val key: String, val label: String) {
        SYSTEM("system", "Системная"),
        LIGHT("light", "Светлая"),
        DARK("dark", "Тёмная"),
    }

    /** Named M3E preset seeds in UI order (Russian names). */
    val PRESETS: List<Pair<String, Color>> = listOf(
        "Изумрудная мята" to Color(0xFF18A97C),
        "Тёплый винил" to Color(0xFFD8842B),
        "Полуночный сапфир" to Color(0xFF3A6BD4),
        "Рубиновый вельвет" to Color(0xFFC63D5D),
        "Студийный графит" to Color(0xFF6E7681),
    )

    /** Palette tiles: default #6C4FF5 first, then Pixel preset seeds (legacy green last). */
    val COLOURS: List<Color> = listOf(DEFAULT) + PRESETS.map { it.second }

    const val COVER = "cover"
    const val SYSTEM = "system"
    const val MATUGEN = "matugen"

    private const val KEY_ACCENT = "look_accent"
    private const val KEY_BLACK = "look_black"
    private const val KEY_DARK = "look_dark"
    private const val KEY_MODE = "look_theme_mode"
    const val KEY_DYNAMIC_COVER = "ponify_dynamic_cover_theme"

    var accent by mutableStateOf(DEFAULT)
        private set
    var black by mutableStateOf(false)
        private set
    /** Resolved dark state for the active mode. */
    var dark by mutableStateOf(true)
        private set
    var mode by mutableStateOf(ThemeMode.SYSTEM)
        private set
    /** Empty for the default #6C4FF5. */
    var choice by mutableStateOf("")
        private set
    /** Accent parsed from `~/.config/ponify/matugen.properties`, when the desktop found one. */
    var matugen by mutableStateOf<Color?>(null)
        private set
    /** Whether the dynamic album-cover theme is enabled. */
    var dynamicCoverTheme by mutableStateOf(false)
        private set
    /** Extracted dominant colour of the currently playing track's cover, or null. */
    var dynamicCoverColor by mutableStateOf<Color?>(null)
        private set
    /** Active seed colour: cover colour when dynamic cover theme is on and available, else [accent]. */
    val effectiveAccent: Color
        get() = if (dynamicCoverTheme) (dynamicCoverColor ?: accent) else accent
    /** True only when AMOLED pure-black mode is active AND the resolved theme is dark. */
    val effectiveAmoled: Boolean
        get() = dark && black

    private fun resolveDark(mode: ThemeMode, systemDark: Boolean): Boolean = when (mode) {
        ThemeMode.SYSTEM -> systemDark
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    fun load(prefs: KeyValueStore, system: Color?, matugen: Color? = null, systemDark: Boolean = true) {
        black = prefs.getBoolean(KEY_BLACK, false)
        choice = prefs.getString(KEY_ACCENT).orEmpty()
        val storedMode = prefs.getString(KEY_MODE)?.let { key -> ThemeMode.entries.firstOrNull { it.key == key } }
        // Migrate old boolean when no explicit mode was stored yet.
        val migrated = if (storedMode != null) storedMode else if (prefs.contains(KEY_DARK)) {
            if (prefs.getBoolean(KEY_DARK, true)) ThemeMode.DARK else ThemeMode.LIGHT
        } else ThemeMode.SYSTEM
        mode = migrated
        dark = resolveDark(mode, systemDark)
        this.matugen = matugen
        dynamicCoverTheme = prefs.getBoolean(KEY_DYNAMIC_COVER, false)
        if (!dynamicCoverTheme) dynamicCoverColor = null
        accent = colourOf(choice, system, matugen) ?: DEFAULT
    }

    fun setMode(prefs: KeyValueStore, newMode: ThemeMode, systemDark: Boolean = dark) {
        mode = newMode
        prefs.putString(KEY_MODE, newMode.key)
        dark = resolveDark(newMode, systemDark)
    }

    fun choose(prefs: KeyValueStore, chosen: String, system: Color?, matugen: Color? = Look.matugen) {
        prefs.putString(KEY_ACCENT, chosen)
        choice = chosen
        accent = colourOf(chosen, system, matugen) ?: DEFAULT
    }

    fun setBlack(prefs: KeyValueStore, on: Boolean) {
        prefs.putBoolean(KEY_BLACK, on)
        black = on
    }

    fun setDynamicCoverTheme(prefs: KeyValueStore, enabled: Boolean) {
        prefs.putBoolean(KEY_DYNAMIC_COVER, enabled)
        dynamicCoverTheme = enabled
        if (!enabled) dynamicCoverColor = null
    }

    fun updateDynamicCoverColor(color: Color?) {
        dynamicCoverColor = color
    }

    /** Legacy helper: switches between dark and light explicitly. */
    fun setDark(prefs: KeyValueStore, on: Boolean) {
        setMode(prefs, if (on) ThemeMode.DARK else ThemeMode.LIGHT)
        prefs.putBoolean(KEY_DARK, on)
    }

    /** The cover's colour, when that is the choice; null (a grey cover, nothing playing) is the default. */
    fun fromCover(colour: Color?) {
        if (choice == COVER) accent = colour ?: DEFAULT
    }

    fun named(colour: Color): String = "#" + colour.value.shr(32).toString(16).padStart(8, '0')

    private fun colourOf(choice: String, system: Color?, matugen: Color?): Color? = when (choice) {
        COVER -> null // filled by CoverAccent once the current cover's colour is known
        SYSTEM -> system
        MATUGEN -> matugen
        else -> choice.removePrefix("#").takeIf { it.length == 8 && choice != it }?.toLongOrNull(16)?.let { Color(it) }
            ?: PRESETS.firstOrNull { named(it.second).equals(choice, ignoreCase = true) }?.second
    }
}

/**
 * Parses `~/.config/ponify/matugen.properties`: first primary/accent key=value colour.
 */
fun parseMatugenAccent(text: String): Color? {
    for (rawLine in text.lineSequence()) {
        val line = rawLine.trim()
        if (line.isEmpty() || line.startsWith("#") || line.startsWith(";")) continue
        val sep = line.indexOf('=')
        if (sep <= 0) continue
        val key = line.substring(0, sep).trim().lowercase()
        val isAccentKey = key == "primary" || key == "accent" ||
            key.endsWith(".primary") || key.endsWith(".accent") ||
            key == "primary_color" || key == "accent_color" ||
            key == "colors.primary" || key == "colors.accent"
        if (!isAccentKey) continue
        val value = line.substring(sep + 1).trim().trim('"', '\'')
        val hex = value.removePrefix("#")
        val parsed = when (hex.length) {
            6 -> hex.toLongOrNull(16)?.let { 0xFF000000L or it }
            8 -> hex.toLongOrNull(16)
            else -> null
        }
        if (parsed != null) return Color(parsed)
    }
    return null
}
