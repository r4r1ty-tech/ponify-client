package com.varuna.rustify.platform

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.double
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** One typography entry of the shared Spotik design tokens (kept in `design-tokens.json`). */
data class TypographyToken(
    val size: Double,
    val lineHeight: Double,
    val weight: Int,
    val tracking: Double,
)

/** Parsed `design-tokens.json`: the cross-platform contract shared with PixelPlayer in P9. */
data class SpotikDesignSpec(
    val seed: String,
    val radii: Map<String, Int>,
    val spacing: Map<String, Int>,
    val typography: Map<String, TypographyToken>,
    val colorRoles: List<String>,
)

/**
 * Shared Spotik design tokens (P0/L2, `docs/spec/06-LINUX-APP.md` §6, Q7).
 *
 * The JSON file `design-tokens.json` at the repository root is the single source of truth for
 * values shared with the Android PixelPlayer fork; [load] parses it and `SpotikThemeContractTest`
 * asserts parity between that file and these Kotlin constants. Android parity will be wired in
 * P9/PixelPlayer theme work; until then the same JSON is copied verbatim into that fork.
 */
object SpotikDesignTokens {
    const val SEED_HEX: String = "#6C4FF5"

    // Radii 4/8/12/16/20/28/32/48.
    const val RADIUS_XS: Int = 4
    const val RADIUS_SM: Int = 8
    const val RADIUS_MD: Int = 12
    const val RADIUS_LG: Int = 16
    const val RADIUS_XL: Int = 20
    const val RADIUS_XXL: Int = 28
    const val RADIUS_XXXL: Int = 32
    const val RADIUS_HUGE: Int = 48
    const val RADIUS_CARD: Int = 24
    const val RADIUS_ROW: Int = 20
    const val RADIUS_ROW_SMALL: Int = 18
    const val RADIUS_COVER_SM: Int = 12
    const val RADIUS_COVER_MD: Int = 18
    const val RADIUS_COVER_LG: Int = 22
    const val RADIUS_GROUP: Int = 24
    const val RADIUS_SEGMENTED_ROW: Int = 10
    const val RADIUS_SEGMENTED_GAP: Int = 2
    const val RADIUS_SHEET: Int = 28
    const val RADIUS_DIALOG: Int = 28

    // Spacing 4/8/12/16/24.
    const val SPACE_XS: Int = 4
    const val SPACE_SM: Int = 8
    const val SPACE_MD: Int = 12
    const val SPACE_LG: Int = 16
    const val SPACE_XL: Int = 24

    val radii: Map<String, Int> = linkedMapOf(
        "xs" to RADIUS_XS,
        "sm" to RADIUS_SM,
        "md" to RADIUS_MD,
        "lg" to RADIUS_LG,
        "xl" to RADIUS_XL,
        "xxl" to RADIUS_XXL,
        "xxxl" to RADIUS_XXXL,
        "huge" to RADIUS_HUGE,
        "card" to RADIUS_CARD,
        "row" to RADIUS_ROW,
        "rowSmall" to RADIUS_ROW_SMALL,
        "coverSm" to RADIUS_COVER_SM,
        "coverMd" to RADIUS_COVER_MD,
        "coverLg" to RADIUS_COVER_LG,
        "group" to RADIUS_GROUP,
        "segmentedRow" to RADIUS_SEGMENTED_ROW,
        "segmentedGap" to RADIUS_SEGMENTED_GAP,
        "sheet" to RADIUS_SHEET,
        "dialog" to RADIUS_DIALOG,
    )

    val spacing: Map<String, Int> = linkedMapOf(
        "xs" to SPACE_XS,
        "sm" to SPACE_SM,
        "md" to SPACE_MD,
        "lg" to SPACE_LG,
        "xl" to SPACE_XL,
    )

    val typography: Map<String, TypographyToken> = linkedMapOf(
        "displayLarge" to TypographyToken(48.0, 56.0, 700, 0.0),
        "displayMedium" to TypographyToken(36.0, 44.0, 700, 0.0),
        "displaySmall" to TypographyToken(30.0, 38.0, 400, 0.0),
        "headlineLarge" to TypographyToken(32.0, 40.0, 600, 0.0),
        "headlineMedium" to TypographyToken(28.0, 36.0, 600, 0.0),
        "headlineSmall" to TypographyToken(24.0, 32.0, 600, 0.0),
        "titleLarge" to TypographyToken(22.0, 28.0, 400, 0.0),
        "titleMedium" to TypographyToken(18.0, 24.0, 500, 0.15),
        "titleSmall" to TypographyToken(14.0, 20.0, 500, 0.1),
        "bodyLarge" to TypographyToken(16.0, 24.0, 400, 0.5),
        "bodyMedium" to TypographyToken(14.0, 20.0, 400, 0.25),
        "bodySmall" to TypographyToken(12.0, 16.0, 400, 0.4),
        "labelLarge" to TypographyToken(16.0, 20.0, 500, 0.1),
        "labelMedium" to TypographyToken(14.0, 16.0, 500, 0.5),
        "labelSmall" to TypographyToken(11.0, 16.0, 500, 0.5),
    )

    val colorRoles: List<String> = listOf(
        "primary", "onPrimary", "primaryContainer", "onPrimaryContainer", "inversePrimary",
        "secondary", "onSecondary", "secondaryContainer", "onSecondaryContainer",
        "tertiary", "onTertiary", "tertiaryContainer", "onTertiaryContainer",
        "background", "onBackground", "surface", "onSurface", "surfaceVariant", "onSurfaceVariant",
        "surfaceTint", "inverseSurface", "inverseOnSurface",
        "error", "onError", "errorContainer", "onErrorContainer",
        "outline", "outlineVariant", "scrim",
        "surfaceBright", "surfaceDim",
        "surfaceContainerLowest", "surfaceContainerLow", "surfaceContainer",
        "surfaceContainerHigh", "surfaceContainerHighest",
        "primaryFixed", "primaryFixedDim", "onPrimaryFixed", "onPrimaryFixedVariant",
        "secondaryFixed", "secondaryFixedDim", "onSecondaryFixed", "onSecondaryFixedVariant",
        "tertiaryFixed", "tertiaryFixedDim", "onTertiaryFixed", "onTertiaryFixedVariant",
    )

    /** Parses the shared JSON contract; throws on missing/malformed tokens. */
    fun parse(json: String): SpotikDesignSpec {
        val root = Json.parseToJsonElement(json).jsonObject
        fun intMap(name: String): Map<String, Int> =
            root.getValue(name).jsonObject.mapValues { it.value.jsonPrimitive.int }
        val typography = root.getValue("typography").jsonObject.mapValues { (_, raw) ->
            val obj = raw.jsonObject
            TypographyToken(
                size = obj.getValue("size").jsonPrimitive.double,
                lineHeight = obj.getValue("lineHeight").jsonPrimitive.double,
                weight = obj.getValue("weight").jsonPrimitive.int,
                tracking = obj.getValue("tracking").jsonPrimitive.double,
            )
        }
        return SpotikDesignSpec(
            seed = root.getValue("seed").jsonPrimitive.content,
            radii = intMap("radii"),
            spacing = intMap("spacing"),
            typography = typography,
            colorRoles = root.getValue("colorRoles").let { arr ->
                (arr as kotlinx.serialization.json.JsonArray).map { it.jsonPrimitive.content }
            },
        )
    }

    /** The in-code equivalent of `design-tokens.json` (used by parity tests and future loaders). */
    fun spec(): SpotikDesignSpec = SpotikDesignSpec(
        seed = SEED_HEX,
        radii = radii,
        spacing = spacing,
        typography = typography,
        colorRoles = colorRoles,
    )
}
