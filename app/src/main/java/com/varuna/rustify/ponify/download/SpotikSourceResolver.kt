package com.varuna.rustify.ponify.download

import com.varuna.rustify.spotik.core.SpotikJson
import com.varuna.rustify.spotik.core.Track
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

data class SpotikRecipeResolution(
    val recipes: List<RecipeDto>,
    val manualReason: String? = null,
)

/**
 * Resolves `Track.source` + `Track.alt_sources` into ordered recipes matching `Track.Recipes()`
 * in `fetcher/internal/model/model.go`, with the same size/nesting/secret limits.
 */
class SpotikSourceResolver(
    internal var allowInsecureLocalHttp: Boolean = false,
) {
    fun recipesFor(track: Track): List<RecipeDto> = resolve(track, quality = null).recipes

    fun resolve(
        track: Track,
        quality: PonifyDownloadQuality? = null,
    ): SpotikRecipeResolution {
        val altSources = track.altSources
        if (altSources.size > MAX_ALT_SOURCES) {
            return SpotikRecipeResolution(emptyList(), "alt_sources_too_large")
        }
        val altBytes = altSources.sumOf { recipeJsonSize(it) }
        if (altBytes > MAX_RECIPE_JSON_BYTES) {
            return SpotikRecipeResolution(emptyList(), "alt_sources_too_large")
        }
        val result = mutableListOf<RecipeDto>()
        fun add(obj: JsonObject?, bytes: Int) {
            if (obj == null) return
            if (bytes > MAX_RECIPE_JSON_BYTES) return
            if (containsSecretKeys(obj)) return
            val recipe = RecipeDto.fromJsonObject(obj) ?: return
            if (recipe.type.isBlank()) return
            result += recipe.normalize()
        }
        track.source?.let { add(it, recipeJsonSize(it)) }
        altSources.forEach { add(it, recipeJsonSize(it)) }
        if (result.isEmpty()) {
            return SpotikRecipeResolution(emptyList(), "no_source_recipe")
        }
        if (quality == null) {
            return SpotikRecipeResolution(result, null)
        }
        val effective = quality.resolveEffective()
        val (losslessRaw, lossyRaw) = result.partition { SpotikDownloadPolicy.isRecipeLossless(track, it) }
        val lossless = sortByTransport(losslessRaw)
        val lossy = sortByTransport(lossyRaw)
        return when (effective) {
            PonifyDownloadQuality.LOSSLESS_ONLY -> {
                if (lossless.isEmpty()) {
                    SpotikRecipeResolution(emptyList(), "lossless_unavailable")
                } else {
                    SpotikRecipeResolution(lossless, null)
                }
            }
            PonifyDownloadQuality.LOSSY_HIGH -> SpotikRecipeResolution(lossy + lossless, null)
            PonifyDownloadQuality.BEST_AVAILABLE,
            PonifyDownloadQuality.ASK_EVERY_TIME -> SpotikRecipeResolution(lossless + lossy, null)
        }
    }

    private fun sortByTransport(recipes: List<RecipeDto>): List<RecipeDto> =
        recipes.sortedBy { transportPriority(it.type) }

    private fun transportPriority(type: String): Int = when (type.trim().lowercase()) {
        "http" -> 0
        "torrent" -> 1
        "youtube" -> 2
        else -> 3
    }

    fun validateForDownload(
        track: Track,
        recipe: RecipeDto,
        quality: PonifyDownloadQuality = PonifyDownloadQuality.LOSSLESS_ONLY,
    ): String? = SpotikDownloadPolicy.checkBeforeDownload(track, recipe, allowInsecureLocalHttp, quality)

    fun describeAvailableSources(track: Track): List<String> {
        val recipes = resolve(track, PonifyDownloadQuality.BEST_AVAILABLE).recipes
        return recipes.mapNotNull { recipe ->
            val type = recipe.type.trim().lowercase()
            when (type) {
                "youtube" -> "Opus/AAC (YouTube)"
                "http", "torrent" -> {
                    val codec = SpotikDownloadPolicy.parseQualityCodec(recipe.quality)
                        ?: if (SpotikDownloadPolicy.isRecipeLossless(track, recipe)) {
                            track.format?.takeIf { SpotikDownloadPolicy.isLosslessFormat(it) } ?: "FLAC"
                        } else {
                            track.format?.takeIf { it.isNotBlank() } ?: "Lossy"
                        }
                    val sourceLabel = if (type == "torrent") "Torrent" else "HTTP"
                    "${codec.uppercase()} ($sourceLabel)"
                }
                else -> null
            }
        }.distinct()
    }

    fun isSupportedType(recipe: RecipeDto): Boolean =
        recipe.type.trim().lowercase() in SUPPORTED_TYPES

    /** Rejects recipes with secret-looking keys OR nesting deeper than [MAX_RECIPE_DEPTH]. */
    fun containsSecretKeys(element: JsonElement, depth: Int = 0): Boolean {
        if (depth > MAX_RECIPE_DEPTH) return true
        return when (element) {
            is JsonObject -> element.entries.any { (key, value) ->
                val lower = key.lowercase()
                SECRET_KEY_HINTS.any { lower.contains(it) } || containsSecretKeys(value, depth + 1)
            }
            is JsonArray -> element.any { containsSecretKeys(it, depth + 1) }
            else -> false
        }
    }

    private fun recipeJsonSize(obj: JsonObject): Int =
        SpotikJson.encodeToString(JsonElement.serializer(), obj).toByteArray(Charsets.UTF_8).size

    companion object {
        const val MAX_RECIPE_JSON_BYTES = 65_536
        const val MAX_ALT_SOURCES = 64
        const val MAX_RECIPE_DEPTH = 8
        val SUPPORTED_TYPES = setOf("http", "youtube", "torrent")
        private val SECRET_KEY_HINTS = listOf(
            "cookie", "token", "authorization", "password", "secret", "session", "arl",
        )
    }
}
