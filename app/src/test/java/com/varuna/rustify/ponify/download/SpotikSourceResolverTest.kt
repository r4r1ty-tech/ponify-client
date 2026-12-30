package com.varuna.rustify.ponify.download

import com.varuna.rustify.spotik.core.Track
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SpotikSourceResolverTest {

    @Test
    fun ordersAndFiltersRecipesByPonifyDownloadQuality() {
        val resolver = SpotikSourceResolver()
        val httpFlac = JsonObject(
            mapOf(
                "type" to JsonPrimitive("http"),
                "url" to JsonPrimitive("https://example.com/track.flac"),
                "quality" to JsonPrimitive("flac"),
            )
        )
        val yt = JsonObject(
            mapOf(
                "type" to JsonPrimitive("youtube"),
                "video_id" to JsonPrimitive("dQw4w9WgXcQ"),
            )
        )
        val mixedTrack = Track(
            id = "trk_mixed",
            title = "Song",
            artists = listOf("Artist"),
            format = "flac",
            source = yt,
            altSources = listOf(httpFlac),
        )

        val best = resolver.resolve(mixedTrack, PonifyDownloadQuality.BEST_AVAILABLE)
        assertEquals(listOf("http", "youtube"), best.recipes.map { it.type })

        val losslessOnly = resolver.resolve(mixedTrack, PonifyDownloadQuality.LOSSLESS_ONLY)
        assertEquals(listOf("http"), losslessOnly.recipes.map { it.type })

        val lossyHigh = resolver.resolve(mixedTrack, PonifyDownloadQuality.LOSSY_HIGH)
        assertEquals(listOf("youtube", "http"), lossyHigh.recipes.map { it.type })

        val ytOnlyTrack = mixedTrack.copy(source = yt, altSources = emptyList())
        val noLossless = resolver.resolve(ytOnlyTrack, PonifyDownloadQuality.LOSSLESS_ONLY)
        assertTrue(noLossless.recipes.isEmpty())
        assertEquals("lossless_unavailable", noLossless.manualReason)

        assertEquals(
            listOf("FLAC (HTTP)", "Opus/AAC (YouTube)"),
            resolver.describeAvailableSources(mixedTrack),
        )
    }

    @Test
    fun rejectsRecipesWithSecretKeysAndExcessiveAltSources() {
        val resolver = SpotikSourceResolver()
        val secretRecipe = JsonObject(
            mapOf(
                "type" to JsonPrimitive("http"),
                "url" to JsonPrimitive("https://example.com/a.flac"),
                "authorization" to JsonPrimitive("Bearer hidden"),
            )
        )
        val trackWithSecret = Track(id = "trk_sec", source = secretRecipe)
        val res = resolver.resolve(trackWithSecret)
        assertTrue(res.recipes.isEmpty())
        assertEquals("no_source_recipe", res.manualReason)

        val tooMany = (0..SpotikSourceResolver.MAX_ALT_SOURCES).map { idx ->
            JsonObject(
                mapOf(
                    "type" to JsonPrimitive("http"),
                    "url" to JsonPrimitive("https://example.com/$idx.flac"),
                )
            )
        }
        val bigTrack = Track(id = "trk_big", altSources = tooMany)
        assertEquals("alt_sources_too_large", resolver.resolve(bigTrack).manualReason)
    }
}
