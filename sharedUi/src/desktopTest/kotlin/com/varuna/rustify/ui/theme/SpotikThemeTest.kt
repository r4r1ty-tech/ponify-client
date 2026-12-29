package com.varuna.rustify.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MotionScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.varuna.rustify.platform.KeyValueStore
import com.varuna.rustify.platform.SpotikDesignTokens
import com.varuna.rustify.ui.screens.logLevelColor
import java.io.File
import kotlin.math.max
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class SpotikThemeTest {
    private fun channel(v: Float): Double {
        val c = v.toDouble()
        return if (c <= 0.04045) c / 12.92 else Math.pow((c + 0.055) / 1.055, 2.4)
    }

    private fun luminance(color: Color): Double =
        0.2126 * channel(color.red) + 0.7152 * channel(color.green) + 0.0722 * channel(color.blue)

    private fun contrast(a: Color, b: Color): Double {
        val la = luminance(a)
        val lb = luminance(b)
        return (max(la, lb) + 0.05) / (minOf(la, lb) + 0.05)
    }

    private fun assertPair(name: String, fg: Color, bg: Color, ratio: Double, min: Double) {
        assertTrue(ratio >= min, "$name contrast=${"%.2f".format(ratio)} < $min")
    }

    private fun repoRoot(): File {
        System.getProperty("spotik.repoRoot")?.let { return File(it) }
        var dir: File? = File(System.getProperty("user.dir"))
        while (dir != null && !File(dir, "design-tokens.json").isFile) dir = dir.parentFile
        return dir ?: error("repo root not found")
    }

    private fun schemePairs(s: ColorScheme): List<Pair<String, Pair<Color, Color>>> = listOf(
        "onPrimary/primary" to (s.onPrimary to s.primary),
        "onPrimaryContainer/primaryContainer" to (s.onPrimaryContainer to s.primaryContainer),
        "onSecondary/secondary" to (s.onSecondary to s.secondary),
        "onSecondaryContainer/secondaryContainer" to (s.onSecondaryContainer to s.secondaryContainer),
        "onTertiary/tertiary" to (s.onTertiary to s.tertiary),
        "onTertiaryContainer/tertiaryContainer" to (s.onTertiaryContainer to s.tertiaryContainer),
        "onBackground/background" to (s.onBackground to s.background),
        "onSurface/surface" to (s.onSurface to s.surface),
        "onSurfaceVariant/surfaceVariant" to (s.onSurfaceVariant to s.surfaceVariant),
        "onError/error" to (s.onError to s.error),
        "onErrorContainer/errorContainer" to (s.onErrorContainer to s.errorContainer),
        "inverseOnSurface/inverseSurface" to (s.inverseOnSurface to s.inverseSurface),
        "inversePrimary/inverseSurface" to (s.inversePrimary to s.inverseSurface),
        "onSurface/surfaceContainerLowest" to (s.onSurface to s.surfaceContainerLowest),
        "onSurface/surfaceContainerLow" to (s.onSurface to s.surfaceContainerLow),
        "onSurface/surfaceContainer" to (s.onSurface to s.surfaceContainer),
        "onSurface/surfaceContainerHigh" to (s.onSurface to s.surfaceContainerHigh),
        "onSurface/surfaceContainerHighest" to (s.onSurface to s.surfaceContainerHighest),
        "onSurfaceVariant/surfaceContainerLowest" to (s.onSurfaceVariant to s.surfaceContainerLowest),
        "onSurfaceVariant/surfaceContainerLow" to (s.onSurfaceVariant to s.surfaceContainerLow),
        "onSurfaceVariant/surfaceContainer" to (s.onSurfaceVariant to s.surfaceContainer),
        "onSurfaceVariant/surfaceContainerHigh" to (s.onSurfaceVariant to s.surfaceContainerHigh),
        "onSurfaceVariant/surfaceContainerHighest" to (s.onSurfaceVariant to s.surfaceContainerHighest),
        "onSurface/surfaceVariant" to (s.onSurface to s.surfaceVariant),
        "onSurface/surfaceBright" to (s.onSurface to s.surfaceBright),
        "onSurface/surfaceDim" to (s.onSurface to s.surfaceDim),
    )

    @Test
    fun lightDarkAndAmoledSchemesMeetWcagForAllPresetsAndHues() {
        val seeds = (Look.COLOURS + listOf(
            SpotikTokens.Seed, Color(0xFF808080), Color(0xFFB74DFF),
            Color(0xFF123456), Color(0xFFE91E63), Color(0xFF00AA88),
        )).distinct()
        assertTrue(Color(0xFFFF8A65) in seeds && Color(0xFF64FFDA) in seeds, "Look.COLOURS presets must be covered")
        for (seed in seeds) {
            for (dark in listOf(false, true)) {
                val s = spotikColorScheme(seed, dark, amoled = false)
                for ((name, pair) in schemePairs(s)) {
                    val (fg, bg) = pair
                    assertPair("seed=${seed.value.toString(16)} dark=$dark $name", fg, bg, contrast(fg, bg), 4.5)
                }
                assertPair("outline/surface dark=$dark", s.outline, s.surface, contrast(s.outline, s.surface), 3.0)
                assertPair("outline/background dark=$dark", s.outline, s.background, contrast(s.outline, s.background), 3.0)
                assertPair("outlineVariant/surface dark=$dark", s.outlineVariant, s.surface, contrast(s.outlineVariant, s.surface), 1.5)
                assertEquals(s.primary, s.surfaceTint, "surfaceTint must follow primary")
                assertEquals(Color.Black, s.scrim, "scrim is opaque black")
                if (dark) assertTrue(luminance(s.surface) < luminance(s.primary), "dark surface should stay darker than primary")
                else assertTrue(luminance(s.surface) > luminance(s.primary), "light surface should stay lighter than primary")
            }
        }
    }

    @Test
    fun amoledSurfacesStayPureBlackAndTextReadable() {
        for (seed in Look.COLOURS) {
            val amoled = spotikColorScheme(seed, dark = true, amoled = true)
            assertEquals(Color.Black, amoled.background)
            assertEquals(Color.Black, amoled.surface)
            assertEquals(Color.Black, amoled.surfaceContainerLowest)
            assertEquals(Color.Black, amoled.surfaceDim)
            for ((name, pair) in schemePairs(amoled)) {
                val (fg, bg) = pair
                assertPair("amoled seed=${seed.value.toString(16)} $name", fg, bg, contrast(fg, bg), 4.5)
            }
            assertPair("amoled outline/surface", amoled.outline, amoled.surface, contrast(amoled.outline, amoled.surface), 3.0)
            assertPair("amoled outline/background", amoled.outline, amoled.background, contrast(amoled.outline, amoled.background), 3.0)
            assertPair("amoled outlineVariant/surface", amoled.outlineVariant, amoled.surface, contrast(amoled.outlineVariant, amoled.surface), 1.5)
            assertTrue(amoled.surfaceContainerHigh != Color.Black, "surfaceContainer* are dark-tinted, not pure black")
        }
    }

    @Test
    fun perceptualPaletteActuallyVariesWithSeedHue() {
        val green = spotikColorScheme(Color(0xFF1DB954), dark = false)
        val blue = spotikColorScheme(Color(0xFF4FC3F7), dark = false)
        val purple = spotikColorScheme(Color(0xFFB74DFF), dark = false)
        assertTrue(green.primary != blue.primary && blue.primary != purple.primary && green.primary != purple.primary)
        // Same seed is deterministic; dark and light are not aliases.
        val again = spotikColorScheme(Color(0xFF1DB954), dark = false)
        assertEquals(green.primary, again.primary)
        assertEquals(green.surface, again.surface)
        assertEquals(green.tertiary, again.tertiary)
        assertTrue(green.surface != spotikColorScheme(Color(0xFF1DB954), dark = true).surface)
    }

    @Test
    fun matugenPropertiesParserAndPaletteSource() {
        val expected = Color(0xFF7C4DFF)
        assertEquals(expected, parseMatugenAccent("# Matugen\nprimary = \"#7c4dff\"\n"))
        assertEquals(expected, parseMatugenAccent("accent=#7C4DFF\n"))
        assertEquals(expected, parseMatugenAccent("colors.primary = '#ff7c4dff'\n"))
        assertEquals(null, parseMatugenAccent("background = #121212\nprimary = not-a-colour\n"))

        val fake = MemoryPrefs()
        val matugen = Color(0xFF7C4DFF)
        Look.load(fake, null, matugen)
        assertFalse(Look.black)
        assertTrue(Look.dark, "dark is the default scheme")
        Look.choose(fake, Look.MATUGEN, null, matugen)
        assertEquals(Look.MATUGEN, Look.choice)
        assertEquals(fake.getString("look_accent"), Look.MATUGEN)
        assertEquals(matugen, Look.accent)
        Look.setDark(fake, false)
        Look.setBlack(fake, true)
        assertEquals(false, fake.getBoolean("look_dark", true))
        assertEquals(true, fake.getBoolean("look_black", false))
        Look.load(fake, null, matugen)
        assertFalse(Look.dark)
        assertTrue(Look.black)
        assertEquals(matugen, Look.accent)
        // Reset global Look state for other tests.
        val reset = MemoryPrefs()
        Look.load(reset, null, null)
    }

    @Test
    fun coverSourceUsesCurrentCoverColour() {
        val fake = MemoryPrefs()
        Look.load(fake, null, null)
        Look.choose(fake, Look.COVER, null, null)
        assertEquals(Look.GREEN, Look.accent)
        val cover = Color(0xFFFF7043)
        Look.fromCover(cover)
        assertEquals(cover, Look.accent)
        Look.load(MemoryPrefs(), null, null)
    }

    @Test
    fun logViewerLevelColorsMeetWcagOnLightDarkAndAmoledSurface() {
        for (seed in Look.COLOURS + SpotikTokens.Seed) {
            val light = spotikColorScheme(seed, dark = false)
            val dark = spotikColorScheme(seed, dark = true)
            val amoled = spotikColorScheme(seed, dark = true, amoled = true)
            for ((mode, scheme) in listOf("light" to light, "dark" to dark, "amoled" to amoled)) {
                for (level in listOf('E', 'F', 'W', 'I', 'D', 'V')) {
                    val c = logLevelColor(scheme, level)
                    assertPair("log $level on $mode seed=${seed.value.toString(16)}", c, scheme.surface, contrast(c, scheme.surface), 4.5)
                }
            }
        }
    }

    @Test
    fun designTokensJsonMatchesKotlinConstants() {
        val spec = SpotikDesignTokens.parse(File(repoRoot(), "design-tokens.json").readText())
        assertEquals(SpotikDesignTokens.spec(), spec)
        assertEquals(listOf(4, 8, 12, 16, 20, 28, 32, 48), spec.radii.values.toList())
        assertEquals(listOf(4, 8, 12, 16, 24), spec.spacing.values.toList())
        assertEquals("#1DB954", spec.seed)
        assertEquals(6, spec.typography.size)
        assertTrue("primary" in spec.colorRoles && "surfaceContainerHighest" in spec.colorRoles && "inversePrimary" in spec.colorRoles)
    }

    @Test
    fun bundledFontsHaveCyrillicAndMaterialSymbolsGlyphs() {
        val root = repoRoot()
        val roboto = File(root, "sharedUi/src/commonMain/composeResources/font/roboto_flex.ttf")
        val symbols = File(root, "sharedUi/src/commonMain/composeResources/font/material_symbols_rounded.ttf")
        assertTrue(roboto.isFile && roboto.length() > 500_000, "Roboto Flex bundled: $roboto")
        assertTrue(symbols.isFile && symbols.length() > 1_000_000, "Material Symbols bundled: $symbols")
        val robotoFont = java.awt.Font.createFont(java.awt.Font.TRUETYPE_FONT, roboto)
        assertTrue(robotoFont.canDisplay('А') && robotoFont.canDisplay('я') && robotoFont.canDisplay('Ё'))
        assertEquals(-1, robotoFont.canDisplayUpTo("Любимые песни · Альбомы · Исполнители — Привет, Алексей"))
        val symbolFont = java.awt.Font.createFont(java.awt.Font.TRUETYPE_FONT, symbols)
        val codepoints = listOf(
            SpotikSymbols.Home, SpotikSymbols.Search, SpotikSymbols.LibraryMusic, SpotikSymbols.Settings,
            SpotikSymbols.Palette, SpotikSymbols.PlayArrow, SpotikSymbols.Pause, SpotikSymbols.SkipNext,
            SpotikSymbols.SkipPrevious,
            SpotikSymbols.GraphicEq, SpotikSymbols.QueueMusic, SpotikSymbols.MusicNote,
            SpotikSymbols.LightMode, SpotikSymbols.DarkMode, SpotikSymbols.Contrast, SpotikSymbols.Favorite,
            SpotikSymbols.MoreVert, SpotikSymbols.Folder, SpotikSymbols.ArrowBack, SpotikSymbols.Check, SpotikSymbols.Close,
        )
        for (symbol in codepoints) {
            val cp = symbol.codePointAt(0)
            assertTrue(symbolFont.canDisplay(cp), "Material Symbols Rounded missing U+${cp.toString(16)}")
        }
        val ofl = File(root, "licenses/RobotoFlex-OFL.txt").readText()
        assertTrue("SIL OPEN FONT LICENSE" in ofl && "Roboto Flex" in ofl)
        val apache = File(root, "licenses/MaterialSymbols-LICENSE.txt").readText()
        assertTrue("Apache License" in apache && "Version 2.0" in apache)
        val third = File(root, "THIRD-PARTY-NOTICES").readText()
        assertTrue("Roboto Flex" in third && "SIL OPEN FONT LICENSE" in third)
        assertTrue("Material Symbols Rounded" in third && "Apache License" in third)
    }

    @OptIn(ExperimentalMaterial3ExpressiveApi::class)
    @Test
    fun expressiveMotionSchemeAndTokensExistInCmp113() {
        assertNotNull(MotionScheme.expressive())
        assertNotNull(MotionScheme.standard())
        assertNotNull(SpotikTokens.Shapes)
        assertNotNull(SpotikShapeCache.cookie)
        assertNotNull(SpotikShapeCache.clover)
        assertNotNull(SpotikShapeCache.softBurst)
        assertEquals(4.dp, SpotikTokens.Spacing.xs)
        assertEquals(24.dp, SpotikTokens.Spacing.xl)
        assertEquals(SpotikDesignTokens.RADIUS_LG, 16)
        assertEquals(SpotikDesignTokens.RADIUS_HUGE, 48)
    }

    @Test
    fun keyScreensUseThemeRolesAndTokensInsteadOfHardcodedColors() {
        val root = repoRoot()
        val files = listOf(
            "sharedUi/src/commonMain/kotlin/com/varuna/rustify/ui/RustifyApp.kt",
            "sharedUi/src/commonMain/kotlin/com/varuna/rustify/ui/MiniPlayer.kt",
            "sharedUi/src/commonMain/kotlin/com/varuna/rustify/ui/screens/LibraryScreen.kt",
            "sharedUi/src/commonMain/kotlin/com/varuna/rustify/ui/screens/LibraryLocalMusic.kt",
            "sharedUi/src/commonMain/kotlin/com/varuna/rustify/ui/screens/SettingsRoot.kt",
            "sharedUi/src/commonMain/kotlin/com/varuna/rustify/ui/screens/SettingsParts.kt",
            "sharedUi/src/commonMain/kotlin/com/varuna/rustify/ui/screens/SettingsAppearance.kt",
            "sharedUi/src/commonMain/kotlin/com/varuna/rustify/ui/screens/SettingsLocalMusicSections.kt",
            "sharedUi/src/commonMain/kotlin/com/varuna/rustify/ui/screens/TrackScreen.kt",
            "sharedUi/src/commonMain/kotlin/com/varuna/rustify/ui/screens/TrackControls.kt",
            "sharedUi/src/commonMain/kotlin/com/varuna/rustify/ui/screens/SearchScreen.kt",
            "sharedUi/src/commonMain/kotlin/com/varuna/rustify/ui/screens/PlaylistScreen.kt",
            "sharedUi/src/commonMain/kotlin/com/varuna/rustify/ui/screens/AlbumScreen.kt",
            "sharedUi/src/commonMain/kotlin/com/varuna/rustify/ui/screens/ArtistScreen.kt",
            "sharedUi/src/commonMain/kotlin/com/varuna/rustify/ui/screens/LogViewerScreen.kt",
            "sharedUi/src/desktopMain/kotlin/com/varuna/rustify/ui/DesktopAppShell.kt",
            "sharedUi/src/desktopMain/kotlin/com/varuna/rustify/ui/DesktopSettingsSections.kt",
            "sharedUi/src/desktopMain/kotlin/com/varuna/rustify/ui/FloatingPlayer.kt",
        )
        val rawLiteral = Regex("""Color\.(White|Black|Gray|LightGray|DarkGray)""")
        val rawHex = Regex("""Color\(0x[0-9A-Fa-f]{8}\)""")
        // Only the unreachable JoJo easter egg in SettingsParts keeps fixed colours by design.
        val hexAllowlist = mapOf(
            "sharedUi/src/commonMain/kotlin/com/varuna/rustify/ui/screens/SettingsParts.kt" to
                setOf("Color(0xFF8E24AA)", "Color(0xF20A0A0A)", "Color(0xFF060606)"),
        )
        for (rel in files) {
            val text = File(root, rel).readText()
            assertTrue("MaterialTheme.colorScheme" in text, "$rel must read MaterialTheme.colorScheme directly")
            assertFalse("SpotikPalette.current" in text, "$rel must not fall back to SpotikPalette.current")
            assertFalse(rawLiteral.containsMatchIn(text), "$rel still has raw Color.White/Black/Gray literals")
            assertFalse("AppBackground" in text, "$rel should use MaterialTheme.colorScheme.surface directly")
            assertFalse("AccentColor" in text, "$rel should use MaterialTheme.colorScheme.primary directly")
            val allowed = hexAllowlist[rel].orEmpty()
            val raw = rawHex.findAll(text).map { it.value }.toSet() - allowed
            assertTrue(raw.isEmpty(), "$rel still has raw hex colours: $raw")
        }
        val settingsParts = File(root, files[5]).readText()
        assertTrue("SpotikTokens.Shapes" in settingsParts && "SpotikTokens.Spacing" in settingsParts)
        val appearance = File(root, files[6]).readText()
        assertTrue("SpotikShapeCache" in appearance && "SpotikSymbols" in appearance && "look_matugen" in appearance)
        val visualizer = File(root, "sharedUi/src/commonMain/kotlin/com/varuna/rustify/ui/screens/Visualizer.kt").readText()
        assertFalse("0xFF8A8A8A" in visualizer, "Visualizer NO_CHORD must come from the active scheme")
    }

    @Test
    fun lookDarkIsSnapshotStateBackedByPrefs() {
        val fake = MemoryPrefs()
        Look.load(fake, null)
        assertTrue(Look.dark, "dark is the default scheme")
        Look.setDark(fake, false)
        assertFalse(Look.dark)
        assertEquals(false, fake.getBoolean("look_dark", true))
        Look.setDark(fake, true)
        assertTrue(Look.dark)
        Look.load(fake, null)
        assertTrue(Look.dark)
        // The switch also survives a fresh load with the stored false value.
        fake.putBoolean("look_dark", false)
        Look.load(fake, null)
        assertFalse(Look.dark)
        Look.setDark(fake, true)
    }

    private class MemoryPrefs : KeyValueStore {
        private val strings = HashMap<String, String>()
        private val booleans = HashMap<String, Boolean>()
        private val longs = HashMap<String, Long>()
        override fun getString(key: String): String? = strings[key]
        override fun putString(key: String, value: String?) {
            if (value == null) strings.remove(key) else strings[key] = value
        }
        override fun getBoolean(key: String, default: Boolean): Boolean = booleans[key] ?: default
        override fun putBoolean(key: String, value: Boolean) { booleans[key] = value }
        override fun getLong(key: String, default: Long): Long = longs[key] ?: default
        override fun putLong(key: String, value: Long) { longs[key] = value }
        override fun remove(key: String) { strings.remove(key); booleans.remove(key); longs.remove(key) }
        override fun contains(key: String): Boolean = key in strings || key in booleans || key in longs
    }
}
