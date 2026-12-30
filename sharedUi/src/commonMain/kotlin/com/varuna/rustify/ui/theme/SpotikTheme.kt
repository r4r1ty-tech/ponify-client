package com.varuna.rustify.ui.theme

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.MaterialShapes
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.unit.LayoutDirection
import androidx.graphics.shapes.RoundedPolygon
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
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
 * - Perceptual OKLCH tonal palettes generated from a seed (default PixelPlayer seed #6C4FF5, or the
 *   current cover / matugen accent / system accent), with complete light/dark/AMOLED M3 roles.
 * - Shared `design-tokens.json` contract mirrored in [SpotikDesignTokens] (radii/spacing/type/seed).
 * - Roboto Flex (OFL, Cyrillic) for all text; Material Symbols Rounded for expressive icons.
 * - [MaterialExpressiveTheme] + [MotionScheme.expressive] from Compose Multiplatform 1.13.
 */
object SpotikTokens {
    /** Default PixelPlayer Tonal Spot seed — same as `design-tokens.json` (`#6C4FF5`). */
    val Seed: Color = Color(0xFF6C4FF5)

    /** M3 Expressive shape scale built from the shared radius tokens. */
    val Shapes = Shapes(
        extraSmall = RoundedCornerShape(SpotikDesignTokens.RADIUS_XS.dp),
        small = RoundedCornerShape(SpotikDesignTokens.RADIUS_SM.dp),
        medium = RoundedCornerShape(SpotikDesignTokens.RADIUS_LG.dp),
        large = RoundedCornerShape(SpotikDesignTokens.RADIUS_CARD.dp),
        largeIncreased = RoundedCornerShape(SpotikDesignTokens.RADIUS_XXL.dp),
        extraLarge = RoundedCornerShape(SpotikDesignTokens.RADIUS_XXL.dp),
        extraLargeIncreased = RoundedCornerShape(SpotikDesignTokens.RADIUS_XXXL.dp),
        extraExtraLarge = RoundedCornerShape(SpotikDesignTokens.RADIUS_HUGE.dp),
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

/** Expressive shape cache (PixelPlayer MaterialShapes: cookie/clover/soft-burst). */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
object SpotikShapeCache {
    val extraSmall = RoundedCornerShape(SpotikDesignTokens.RADIUS_XS.dp)
    val small = RoundedCornerShape(SpotikDesignTokens.RADIUS_SM.dp)
    val medium = RoundedCornerShape(SpotikDesignTokens.RADIUS_MD.dp)
    val large = RoundedCornerShape(SpotikDesignTokens.RADIUS_LG.dp)
    val card = RoundedCornerShape(SpotikDesignTokens.RADIUS_CARD.dp)
    val row = RoundedCornerShape(SpotikDesignTokens.RADIUS_ROW.dp)
    val rowSmall = RoundedCornerShape(SpotikDesignTokens.RADIUS_ROW_SMALL.dp)
    val sheet = RoundedCornerShape(SpotikDesignTokens.RADIUS_SHEET.dp)
    val cookie: Shape = RoundedPolygonShape(MaterialShapes.Cookie9Sided)
    val clover: Shape = RoundedPolygonShape(MaterialShapes.Clover8Leaf)
    val softBurst: Shape = RoundedPolygonShape(MaterialShapes.SoftBurst)
    val expressiveAvatar: Shape get() = cookie
    val expressiveClover: Shape get() = clover
    val expressiveHero: Shape get() = softBurst
    val emptyCookie: Shape = RoundedPolygonShape(MaterialShapes.Cookie4Sided)
    val huge = RoundedCornerShape(SpotikDesignTokens.RADIUS_HUGE.dp)
}

/** Cached normalized polygon path with per-size outlines (PixelPlayer ShapeCache approach). */
private fun buildPolygonPath(polygon: RoundedPolygon): Path {
    val path = Path()
    val cubics = polygon.cubics
    if (cubics.isEmpty()) return path
    path.moveTo(cubics.first().anchor0X, cubics.first().anchor0Y)
    for (c in cubics) {
        path.cubicTo(c.control0X, c.control0Y, c.control1X, c.control1Y, c.anchor1X, c.anchor1Y)
    }
    path.close()
    return path
}

private class RoundedPolygonShape(private val polygon: RoundedPolygon) : Shape {
    private val basePath: Path by lazy(LazyThreadSafetyMode.SYNCHRONIZED) { buildPolygonPath(polygon) }
    private val lock = Any()
    private var lastSizePacked: Long = Long.MIN_VALUE
    private var lastOutline: Outline.Generic? = null
    private val outlineCache = object : LinkedHashMap<Long, Outline.Generic>(4, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Long, Outline.Generic>?): Boolean = size > 4
    }

    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val packed = (size.width.toRawBits().toLong() shl 32) xor (size.height.toRawBits().toLong() and 0xffffffffL)
        synchronized(lock) {
            if (packed == lastSizePacked) lastOutline?.let { return it }
            outlineCache[packed]?.let { cached ->
                lastSizePacked = packed
                lastOutline = cached
                return cached
            }
        }
        val matrix = Matrix()
        matrix.scale(size.width, size.height)
        val path = Path()
        path.addPath(basePath)
        path.transform(matrix)
        val outline = Outline.Generic(path)
        synchronized(lock) {
            outlineCache[packed] = outline
            lastSizePacked = packed
            lastOutline = outline
        }
        return outline
    }
}

/** The active scheme of the composition; legacy `AccentColor`/`AppBackground` read it. */
object SpotikPalette {
    var current: ColorScheme by mutableStateOf(spotikColorScheme(SpotikTokens.Seed, dark = true))
}

/** Roboto Flex (OFL, Cyrillic) with variable weights 300..800 and optical size/width axes. */
@Composable
fun spotikFontFamily(opsz: Float = 16f): FontFamily = FontFamily(
    *listOf(300, 400, 500, 600, 700, 800).map { w ->
        Font(
            Res.font.roboto_flex,
            weight = FontWeight(w),
            style = FontStyle.Normal,
            variationSettings = FontVariation.Settings(
                FontVariation.weight(w),
                FontVariation.Setting("opsz", opsz),
                FontVariation.Setting("wdth", 100f),
                FontVariation.Setting("GRAD", 0f),
            ),
        )
    }.toTypedArray(),
)

private fun TextStyle.withToken(token: TypographyToken, family: FontFamily, weight: Int = token.weight): TextStyle = copy(
    fontFamily = family,
    fontWeight = FontWeight(weight),
    fontSize = token.size.sp,
    lineHeight = token.lineHeight.sp,
    letterSpacing = token.tracking.sp,
)

/** PixelPlayer full 15-style typography with M3 Expressive Emphasized weights. */
fun spotikTypography(
    family: FontFamily,
    displayFamily: FontFamily = family,
    labelFamily: FontFamily = family,
): Typography {
    val tokens = SpotikDesignTokens.typography
    fun style(name: String, fontFamily: FontFamily = family, weight: Int? = null): TextStyle =
        TextStyle.Default.withToken(tokens.getValue(name), fontFamily, weight ?: tokens.getValue(name).weight)
    fun emph(name: String, weight: Int, fontFamily: FontFamily = family): TextStyle = style(name, fontFamily, weight)
    return Typography(
        displayLarge = style("displayLarge", displayFamily),
        displayMedium = style("displayMedium", displayFamily),
        displaySmall = style("displaySmall", displayFamily),
        headlineLarge = style("headlineLarge", displayFamily),
        headlineMedium = style("headlineMedium", displayFamily),
        headlineSmall = style("headlineSmall", displayFamily),
        titleLarge = style("titleLarge", family),
        titleMedium = style("titleMedium", family),
        titleSmall = style("titleSmall", family),
        bodyLarge = style("bodyLarge", family),
        bodyMedium = style("bodyMedium", family),
        bodySmall = style("bodySmall", family),
        labelLarge = style("labelLarge", labelFamily),
        labelMedium = style("labelMedium", labelFamily),
        labelSmall = style("labelSmall", labelFamily),
        displayLargeEmphasized = emph("displayLarge", 800, displayFamily),
        displayMediumEmphasized = emph("displayMedium", 800, displayFamily),
        displaySmallEmphasized = emph("displaySmall", 700, displayFamily),
        headlineLargeEmphasized = emph("headlineLarge", 700, displayFamily),
        headlineMediumEmphasized = emph("headlineMedium", 700, displayFamily),
        headlineSmallEmphasized = emph("headlineSmall", 700, displayFamily),
        titleLargeEmphasized = emph("titleLarge", 700, family),
        titleMediumEmphasized = emph("titleMedium", 700, family),
        titleSmallEmphasized = emph("titleSmall", 700, family),
        bodyLargeEmphasized = emph("bodyLarge", 500, family),
        bodyMediumEmphasized = emph("bodyMedium", 500, family),
        bodySmallEmphasized = emph("bodySmall", 500, family),
        labelLargeEmphasized = emph("labelLarge", 700, labelFamily),
        labelMediumEmphasized = emph("labelMedium", 700, labelFamily),
        labelSmallEmphasized = emph("labelSmall", 700, labelFamily),
    )
}

private data class ToneSpec(
    val primaryChroma: Double,
    val secondaryChroma: Double,
    val tertiaryChroma: Double,
    val tertiaryHueShift: Double,
    val neutralChroma: Double,
    val neutralVariantChroma: Double,
)

private fun presetToneSpec(seed: Color, seedChroma: Double): ToneSpec = when (seed.value) {
    // Изумрудная мята (Emerald Mint)
    Color(0xFF18A97C).value -> ToneSpec(
        primaryChroma = 0.13,
        secondaryChroma = 0.06,
        tertiaryChroma = 0.10,
        tertiaryHueShift = 0.52,
        neutralChroma = 0.011,
        neutralVariantChroma = 0.022,
    )
    // Тёплый винил / Янтарь (Warm Vinyl / Amber)
    Color(0xFFD8842B).value -> ToneSpec(
        primaryChroma = 0.13,
        secondaryChroma = 0.065,
        tertiaryChroma = 0.105,
        tertiaryHueShift = -0.58,
        neutralChroma = 0.013,
        neutralVariantChroma = 0.025,
    )
    // Полуночный сапфир (Midnight Sapphire)
    Color(0xFF3A6BD4).value -> ToneSpec(
        primaryChroma = 0.14,
        secondaryChroma = 0.065,
        tertiaryChroma = 0.11,
        tertiaryHueShift = 0.62,
        neutralChroma = 0.012,
        neutralVariantChroma = 0.024,
    )
    // Рубиновый вельвет (Ruby Velvet)
    Color(0xFFC63D5D).value -> ToneSpec(
        primaryChroma = 0.14,
        secondaryChroma = 0.065,
        tertiaryChroma = 0.105,
        tertiaryHueShift = -0.62,
        neutralChroma = 0.011,
        neutralVariantChroma = 0.022,
    )
    // Студийный графит (Monochrome Slate)
    Color(0xFF6E7681).value -> ToneSpec(
        primaryChroma = 0.028,
        secondaryChroma = 0.018,
        tertiaryChroma = 0.032,
        tertiaryHueShift = 0.45,
        neutralChroma = 0.008,
        neutralVariantChroma = 0.015,
    )
    else -> {
        val c = if (seedChroma < 0.04) 0.035 else seedChroma.coerceIn(0.10, 0.21)
        ToneSpec(
            primaryChroma = c * 0.78,
            secondaryChroma = c * 0.38,
            tertiaryChroma = c * 0.56,
            tertiaryHueShift = 0.85,
            neutralChroma = (c * 0.065).coerceAtLeast(0.008),
            neutralVariantChroma = (c * 0.13).coerceAtLeast(0.014),
        )
    }
}

/**
 * OKLCH-based tonal M3 color scheme. All text/role pairs meet WCAG AA (≥ 4.5:1), outline/surface
 * ≥ 3:1; AMOLED keeps background/surface/surfaceContainerLowest pure black. Covered by
 * `SpotikThemeTest` across all presets, cover/matugen seeds and arbitrary hues.
 */
private fun oklchColorScheme(seed: Color, dark: Boolean, amoled: Boolean = false): ColorScheme {
    val seedLch = srgbToOklch(seed.red, seed.green, seed.blue)
    val h = seedLch.h
    val spec = presetToneSpec(seed, seedLch.c)
    fun primary(t: Int) = oklch(t, spec.primaryChroma, h)
    fun secondary(t: Int) = oklch(t, spec.secondaryChroma, h)
    fun tertiary(t: Int) = oklch(t, spec.tertiaryChroma, h + spec.tertiaryHueShift)
    fun neutral(t: Int) = oklch(t, spec.neutralChroma, h)
    fun neutralVariant(t: Int) = oklch(t, spec.neutralVariantChroma, h)
    fun error(t: Int) = oklch(t, 0.19, 0.45)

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

fun spotikColorScheme(seed: Color, dark: Boolean, amoled: Boolean = false): ColorScheme {
    if (seed.value == SpotikTokens.Seed.value) {
        val base = if (dark || amoled) PixelDarkColorScheme else PixelLightColorScheme
        return if (amoled) base.withAmoledSurfaces() else base
    }
    val base = oklchColorScheme(seed, dark || amoled, amoled = false)
    val withFixed = base.copy(
        primaryFixed = PixelLightColorScheme.primaryFixed,
        primaryFixedDim = PixelLightColorScheme.primaryFixedDim,
        onPrimaryFixed = PixelLightColorScheme.onPrimaryFixed,
        onPrimaryFixedVariant = PixelLightColorScheme.onPrimaryFixedVariant,
        secondaryFixed = PixelLightColorScheme.secondaryFixed,
        secondaryFixedDim = PixelLightColorScheme.secondaryFixedDim,
        onSecondaryFixed = PixelLightColorScheme.onSecondaryFixed,
        onSecondaryFixedVariant = PixelLightColorScheme.onSecondaryFixedVariant,
        tertiaryFixed = PixelLightColorScheme.tertiaryFixed,
        tertiaryFixedDim = PixelLightColorScheme.tertiaryFixedDim,
        onTertiaryFixed = PixelLightColorScheme.onTertiaryFixed,
        onTertiaryFixedVariant = PixelLightColorScheme.onTertiaryFixedVariant,
    )
    return if (amoled) withFixed.withAmoledSurfaces() else withFixed
}

@Composable
private fun animateColorScheme(
    target: ColorScheme,
    spec: FiniteAnimationSpec<Color>,
): ColorScheme {
    @Composable
    fun anim(c: Color): Color = animateColorAsState(targetValue = c, animationSpec = spec, label = "themeColor").value

    return target.copy(
        primary = anim(target.primary),
        onPrimary = anim(target.onPrimary),
        primaryContainer = anim(target.primaryContainer),
        onPrimaryContainer = anim(target.onPrimaryContainer),
        inversePrimary = anim(target.inversePrimary),
        secondary = anim(target.secondary),
        onSecondary = anim(target.onSecondary),
        secondaryContainer = anim(target.secondaryContainer),
        onSecondaryContainer = anim(target.onSecondaryContainer),
        tertiary = anim(target.tertiary),
        onTertiary = anim(target.onTertiary),
        tertiaryContainer = anim(target.tertiaryContainer),
        onTertiaryContainer = anim(target.onTertiaryContainer),
        background = anim(target.background),
        onBackground = anim(target.onBackground),
        surface = anim(target.surface),
        onSurface = anim(target.onSurface),
        surfaceVariant = anim(target.surfaceVariant),
        onSurfaceVariant = anim(target.onSurfaceVariant),
        surfaceTint = anim(target.surfaceTint),
        inverseSurface = anim(target.inverseSurface),
        inverseOnSurface = anim(target.inverseOnSurface),
        error = anim(target.error),
        onError = anim(target.onError),
        errorContainer = anim(target.errorContainer),
        onErrorContainer = anim(target.onErrorContainer),
        outline = anim(target.outline),
        outlineVariant = anim(target.outlineVariant),
        surfaceBright = anim(target.surfaceBright),
        surfaceContainer = anim(target.surfaceContainer),
        surfaceContainerHigh = anim(target.surfaceContainerHigh),
        surfaceContainerHighest = anim(target.surfaceContainerHighest),
        surfaceContainerLow = anim(target.surfaceContainerLow),
        surfaceContainerLowest = anim(target.surfaceContainerLowest),
        surfaceDim = anim(target.surfaceDim),
    )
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
    val targetColors = scheme ?: remember(seed, darkTheme, amoled) { spotikColorScheme(seed, darkTheme, amoled) }
    val motionScheme = remember { MotionScheme.expressive() }
    val colors = animateColorScheme(targetColors, motionScheme.defaultEffectsSpec())
    SideEffect { SpotikPalette.current = colors }
    val family = spotikFontFamily(opsz = 16f)
    val displayFamily = spotikFontFamily(opsz = 36f)
    val labelFamily = spotikFontFamily(opsz = 12f)
    val typography = remember(family, displayFamily, labelFamily) {
        spotikTypography(family = family, displayFamily = displayFamily, labelFamily = labelFamily)
    }
    val densityOverride = LocalSpotikUiScale.current
    val parentDensity = LocalDensity.current
    val appliedDensity = remember(densityOverride, parentDensity) {
        if (densityOverride != null && densityOverride.isFinite() && densityOverride > 0f) {
            Density(densityOverride, parentDensity.fontScale)
        } else {
            parentDensity
        }
    }
    MaterialExpressiveTheme(
        colorScheme = colors,
        motionScheme = motionScheme,
        shapes = SpotikTokens.Shapes,
        typography = typography,
    ) {
        CompositionLocalProvider(
            LocalDensity provides appliedDensity,
            LocalTextStyle provides typography.bodyLarge,
            LocalRustifyDarkTheme provides (darkTheme || amoled),
            LocalRustifyAmoledTheme provides amoled,
        ) { content() }
    }
}

/** True when the app is in dark mode (also always true for AMOLED). */
val LocalRustifyDarkTheme = staticCompositionLocalOf { true }
val LocalRustifyAmoledTheme = staticCompositionLocalOf { false }

/** Background of a group of song rows (visible on pure-black AMOLED). */
val androidx.compose.material3.ColorScheme.songGroupContainer: Color
    @Composable get() = if (LocalRustifyAmoledTheme.current) surfaceContainer else surfaceContainerLow.copy(alpha = 0.5f)

/** Absolute desktop UI density override (null = platform default; set by desktopApp Main). */
val LocalSpotikUiScale = staticCompositionLocalOf<Float?> { null }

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
