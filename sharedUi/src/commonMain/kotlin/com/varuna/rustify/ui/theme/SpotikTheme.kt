package com.varuna.rustify.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import org.jetbrains.compose.resources.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.varuna.rustify.platform.SpotikDesignTokens
import com.varuna.rustify.platform.TypographyToken
import com.varuna.rustify.ui.resources.Res
import com.varuna.rustify.ui.resources.roboto_flex
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cbrt
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.sin

/**
 * Spotik Material 3 Expressive design system (L2, `docs/spec/06-LINUX-APP.md` §6, Q7).
 *
 * - Perceptual OKLCH tonal palettes generated from a seed (default Spotik green #1DB954, or the
 *   current cover / matugen accent / system accent), with complete light/dark/AMOLED M3 roles.
 * - Shared `design-tokens.json` contract mirrored in [SpotikDesignTokens] (radii/spacing/type/seed).
 * - Roboto Flex (OFL, Cyrillic) for all text; Material Symbols Rounded for expressive icons.
 * - [MaterialExpressiveTheme] + [MotionScheme.expressive] from Compose Multiplatform 1.13.
 */
object SpotikTokens {
    /** Default Spotik seed — same as `design-tokens.json` (`#1DB954`). */
    val Seed: Color = Color(0xFF1DB954)

    /** M3 Expressive shape scale built from the shared radius tokens. */
    val Shapes = Shapes(
        extraSmall = RoundedCornerShape(SpotikDesignTokens.RADIUS_XS.dp),
        small = RoundedCornerShape(SpotikDesignTokens.RADIUS_SM.dp),
        medium = RoundedCornerShape(SpotikDesignTokens.RADIUS_MD.dp),
        large = RoundedCornerShape(SpotikDesignTokens.RADIUS_LG.dp),
        extraLarge = RoundedCornerShape(SpotikDesignTokens.RADIUS_XXL.dp),
    )

    /** Spacing scale 4/8/12/16/24 from the shared tokens. */
    object Spacing {
        val xs = SpotikDesignTokens.SPACE_XS.dp
        val sm = SpotikDesignTokens.SPACE_SM.dp
        val md = SpotikDesignTokens.SPACE_MD.dp
        val lg = SpotikDesignTokens.SPACE_LG.dp
        val xl = SpotikDesignTokens.SPACE_XL.dp
    }
}

/** Expressive shape cache (cookie/clover/soft-burst analogues used by key Spotik surfaces). */
object SpotikShapeCache {
    val extraSmall = RoundedCornerShape(SpotikDesignTokens.RADIUS_XS.dp)
    val small = RoundedCornerShape(SpotikDesignTokens.RADIUS_SM.dp)
    val medium = RoundedCornerShape(SpotikDesignTokens.RADIUS_MD.dp)
    val large = RoundedCornerShape(SpotikDesignTokens.RADIUS_LG.dp)
    val cookie = RoundedCornerShape(
        topStart = SpotikDesignTokens.RADIUS_XL.dp,
        topEnd = SpotikDesignTokens.RADIUS_XL.dp,
        bottomEnd = SpotikDesignTokens.RADIUS_XL.dp,
        bottomStart = SpotikDesignTokens.RADIUS_XS.dp,
    )
    val clover = RoundedCornerShape(
        topStart = SpotikDesignTokens.RADIUS_XXL.dp,
        topEnd = SpotikDesignTokens.RADIUS_XS.dp,
        bottomStart = SpotikDesignTokens.RADIUS_XXL.dp,
        bottomEnd = SpotikDesignTokens.RADIUS_XS.dp,
    )
    val softBurst = RoundedCornerShape(SpotikDesignTokens.RADIUS_XXXL.dp)
    val huge = RoundedCornerShape(SpotikDesignTokens.RADIUS_HUGE.dp)
}

/** The active scheme of the composition; legacy `AccentColor`/`AppBackground` read it. */
object SpotikPalette {
    var current: ColorScheme by mutableStateOf(spotikColorScheme(SpotikTokens.Seed, dark = true))
}

/** Roboto Flex (OFL, Cyrillic) registered with variable weight/optical-size axes. */
@Composable
fun spotikFontFamily(): FontFamily = FontFamily(
    Font(
        Res.font.roboto_flex,
        weight = FontWeight.Normal,
        style = FontStyle.Normal,
        variationSettings = FontVariation.Settings(
            FontVariation.weight(400),
            FontVariation.Setting("opsz", 16f),
            FontVariation.Setting("wdth", 100f),
        ),
    ),
    Font(
        Res.font.roboto_flex,
        weight = FontWeight.Medium,
        style = FontStyle.Normal,
        variationSettings = FontVariation.Settings(
            FontVariation.weight(500),
            FontVariation.Setting("opsz", 16f),
            FontVariation.Setting("wdth", 100f),
        ),
    ),
    Font(
        Res.font.roboto_flex,
        weight = FontWeight.SemiBold,
        style = FontStyle.Normal,
        variationSettings = FontVariation.Settings(
            FontVariation.weight(600),
            FontVariation.Setting("opsz", 18f),
            FontVariation.Setting("wdth", 100f),
        ),
    ),
    Font(
        Res.font.roboto_flex,
        weight = FontWeight.Bold,
        style = FontStyle.Normal,
        variationSettings = FontVariation.Settings(
            FontVariation.weight(700),
            FontVariation.Setting("opsz", 20f),
            FontVariation.Setting("wdth", 100f),
        ),
    ),
)

private fun TextStyle.withToken(token: TypographyToken, family: FontFamily): TextStyle = copy(
    fontFamily = family,
    fontWeight = FontWeight(token.weight),
    fontSize = token.size.sp,
    lineHeight = token.lineHeight.sp,
    letterSpacing = token.tracking.sp,
)

/** Roboto Flex typography scale sourced from `design-tokens.json`. */
fun spotikTypography(family: FontFamily): Typography {
    val base = Typography()
    val tokens = SpotikDesignTokens.typography
    fun TextStyle.tok(name: String): TextStyle = tokens.getValue(name).let { withToken(it, family) }
    return Typography(
        displayLarge = base.displayLarge.copy(fontFamily = family),
        displayMedium = base.displayMedium.copy(fontFamily = family),
        displaySmall = base.displaySmall.copy(fontFamily = family),
        headlineLarge = base.headlineLarge.copy(fontFamily = family),
        headlineMedium = base.headlineMedium.copy(fontFamily = family),
        headlineSmall = base.headlineSmall.tok("headlineSmall"),
        titleLarge = base.titleLarge.tok("titleLarge"),
        titleMedium = base.titleMedium.tok("titleMedium"),
        titleSmall = base.titleSmall.copy(fontFamily = family),
        bodyLarge = base.bodyLarge.tok("bodyLarge"),
        bodyMedium = base.bodyMedium.tok("bodyMedium"),
        bodySmall = base.bodySmall.copy(fontFamily = family),
        labelLarge = base.labelLarge.tok("labelLarge"),
        labelMedium = base.labelMedium.copy(fontFamily = family),
        labelSmall = base.labelSmall.copy(fontFamily = family),
    )
}

/**
 * OKLCH-based tonal M3 color scheme. All text/role pairs meet WCAG AA (≥ 4.5:1), outline/surface
 * ≥ 3:1; AMOLED keeps background/surface/surfaceContainerLowest pure black. Covered by
 * `SpotikThemeTest` across all presets, cover/matugen seeds and arbitrary hues.
 */
fun spotikColorScheme(seed: Color, dark: Boolean, amoled: Boolean = false): ColorScheme {
    val seedLch = srgbToOklch(seed.red, seed.green, seed.blue)
    val h = seedLch.h
    val c = seedLch.c.coerceAtLeast(0.12)
    fun primary(t: Int) = oklch(t, c * 0.75, h)
    fun secondary(t: Int) = oklch(t, c * 0.35, h)
    fun tertiary(t: Int) = oklch(t, c * 0.55, h + 1.05)
    fun neutral(t: Int) = oklch(t, c * 0.06, h)
    fun neutralVariant(t: Int) = oklch(t, c * 0.12, h)
    fun error(t: Int) = oklch(t, 0.55, 0.45)

    return if (dark) {
        val surface = if (amoled) Color.Black else neutral(6)
        val lowest = if (amoled) Color.Black else neutral(4)
        val p = primary(80)
        darkColorScheme(
            primary = p,
            onPrimary = primary(20),
            primaryContainer = primary(30),
            onPrimaryContainer = primary(90),
            inversePrimary = primary(40),
            secondary = secondary(80),
            onSecondary = secondary(20),
            secondaryContainer = secondary(30),
            onSecondaryContainer = secondary(90),
            tertiary = tertiary(80),
            onTertiary = tertiary(20),
            tertiaryContainer = tertiary(30),
            onTertiaryContainer = tertiary(90),
            background = surface,
            onBackground = neutral(90),
            surface = surface,
            onSurface = neutral(90),
            surfaceVariant = neutralVariant(30),
            onSurfaceVariant = neutralVariant(80),
            surfaceTint = p,
            inverseSurface = neutral(90),
            inverseOnSurface = neutral(20),
            error = error(80),
            onError = error(20),
            errorContainer = error(30),
            onErrorContainer = error(90),
            outline = neutral(60),
            outlineVariant = neutral(30),
            scrim = Color.Black,
            surfaceBright = neutral(24),
            surfaceContainer = neutral(12),
            surfaceContainerHigh = neutral(17),
            surfaceContainerHighest = neutral(22),
            surfaceContainerLow = if (amoled) neutral(4) else neutral(10),
            surfaceContainerLowest = lowest,
            surfaceDim = if (amoled) Color.Black else neutral(6),
        )
    } else {
        val surface = neutral(98)
        val p = primary(40)
        lightColorScheme(
            primary = p,
            onPrimary = primary(100),
            primaryContainer = primary(90),
            onPrimaryContainer = primary(10),
            inversePrimary = primary(80),
            secondary = secondary(40),
            onSecondary = secondary(100),
            secondaryContainer = secondary(90),
            onSecondaryContainer = secondary(10),
            tertiary = tertiary(40),
            onTertiary = tertiary(100),
            tertiaryContainer = tertiary(90),
            onTertiaryContainer = tertiary(10),
            background = surface,
            onBackground = neutral(10),
            surface = surface,
            onSurface = neutral(10),
            surfaceVariant = neutralVariant(90),
            onSurfaceVariant = neutralVariant(30),
            surfaceTint = p,
            inverseSurface = neutral(20),
            inverseOnSurface = neutral(95),
            error = error(40),
            onError = error(100),
            errorContainer = error(90),
            onErrorContainer = error(10),
            outline = neutral(50),
            outlineVariant = neutralVariant(80),
            scrim = Color.Black,
            surfaceBright = neutral(98),
            surfaceContainer = neutral(94),
            surfaceContainerHigh = neutral(92),
            surfaceContainerHighest = neutral(90),
            surfaceContainerLow = neutral(96),
            surfaceContainerLowest = Color.White,
            surfaceDim = neutral(87),
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun SpotikTheme(
    darkTheme: Boolean = true,
    seed: Color = SpotikTokens.Seed,
    amoled: Boolean = false,
    scheme: ColorScheme? = null,
    content: @Composable () -> Unit,
) {
    val colors = scheme ?: remember(seed, darkTheme, amoled) { spotikColorScheme(seed, darkTheme, amoled) }
    SideEffect { SpotikPalette.current = colors }
    val family = spotikFontFamily()
    val typography = remember(family) { spotikTypography(family) }
    MaterialExpressiveTheme(
        colorScheme = colors,
        motionScheme = MotionScheme.expressive(),
        shapes = SpotikTokens.Shapes,
        typography = typography,
    ) {
        CompositionLocalProvider(LocalTextStyle provides typography.bodyLarge) { content() }
    }
}

/** OKLCH (Björn Ottosson) from sRGB 0..1. */
private data class Lch(val l: Double, val c: Double, val h: Double)

private fun srgbToOklch(r: Float, g: Float, b: Float): Lch {
    fun lin(v: Float): Double {
        val d = v.toDouble()
        return if (d <= 0.04045) d / 12.92 else ((d + 0.055) / 1.055).pow(2.4)
    }
    val rl = lin(r); val gl = lin(g); val bl = lin(b)
    val l = 0.4122214708 * rl + 0.5363325363 * gl + 0.0514459929 * bl
    val m = 0.2119034982 * rl + 0.6806995451 * gl + 0.1073969566 * bl
    val s = 0.0883024619 * rl + 0.2817188376 * gl + 0.6299787005 * bl
    val l_ = cbrt(l); val m_ = cbrt(m); val s_ = cbrt(s)
    val L = 0.2104542553 * l_ + 0.7936177850 * m_ - 0.0040720468 * s_
    val a = 1.9779984951 * l_ - 2.4285922050 * m_ + 0.4505937099 * s_
    val bb = 0.0259040371 * l_ + 0.7827717662 * m_ - 0.8086757660 * s_
    var h = atan2(bb, a); if (h < 0) h += 2 * PI
    return Lch(L, hypot(a, bb), h)
}

private fun oklchToLinear(l: Double, c: Double, h: Double): DoubleArray {
    val a = c * cos(h); val b = c * sin(h)
    val l_ = l + 0.3963377774 * a + 0.2158037573 * b
    val m_ = l - 0.1055613458 * a - 0.0638541728 * b
    val s_ = l - 0.0894841775 * a - 1.2914855480 * b
    val ll = l_ * l_ * l_; val mm = m_ * m_ * m_; val ss = s_ * s_ * s_
    return doubleArrayOf(
        4.0767416621 * ll - 3.3077115913 * mm + 0.2309699292 * ss,
        -1.2684380046 * ll + 2.6097574011 * mm - 0.3413193965 * ss,
        -0.0041960863 * ll - 0.7034186147 * mm + 1.7076147010 * ss,
    )
}

private fun inGamut(rgb: DoubleArray): Boolean = rgb.all { it >= -1e-6 && it <= 1.0 + 1e-6 }

private fun encodeSrgb(v: Double): Float {
    val x = v.coerceIn(0.0, 1.0)
    val s = if (x <= 0.0031308) 12.92 * x else 1.055 * x.pow(1.0 / 2.4) - 0.055
    return s.toFloat()
}

/** Converts OKLCH (tone as 0..100 -> OKLab L, chroma, hue radians) to gamut-clamped sRGB. */
private fun oklch(tone: Int, chroma: Double, hue: Double): Color {
    val l = tone / 100.0
    if (l <= 0.0) return Color.Black
    if (l >= 1.0) return Color.White
    var c = chroma.coerceAtLeast(0.0)
    var lin = oklchToLinear(l, c, hue)
    if (!inGamut(lin)) {
        var lo = 0.0
        var hi = c
        repeat(24) {
            val mid = (lo + hi) / 2
            if (inGamut(oklchToLinear(l, mid, hue))) lo = mid else hi = mid
        }
        c = lo
        lin = oklchToLinear(l, c, hue)
    }
    return Color(red = encodeSrgb(lin[0]), green = encodeSrgb(lin[1]), blue = encodeSrgb(lin[2]))
}
