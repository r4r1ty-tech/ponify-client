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
    const val SEED_HEX: String = "#1DB954"

    // Radii 4/8/12/16/20/28/32/48.
    const val RADIUS_XS: Int = 4
    const val RADIUS_SM: Int = 8
    const val RADIUS_MD: Int = 12
    const val RADIUS_LG: Int = 16
    const val RADIUS_XL: Int = 20
    const val RADIUS_XXL: Int = 28
    const val RADIUS_XXXL: Int = 32
    const val RADIUS_HUGE: Int = 48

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
    )

    val spacing: Map<String, Int> = linkedMapOf(
        "xs" to SPACE_XS,
        "sm" to SPACE_SM,
        "md" to SPACE_MD,
        "lg" to SPACE_LG,
        "xl" to SPACE_XL,
    )

    val typography: Map<String, TypographyToken> = linkedMapOf(
        "headlineSmall" to TypographyToken(24.0, 32.0, 500, 0.0),
        "titleLarge" to TypographyToken(22.0, 28.0, 600, 0.0),
        "titleMedium" to TypographyToken(16.0, 24.0, 500, 0.15),
        "bodyLarge" to TypographyToken(16.0, 24.0, 400, 0.5),
        "bodyMedium" to TypographyToken(14.0, 20.0, 400, 0.25),
        "labelLarge" to TypographyToken(14.0, 20.0, 500, 0.1),
    )

    val colorRoles: List<String> = listOf(
        "primary", "onPrimary", "primaryContainer", "onPrimaryContainer", "inversePrimary",
        "secondary", "onSecondary", "secondaryContainer", "onSecondaryContainer",
        "tertiary", "onTertiary", "tertiaryContainer", "onTertiaryContainer",
        "background", "onBackground", "surface", "onSurface", "surfaceVariant", "onSurfaceVariant",
        "surfaceTint", "inverseSurface", "inverseOnSurface",
        "error", "onError", "errorContainer", "onErrorContainer",
        "outline", "outlineVariant", "scrim",
        "surfaceDim", "surfaceBright",
        "surfaceContainerLowest", "surfaceContainerLow", "surfaceContainer",
        "surfaceContainerHigh", "surfaceContainerHighest",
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
