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
 * Palette sources: a fixed Spotik seed/preset, the current cover colour, the system accent (where
 * the platform exposes one) and `~/.config/spotik/matugen.properties` (parsed primary/accent).
 */
object Look {
    val GREEN = Color(0xFF1DB954)
    /** Offered in Settings; palette generation derives accessible light/dark roles from each seed. */
    val COLOURS = listOf(GREEN, Color(0xFF4FC3F7), Color(0xFF7C9CFF), Color(0xFFB388FF), Color(0xFFFF80AB), Color(0xFFFF8A65), Color(0xFFFFB74D), Color(0xFFFFEB3B), Color(0xFF64FFDA), Color(0xFFE0E0E0))

    /** Kept as `#AARRGGBB`, or one of these sources. */
    const val COVER = "cover"
    const val SYSTEM = "system"
    const val MATUGEN = "matugen"

    private const val KEY_ACCENT = "look_accent"
    private const val KEY_BLACK = "look_black"
    private const val KEY_DARK = "look_dark"

    var accent by mutableStateOf(GREEN)
        private set
    var black by mutableStateOf(false)
        private set
    /** Spotik M3 theme: true = dark, false = light. */
    var dark by mutableStateOf(true)
        private set
    /** Empty for the green it always was. */
    var choice by mutableStateOf("")
        private set
    /** Accent parsed from `~/.config/spotik/matugen.properties`, when the desktop found one. */
    var matugen by mutableStateOf<Color?>(null)
        private set

    fun load(prefs: KeyValueStore, system: Color?, matugen: Color? = null) {
        black = prefs.getBoolean(KEY_BLACK, false)
        dark = prefs.getBoolean(KEY_DARK, true)
        choice = prefs.getString(KEY_ACCENT).orEmpty()
        this.matugen = matugen
        accent = colourOf(choice, system, matugen) ?: GREEN
    }

    fun choose(prefs: KeyValueStore, chosen: String, system: Color?, matugen: Color? = Look.matugen) {
        prefs.putString(KEY_ACCENT, chosen)
        choice = chosen
        accent = colourOf(chosen, system, matugen) ?: GREEN
    }

    fun setBlack(prefs: KeyValueStore, on: Boolean) {
        prefs.putBoolean(KEY_BLACK, on)
        black = on
    }

    /** Switches between the dark and light Spotik M3 schemes; persisted as `look_dark`. */
    fun setDark(prefs: KeyValueStore, on: Boolean) {
        prefs.putBoolean(KEY_DARK, on)
        dark = on
    }

    /** The cover's colour, when that is the choice; null (a grey cover, nothing playing) is the green. */
    fun fromCover(colour: Color?) {
        if (choice == COVER) accent = colour ?: GREEN
    }

    fun named(colour: Color): String = "#" + colour.value.shr(32).toString(16).padStart(8, '0')

    private fun colourOf(choice: String, system: Color?, matugen: Color?): Color? = when (choice) {
        COVER -> null // filled by CoverAccent once the current cover's colour is known
        SYSTEM -> system
        MATUGEN -> matugen
        else -> choice.removePrefix("#").takeIf { it.length == 8 && choice != it }?.toLongOrNull(16)?.let { Color(it) }
    }
}

/** Parses `~/.config/spotik/matugen.properties`: first primary/accent key=value colour. */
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
