package com.varuna.rustify.ponify.download

import androidx.media3.muxer.OggMuxer
import com.varuna.rustify.spotik.core.Track
import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.schabi.newpipe.extractor.exceptions.ReCaptchaException

class OggMuxerAndTagPlanTest {

    @Test
    fun oggMuxerAndYoutubeHelpersAreWiredCorrectly() {
        assertNotNull(OggMuxer.Builder::class.java)
        assertEquals(
            "dQw4w9WgXcQ",
            YoutubeRecipeSupport.videoId(RecipeDto(type = "youtube", url = "https://youtu.be/dQw4w9WgXcQ")),
        )
        assertEquals(251, YoutubeRecipeSupport.selectItag(listOf(139, 140, 251)))
        assertEquals("opus", YoutubeRecipeSupport.formatForItag(251))
        assertEquals("m4a", YoutubeRecipeSupport.formatForItag(140))

        val recaptcha = YoutubeOutcomeMapper.fromExtractionError(ReCaptchaException("bot", "https://yt"), 5_000L)
        assertEquals(DownloadOutcome.Retry("youtube_rate_limited", 5_000L), recaptcha)
        val io = YoutubeOutcomeMapper.fromExtractionError(IOException("reset"), 5_000L)
        assertEquals(DownloadOutcome.Retry("network_error", 5_000L), io)
    }

    @Test
    fun tagPlanWritesAllStandardTagsIncludingGenreAndLyrics() {
        val track = Track(
            id = "trk_tags",
            title = "Track One",
            artists = listOf("Artist A", "Artist B"),
            album = "Debut",
            albumArtist = "Artist A",
            isrc = "USABC1234567",
            trackNo = 3,
            discNo = 2,
            releaseDate = "2026-05-01",
            genres = listOf("Electronic", "Synth"),
            lyrics = "Hello world",
        )
        val tags = SpotikTagPlan.build(track)
        assertEquals(listOf("Track One"), tags["TITLE"]!!.toList())
        assertEquals(listOf("Artist A", "Artist B"), tags["ARTIST"]!!.toList())
        assertEquals(listOf("Debut"), tags["ALBUM"]!!.toList())
        assertEquals(listOf("Artist A"), tags["ALBUMARTIST"]!!.toList())
        assertEquals(listOf("USABC1234567"), tags["ISRC"]!!.toList())
        assertEquals(listOf("3"), tags["TRACKNUMBER"]!!.toList())
        assertEquals(listOf("2"), tags["DISCNUMBER"]!!.toList())
        assertEquals(listOf("2026-05-01"), tags["DATE"]!!.toList())
        assertEquals(listOf("Electronic", "Synth"), tags["GENRE"]!!.toList())
        assertEquals(listOf("Hello world"), tags["LYRICS"]!!.toList())
    }

    @Test
    fun mediaStorePlannerUsesMusicPonifyAndSanitizesSegments() {
        val track = Track(
            id = "trk_ms",
            title = "A/B\\Title",
            artists = listOf("Bad/Artist"),
            album = "..",
        )
        val plan = SpotikMediaStorePlanner.plan(track, "alac")
        assertEquals("Music/Ponify/Bad_Artist/Unknown/", plan.relativeDir)
        assertEquals("A_B_Title.m4a", plan.displayName)
        assertEquals("Bad_Artist/Unknown/A_B_Title.m4a", plan.relativePath)
        assertEquals("audio/mp4", plan.mimeType)
    }

    @Test
    fun torrentEngineHasSeedingDisabledPositiveUploadCapAndSelectorPicksWantedFile() {
        val engine = LibtorrentTorrentEngine()
        assertFalse(engine.seedingEnabled)
        // libtorrent treats 0 as unlimited upload; verify cap is strictly positive.
        assertTrue(engine.effectiveUploadRateLimitBytesPerSec() > 0)
        assertEquals(
            LibtorrentTorrentEngine.UPLOAD_LIMIT_BYTES_PER_SEC,
            engine.effectiveUploadRateLimitBytesPerSec(),
        )

        val files = listOf("Album/cover.jpg", "Album/01 - Intro.flac", "Album/02 - Main.flac")
        assertEquals(2, TorrentFileSelector.select(files, listOf("02 - Main.flac")))
        assertEquals(1, TorrentFileSelector.select(files, null))
        assertEquals(
            "magnet:?xt=urn:btih:${"a".repeat(40)}",
            TorrentDownloadExecutor.buildMagnet(RecipeDto(type = "torrent", infohash = "A".repeat(40))),
        )
    }
}
