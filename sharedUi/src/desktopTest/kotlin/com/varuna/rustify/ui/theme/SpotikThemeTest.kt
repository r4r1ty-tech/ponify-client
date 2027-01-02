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
        "onPrimaryFixed/primaryFixed" to (s.onPrimaryFixed to s.primaryFixed),
        "onPrimaryFixedVariant/primaryFixedDim" to (s.onPrimaryFixedVariant to s.primaryFixedDim),
        "onSecondaryFixed/secondaryFixed" to (s.onSecondaryFixed to s.secondaryFixed),
        "onSecondaryFixedVariant/secondaryFixedDim" to (s.onSecondaryFixedVariant to s.secondaryFixedDim),
        "onTertiaryFixed/tertiaryFixed" to (s.onTertiaryFixed to s.tertiaryFixed),
        "onTertiaryFixedVariant/tertiaryFixedDim" to (s.onTertiaryFixedVariant to s.tertiaryFixedDim),
    )

    @Test
    fun lightDarkAndAmoledSchemesMeetWcagForAllPresetsAndHues() {
        val seeds = (Look.COLOURS + listOf(
            SpotikTokens.Seed, Color(0xFF808080), Color(0xFFB74DFF),
            Color(0xFF123456), Color(0xFFE91E63), Color(0xFF00AA88),
        )).distinct()
        assertTrue(SpotikTokens.Seed == Color(0xFF6C4FF5) && Look.DEFAULT == Color(0xFF6C4FF5), "Pixel default seed #6C4FF5")
        assertEquals(5, Look.PRESETS.size, "5 new M3E presets")
        assertEquals(6, Look.COLOURS.size, "1 default + 5 M3E presets")
        assertTrue(
            listOf(
                Color(0xFF6C4FF5),
                Color(0xFF18A97C),
                Color(0xFFD8842B),
                Color(0xFF3A6BD4),
                Color(0xFFC63D5D),
                Color(0xFF6E7681),
            ).all { it in seeds },
            "All 6 M3E presets must be covered",
        )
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
            assertEquals(Color(0xFF0A0A0E), amoled.surfaceContainerLow)
            assertEquals(Color(0xFF121218), amoled.surfaceContainer)
            assertEquals(Color(0xFF1A1A22), amoled.surfaceContainerHigh)
            assertEquals(Color(0xFF24242E), amoled.surfaceContainerHighest)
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
    fun amoledIsStrictlyDarkerThanDarkModeForAllPresets() {
        for (seed in Look.COLOURS) {
            val dark = spotikColorScheme(seed, dark = true, amoled = false)
            val amoled = spotikColorScheme(seed, dark = true, amoled = true)
            val hex = seed.value.toString(16)
            assertTrue(luminance(dark.surface) > luminance(amoled.surface), "seed=$hex surface")
            assertTrue(luminance(dark.surfaceContainerLow) > luminance(amoled.surfaceContainerLow), "seed=$hex surfaceContainerLow")
            assertTrue(luminance(dark.surfaceContainer) > luminance(amoled.surfaceContainer), "seed=$hex surfaceContainer")
            assertTrue(luminance(dark.surfaceContainerHigh) > luminance(amoled.surfaceContainerHigh), "seed=$hex surfaceContainerHigh")
        }
    }

    @Test
    fun exactPixelFallbackSchemesAndAmoledHexMatchAndroid() {
        val light = spotikColorScheme(SpotikTokens.Seed, dark = false)
        val dark = spotikColorScheme(SpotikTokens.Seed, dark = true)
        val amoled = spotikColorScheme(SpotikTokens.Seed, dark = false, amoled = true)
        assertEquals(Color(0xFF5F5791), light.primary, "light.primary")
        assertEquals(Color(0xFFFFFFFF), light.onPrimary, "light.onPrimary")
        assertEquals(Color(0xFFE5DEFF), light.primaryContainer, "light.primaryContainer")
        assertEquals(Color(0xFF473F77), light.onPrimaryContainer, "light.onPrimaryContainer")
        assertEquals(Color(0xFFC8BFFF), light.inversePrimary, "light.inversePrimary")
        assertEquals(Color(0xFF5F5C71), light.secondary, "light.secondary")
        assertEquals(Color(0xFFFFFFFF), light.onSecondary, "light.onSecondary")
        assertEquals(Color(0xFFE5DFF9), light.secondaryContainer, "light.secondaryContainer")
        assertEquals(Color(0xFF484459), light.onSecondaryContainer, "light.onSecondaryContainer")
        assertEquals(Color(0xFF7C5264), light.tertiary, "light.tertiary")
        assertEquals(Color(0xFFFFFFFF), light.onTertiary, "light.onTertiary")
        assertEquals(Color(0xFFFFD8E7), light.tertiaryContainer, "light.tertiaryContainer")
        assertEquals(Color(0xFF613B4C), light.onTertiaryContainer, "light.onTertiaryContainer")
        assertEquals(Color(0xFFFDF8FF), light.background, "light.background")
        assertEquals(Color(0xFF1C1B20), light.onBackground, "light.onBackground")
        assertEquals(Color(0xFFFDF8FF), light.surface, "light.surface")
        assertEquals(Color(0xFF1C1B20), light.onSurface, "light.onSurface")
        assertEquals(Color(0xFFE5E0EC), light.surfaceVariant, "light.surfaceVariant")
        assertEquals(Color(0xFF48454E), light.onSurfaceVariant, "light.onSurfaceVariant")
        assertEquals(Color(0xFF5F5791), light.surfaceTint, "light.surfaceTint")
        assertEquals(Color(0xFF312F36), light.inverseSurface, "light.inverseSurface")
        assertEquals(Color(0xFFF4EFF7), light.inverseOnSurface, "light.inverseOnSurface")
        assertEquals(Color(0xFFBA1A1A), light.error, "light.error")
        assertEquals(Color(0xFFFFFFFF), light.onError, "light.onError")
        assertEquals(Color(0xFFFFDAD6), light.errorContainer, "light.errorContainer")
        assertEquals(Color(0xFF93000A), light.onErrorContainer, "light.onErrorContainer")
        assertEquals(Color(0xFF79767F), light.outline, "light.outline")
        assertEquals(Color(0xFFC9C5D0), light.outlineVariant, "light.outlineVariant")
        assertEquals(Color(0xFF000000), light.scrim, "light.scrim")
        assertEquals(Color(0xFFFDF8FF), light.surfaceBright, "light.surfaceBright")
        assertEquals(Color(0xFFF1ECF4), light.surfaceContainer, "light.surfaceContainer")
        assertEquals(Color(0xFFEBE6EE), light.surfaceContainerHigh, "light.surfaceContainerHigh")
        assertEquals(Color(0xFFE5E1E9), light.surfaceContainerHighest, "light.surfaceContainerHighest")
        assertEquals(Color(0xFFF7F2FA), light.surfaceContainerLow, "light.surfaceContainerLow")
        assertEquals(Color(0xFFFFFFFF), light.surfaceContainerLowest, "light.surfaceContainerLowest")
        assertEquals(Color(0xFFDDD8E0), light.surfaceDim, "light.surfaceDim")
        assertEquals(Color(0xFFE5DEFF), light.primaryFixed, "light.primaryFixed")
        assertEquals(Color(0xFFC8BFFF), light.primaryFixedDim, "light.primaryFixedDim")
        assertEquals(Color(0xFF1B1149), light.onPrimaryFixed, "light.onPrimaryFixed")
        assertEquals(Color(0xFF473F77), light.onPrimaryFixedVariant, "light.onPrimaryFixedVariant")
        assertEquals(Color(0xFFE5DFF9), light.secondaryFixed, "light.secondaryFixed")
        assertEquals(Color(0xFFC9C3DC), light.secondaryFixedDim, "light.secondaryFixedDim")
        assertEquals(Color(0xFF1C192B), light.onSecondaryFixed, "light.onSecondaryFixed")
        assertEquals(Color(0xFF484459), light.onSecondaryFixedVariant, "light.onSecondaryFixedVariant")
        assertEquals(Color(0xFFFFD8E7), light.tertiaryFixed, "light.tertiaryFixed")
        assertEquals(Color(0xFFECB8CD), light.tertiaryFixedDim, "light.tertiaryFixedDim")
        assertEquals(Color(0xFF301121), light.onTertiaryFixed, "light.onTertiaryFixed")
        assertEquals(Color(0xFF613B4C), light.onTertiaryFixedVariant, "light.onTertiaryFixedVariant")
        assertEquals(Color(0xFFC8BFFF), dark.primary, "dark.primary")
        assertEquals(Color(0xFF30285F), dark.onPrimary, "dark.onPrimary")
        assertEquals(Color(0xFF473F77), dark.primaryContainer, "dark.primaryContainer")
        assertEquals(Color(0xFFE5DEFF), dark.onPrimaryContainer, "dark.onPrimaryContainer")
        assertEquals(Color(0xFF5F5791), dark.inversePrimary, "dark.inversePrimary")
        assertEquals(Color(0xFFC9C3DC), dark.secondary, "dark.secondary")
        assertEquals(Color(0xFF312E41), dark.onSecondary, "dark.onSecondary")
        assertEquals(Color(0xFF484459), dark.secondaryContainer, "dark.secondaryContainer")
        assertEquals(Color(0xFFE5DFF9), dark.onSecondaryContainer, "dark.onSecondaryContainer")
        assertEquals(Color(0xFFECB8CD), dark.tertiary, "dark.tertiary")
        assertEquals(Color(0xFF482536), dark.onTertiary, "dark.onTertiary")
        assertEquals(Color(0xFF613B4C), dark.tertiaryContainer, "dark.tertiaryContainer")
        assertEquals(Color(0xFFFFD8E7), dark.onTertiaryContainer, "dark.onTertiaryContainer")
        assertEquals(Color(0xFF141318), dark.background, "dark.background")
        assertEquals(Color(0xFFE5E1E9), dark.onBackground, "dark.onBackground")
        assertEquals(Color(0xFF141318), dark.surface, "dark.surface")
        assertEquals(Color(0xFFE5E1E9), dark.onSurface, "dark.onSurface")
        assertEquals(Color(0xFF48454E), dark.surfaceVariant, "dark.surfaceVariant")
        assertEquals(Color(0xFFC9C5D0), dark.onSurfaceVariant, "dark.onSurfaceVariant")
        assertEquals(Color(0xFFC8BFFF), dark.surfaceTint, "dark.surfaceTint")
        assertEquals(Color(0xFFE5E1E9), dark.inverseSurface, "dark.inverseSurface")
        assertEquals(Color(0xFF312F36), dark.inverseOnSurface, "dark.inverseOnSurface")
        assertEquals(Color(0xFFFFB4AB), dark.error, "dark.error")
        assertEquals(Color(0xFF690005), dark.onError, "dark.onError")
        assertEquals(Color(0xFF93000A), dark.errorContainer, "dark.errorContainer")
        assertEquals(Color(0xFFFFDAD6), dark.onErrorContainer, "dark.onErrorContainer")
        assertEquals(Color(0xFF938F99), dark.outline, "dark.outline")
        assertEquals(Color(0xFF48454E), dark.outlineVariant, "dark.outlineVariant")
        assertEquals(Color(0xFF000000), dark.scrim, "dark.scrim")
        assertEquals(Color(0xFF3A383E), dark.surfaceBright, "dark.surfaceBright")
        assertEquals(Color(0xFF201F25), dark.surfaceContainer, "dark.surfaceContainer")
        assertEquals(Color(0xFF2B292F), dark.surfaceContainerHigh, "dark.surfaceContainerHigh")
        assertEquals(Color(0xFF35343A), dark.surfaceContainerHighest, "dark.surfaceContainerHighest")
        assertEquals(Color(0xFF1C1B20), dark.surfaceContainerLow, "dark.surfaceContainerLow")
        assertEquals(Color(0xFF0E0D13), dark.surfaceContainerLowest, "dark.surfaceContainerLowest")
        assertEquals(Color(0xFF141318), dark.surfaceDim, "dark.surfaceDim")
        assertEquals(Color(0xFFE5DEFF), dark.primaryFixed, "dark.primaryFixed")
        assertEquals(Color(0xFFC8BFFF), dark.primaryFixedDim, "dark.primaryFixedDim")
        assertEquals(Color(0xFF1B1149), dark.onPrimaryFixed, "dark.onPrimaryFixed")
        assertEquals(Color(0xFF473F77), dark.onPrimaryFixedVariant, "dark.onPrimaryFixedVariant")
        assertEquals(Color(0xFFE5DFF9), dark.secondaryFixed, "dark.secondaryFixed")
        assertEquals(Color(0xFFC9C3DC), dark.secondaryFixedDim, "dark.secondaryFixedDim")
        assertEquals(Color(0xFF1C192B), dark.onSecondaryFixed, "dark.onSecondaryFixed")
        assertEquals(Color(0xFF484459), dark.onSecondaryFixedVariant, "dark.onSecondaryFixedVariant")
        assertEquals(Color(0xFFFFD8E7), dark.tertiaryFixed, "dark.tertiaryFixed")
        assertEquals(Color(0xFFECB8CD), dark.tertiaryFixedDim, "dark.tertiaryFixedDim")
        assertEquals(Color(0xFF301121), dark.onTertiaryFixed, "dark.onTertiaryFixed")
        assertEquals(Color(0xFF613B4C), dark.onTertiaryFixedVariant, "dark.onTertiaryFixedVariant")
        assertEquals(Color(0xFFC8BFFF), amoled.primary, "amoled.primary")
        assertEquals(Color(0xFF30285F), amoled.onPrimary, "amoled.onPrimary")
        assertEquals(Color(0xFF473F77), amoled.primaryContainer, "amoled.primaryContainer")
        assertEquals(Color(0xFFE5DEFF), amoled.onPrimaryContainer, "amoled.onPrimaryContainer")
        assertEquals(Color(0xFF5F5791), amoled.inversePrimary, "amoled.inversePrimary")
        assertEquals(Color(0xFFC9C3DC), amoled.secondary, "amoled.secondary")
        assertEquals(Color(0xFF312E41), amoled.onSecondary, "amoled.onSecondary")
        assertEquals(Color(0xFF484459), amoled.secondaryContainer, "amoled.secondaryContainer")
        assertEquals(Color(0xFFE5DFF9), amoled.onSecondaryContainer, "amoled.onSecondaryContainer")
        assertEquals(Color(0xFFECB8CD), amoled.tertiary, "amoled.tertiary")
        assertEquals(Color(0xFF482536), amoled.onTertiary, "amoled.onTertiary")
        assertEquals(Color(0xFF613B4C), amoled.tertiaryContainer, "amoled.tertiaryContainer")
        assertEquals(Color(0xFFFFD8E7), amoled.onTertiaryContainer, "amoled.onTertiaryContainer")
        assertEquals(Color(0xFF000000), amoled.background, "amoled.background")
        assertEquals(Color(0xFFF2F2F7), amoled.onBackground, "amoled.onBackground")
        assertEquals(Color(0xFF000000), amoled.surface, "amoled.surface")
        assertEquals(Color(0xFFF2F2F7), amoled.onSurface, "amoled.onSurface")
        assertEquals(Color(0xFF1E1E28), amoled.surfaceVariant, "amoled.surfaceVariant")
        assertEquals(Color(0xFFC4C4D0), amoled.onSurfaceVariant, "amoled.onSurfaceVariant")
        assertEquals(Color(0xFFC8BFFF), amoled.surfaceTint, "amoled.surfaceTint")
        assertEquals(Color(0xFFE5E1E9), amoled.inverseSurface, "amoled.inverseSurface")
        assertEquals(Color(0xFF312F36), amoled.inverseOnSurface, "amoled.inverseOnSurface")
        assertEquals(Color(0xFFFFB4AB), amoled.error, "amoled.error")
        assertEquals(Color(0xFF690005), amoled.onError, "amoled.onError")
        assertEquals(Color(0xFF93000A), amoled.errorContainer, "amoled.errorContainer")
        assertEquals(Color(0xFFFFDAD6), amoled.onErrorContainer, "amoled.onErrorContainer")
        assertEquals(Color(0xFF8E8E9E), amoled.outline, "amoled.outline")
        assertEquals(Color(0xFF2C2C38), amoled.outlineVariant, "amoled.outlineVariant")
        assertEquals(Color(0xFF000000), amoled.scrim, "amoled.scrim")
        assertEquals(Color(0xFF24242E), amoled.surfaceBright, "amoled.surfaceBright")
        assertEquals(Color(0xFF121218), amoled.surfaceContainer, "amoled.surfaceContainer")
        assertEquals(Color(0xFF1A1A22), amoled.surfaceContainerHigh, "amoled.surfaceContainerHigh")
        assertEquals(Color(0xFF24242E), amoled.surfaceContainerHighest, "amoled.surfaceContainerHighest")
        assertEquals(Color(0xFF0A0A0E), amoled.surfaceContainerLow, "amoled.surfaceContainerLow")
        assertEquals(Color(0xFF000000), amoled.surfaceContainerLowest, "amoled.surfaceContainerLowest")
        assertEquals(Color(0xFF000000), amoled.surfaceDim, "amoled.surfaceDim")
        assertEquals(Color(0xFFE5DEFF), amoled.primaryFixed, "amoled.primaryFixed")
        assertEquals(Color(0xFFC8BFFF), amoled.primaryFixedDim, "amoled.primaryFixedDim")
        assertEquals(Color(0xFF1B1149), amoled.onPrimaryFixed, "amoled.onPrimaryFixed")
        assertEquals(Color(0xFF473F77), amoled.onPrimaryFixedVariant, "amoled.onPrimaryFixedVariant")
        assertEquals(Color(0xFFE5DFF9), amoled.secondaryFixed, "amoled.secondaryFixed")
        assertEquals(Color(0xFFC9C3DC), amoled.secondaryFixedDim, "amoled.secondaryFixedDim")
        assertEquals(Color(0xFF1C192B), amoled.onSecondaryFixed, "amoled.onSecondaryFixed")
        assertEquals(Color(0xFF484459), amoled.onSecondaryFixedVariant, "amoled.onSecondaryFixedVariant")
        assertEquals(Color(0xFFFFD8E7), amoled.tertiaryFixed, "amoled.tertiaryFixed")
        assertEquals(Color(0xFFECB8CD), amoled.tertiaryFixedDim, "amoled.tertiaryFixedDim")
        assertEquals(Color(0xFF301121), amoled.onTertiaryFixed, "amoled.onTertiaryFixed")
        assertEquals(Color(0xFF613B4C), amoled.onTertiaryFixedVariant, "amoled.onTertiaryFixedVariant")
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
    fun presetFixedRolesAreGeneratedFromPresetInsteadOfPurpleDefault() {
        val defaultLight = spotikColorScheme(SpotikTokens.Seed, dark = false)
        for ((name, seed) in Look.PRESETS) {
            for ((mode, scheme) in listOf(
                "light" to spotikColorScheme(seed, dark = false, amoled = false),
                "dark" to spotikColorScheme(seed, dark = true, amoled = false),
                "amoled" to spotikColorScheme(seed, dark = true, amoled = true),
            )) {
                assertTrue(
                    scheme.primaryFixed != defaultLight.primaryFixed,
                    "preset=$name mode=$mode primaryFixed must not copy purple PixelLightColorScheme.primaryFixed",
                )
                assertTrue(
                    scheme.secondaryFixed != defaultLight.secondaryFixed,
                    "preset=$name mode=$mode secondaryFixed must not copy purple default",
                )
                assertTrue(
                    scheme.tertiaryFixed != defaultLight.tertiaryFixed,
                    "preset=$name mode=$mode tertiaryFixed must not copy purple default",
                )
                assertPair("$name/$mode onPrimaryFixed/primaryFixed", scheme.onPrimaryFixed, scheme.primaryFixed, contrast(scheme.onPrimaryFixed, scheme.primaryFixed), 4.5)
                assertPair("$name/$mode onPrimaryFixedVariant/primaryFixedDim", scheme.onPrimaryFixedVariant, scheme.primaryFixedDim, contrast(scheme.onPrimaryFixedVariant, scheme.primaryFixedDim), 4.5)
            }
        }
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
        Look.setMode(fake, Look.ThemeMode.LIGHT)
        Look.setBlack(fake, true)
        assertEquals("light", fake.getString("look_theme_mode"))
        assertEquals(true, fake.getBoolean("look_black", false))
        Look.load(fake, null, matugen)
        assertFalse(Look.dark)
        assertTrue(Look.black)
        assertFalse(Look.effectiveAmoled, "AMOLED must be disabled when resolved theme is light")
        Look.setMode(fake, Look.ThemeMode.DARK)
        assertTrue(Look.effectiveAmoled, "AMOLED must re-activate when returning to dark theme")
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
        assertEquals(Look.DEFAULT, Look.accent)
        val cover = Color(0xFFFF7043)
        Look.fromCover(cover)
        assertEquals(cover, Look.accent)
        Look.load(MemoryPrefs(), null, null)
    }

    @Test
    fun dynamicCoverThemeExtractsExpressiveColorAndRespectsPrefsAndAmoled() = kotlinx.coroutines.runBlocking {
        // Pure greyscale pixels yield null.
        val greyPixels = IntArray(64) { 0xFF707070.toInt() }
        assertEquals(null, CoverColorExtractor.extractExpressiveColor(greyPixels))

        // Mixed grey background + expressive teal/emerald region picks the vivid colour.
        val mixedPixels = IntArray(100) { idx ->
            if (idx < 60) 0xFF2B2B2B.toInt() else 0xFF1BB88A.toInt()
        }
        val extracted = CoverColorExtractor.extractExpressiveColor(mixedPixels)
        assertNotNull(extracted)
        assertTrue(extracted.green > extracted.red && extracted.green > 0.5f, "Expected emerald dominant colour, got $extracted")

        // Verify ImageIO file extraction + cache.
        val tempFile = kotlin.io.path.createTempFile("spotik-cover-test", ".png").toFile()
        try {
            val img = java.awt.image.BufferedImage(16, 16, java.awt.image.BufferedImage.TYPE_INT_ARGB)
            for (y in 0 until 16) {
                for (x in 0 until 16) {
                    img.setRGB(x, y, if (x < 6) 0xFF333333.toInt() else 0xFFD96B27.toInt())
                }
            }
            javax.imageio.ImageIO.write(img, "png", tempFile)
            CoverColorExtractor.clearCache()
            val fromFile = CoverColorExtractor.extractFromSource(tempFile.absolutePath)
            assertNotNull(fromFile)
            assertTrue(fromFile.red > fromFile.blue, "Expected warm amber/orange from cover PNG, got $fromFile")

            // Build light/dark/AMOLED schemes from extracted colour and verify WCAG + pure black AMOLED.
            for (dark in listOf(false, true)) {
                val scheme = spotikColorScheme(fromFile, dark = dark, amoled = false)
                for ((name, pair) in schemePairs(scheme)) {
                    assertPair("cover dark=$dark $name", pair.first, pair.second, contrast(pair.first, pair.second), 4.5)
                }
            }
            val amoled = spotikColorScheme(fromFile, dark = true, amoled = true)
            assertEquals(Color.Black, amoled.surface)
            assertEquals(Color.Black, amoled.background)
            assertEquals(Color(0xFF0A0A0E), amoled.surfaceContainerLow)
            assertEquals(Color(0xFF121218), amoled.surfaceContainer)
            assertEquals(Color(0xFF1A1A22), amoled.surfaceContainerHigh)
            assertEquals(Color(0xFF24242E), amoled.surfaceContainerHighest)

            // Verify Look dynamic cover toggle + prefs persistence + fallback to preset.
            val fake = MemoryPrefs()
            Look.load(fake, null, null)
            assertFalse(Look.dynamicCoverTheme)
            assertEquals(Look.DEFAULT, Look.effectiveAccent)

            Look.setDynamicCoverTheme(fake, true)
            assertTrue(fake.getBoolean("ponify_dynamic_cover_theme", false))
            assertTrue(Look.dynamicCoverTheme)
            Look.updateDynamicCoverColor(fromFile)
            assertEquals(fromFile, Look.effectiveAccent)

            Look.updateDynamicCoverColor(null)
            assertEquals(Look.DEFAULT, Look.effectiveAccent)

            Look.setDynamicCoverTheme(fake, false)
            assertFalse(Look.dynamicCoverTheme)
            assertEquals(Look.DEFAULT, Look.effectiveAccent)
        } finally {
            tempFile.delete()
            CoverColorExtractor.clearCache()
            Look.load(MemoryPrefs(), null, null)
        }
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
        assertEquals(listOf(4, 8, 12, 16, 20, 28, 32, 48, 24, 20, 18, 12, 18, 22, 24, 10, 2, 28, 28), spec.radii.values.toList())
        assertEquals(listOf(4, 8, 12, 16, 24), spec.spacing.values.toList())
        assertEquals("#6C4FF5", spec.seed)
        assertEquals(15, spec.typography.size)
        assertEquals(48, spec.colorRoles.size)
        assertTrue("primary" in spec.colorRoles && "surfaceContainerHighest" in spec.colorRoles && "inversePrimary" in spec.colorRoles && "primaryFixed" in spec.colorRoles && "onTertiaryFixedVariant" in spec.colorRoles)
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
        assertEquals(androidx.compose.foundation.shape.RoundedCornerShape(16.dp), SpotikTokens.Shapes.medium)
        assertEquals(androidx.compose.foundation.shape.RoundedCornerShape(24.dp), SpotikTokens.Shapes.large)
        assertEquals(androidx.compose.foundation.shape.RoundedCornerShape(28.dp), SpotikTokens.Shapes.largeIncreased)
        assertEquals(SpotikDesignTokens.RADIUS_HUGE, 48)
        assertNotNull(androidx.compose.material3.MaterialShapes.Cookie9Sided)
        assertNotNull(androidx.compose.material3.MaterialShapes.Clover8Leaf)
        assertNotNull(androidx.compose.material3.MaterialShapes.SoftBurst)
        assertNotNull(androidx.compose.material3.MaterialShapes.Cookie4Sided)
        assertNotNull(SpotikShapeCache.cookie)
        assertNotNull(SpotikShapeCache.clover)
        assertNotNull(SpotikShapeCache.softBurst)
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
            "sharedUi/src/commonMain/kotlin/com/varuna/rustify/ui/spotik/PonifyComponents.kt",
            "sharedUi/src/commonMain/kotlin/com/varuna/rustify/ui/spotik/PonifyScreens.kt",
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
        assertEquals("light", fake.getString("look_theme_mode"))
        Look.setDark(fake, true)
        assertTrue(Look.dark)
        Look.load(fake, null)
        assertTrue(Look.dark)
        // The explicit mode survives a fresh load.
        Look.setMode(fake, Look.ThemeMode.LIGHT)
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
