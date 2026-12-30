package com.varuna.rustify.ponify.download

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SpotikRecipeDtoTest {

    @Test
    fun normalizeAndCanonicalStripTrackersCredentialsAndQuery() {
        val raw = RecipeDto(
            type = "  HTTP  ",
            url = "https://user:pass@cdn.example.com/track.flac?sig=secret#part",
            quality = " flac ",
            files = listOf("  01 - Song.flac  ", "   "),
        )
        val canonical = raw.canonical()
        assertEquals("http", canonical.type)
        assertEquals("https://cdn.example.com/track.flac", canonical.url)
        assertEquals("flac", canonical.quality)
        assertEquals(listOf("01 - Song.flac"), canonical.files)
    }

    @Test
    fun magnetAndBase32InfohashAreNormalizedToHex40() {
        val base32 = "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA" // 32 A's -> 20 zero bytes
        val hex40 = "0".repeat(40)
        assertEquals(hex40, RecipeDto.normalizeInfoHash(base32))
        assertEquals(
            "magnet:?xt=urn:btih:$hex40",
            RecipeDto.sanitizeMagnet("magnet:?xt=urn:btih:$base32&dn=secret&tr=udp://tracker.test"),
        )
        assertNull(RecipeDto.sanitizeMagnet("magnet:?dn=missing-hash"))
    }

    @Test
    fun youtubeCanonicalExtractsVideoIdAndStripsQuery() {
        val obj = JsonObject(
            mapOf(
                "type" to JsonPrimitive("youtube"),
                "url" to JsonPrimitive("https://www.youtube.com/watch?v=dQw4w9WgXcQ&list=PL123"),
            )
        )
        val parsed = RecipeDto.fromJsonObject(obj)!!.canonical()
        assertEquals("youtube", parsed.type)
        assertEquals("dQw4w9WgXcQ", parsed.videoId)
        assertEquals("https://www.youtube.com/watch", parsed.url)
    }

    @Test
    fun malformedUrlReturnsNullFromCanonicalJsonString() {
        val obj = JsonObject(
            mapOf(
                "type" to JsonPrimitive("http"),
                "url" to JsonPrimitive("http://user:pass@bad url with spaces/file.flac"),
            )
        )
        assertNull(RecipeDto.canonicalJsonString(obj))
    }
}
