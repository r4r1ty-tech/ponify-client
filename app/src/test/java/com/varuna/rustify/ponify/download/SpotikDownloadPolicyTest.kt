package com.varuna.rustify.ponify.download

import com.varuna.rustify.spotik.core.Track
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SpotikDownloadPolicyTest {

    @Test
    fun qualityDefaultsAndShortAliasesResolveCorrectly() {
        assertEquals(PonifyDownloadQuality.ASK_EVERY_TIME, PonifyDownloadQuality.fromStorage(null))
        assertEquals(PonifyDownloadQuality.ASK_EVERY_TIME, PonifyDownloadQuality.fromStorage("unknown"))
        assertEquals(PonifyDownloadQuality.BEST_AVAILABLE, PonifyDownloadQuality.ASK_EVERY_TIME.resolveEffective())
        assertEquals(PonifyDownloadQuality.BEST_AVAILABLE, PonifyDownloadQuality.fromStorage("best"))
        assertEquals(PonifyDownloadQuality.LOSSLESS_ONLY, PonifyDownloadQuality.fromStorage("lossless"))
        assertEquals(PonifyDownloadQuality.LOSSY_HIGH, PonifyDownloadQuality.fromStorage("lossy"))
    }

    @Test
    fun blocksLossyOnLosslessOnlyButAllowsInBestAndLossyHigh() {
        val track = Track(
            id = "trk_flac",
            title = "Lossless Track",
            artists = listOf("Artist"),
            format = "flac",
            sha256 = "0".repeat(64),
            sizeBytes = 30_000_000L,
        )
        val ytRecipe = RecipeDto(type = "youtube", videoId = "dQw4w9WgXcQ")

        assertEquals(
            "lossy_refused_lossless",
            SpotikDownloadPolicy.checkBeforeDownload(track, ytRecipe, false, PonifyDownloadQuality.LOSSLESS_ONLY),
        )
        assertNull(
            SpotikDownloadPolicy.checkBeforeDownload(track, ytRecipe, false, PonifyDownloadQuality.BEST_AVAILABLE),
        )
        assertNull(
            SpotikDownloadPolicy.checkBeforeDownload(track, ytRecipe, false, PonifyDownloadQuality.LOSSY_HIGH),
        )
        assertEquals(
            "lossy_refused_lossless",
            SpotikDownloadPolicy.checkAfterVerify(track, ytRecipe, "opus", "opus", true, PonifyDownloadQuality.LOSSLESS_ONLY),
        )
        assertNull(
            SpotikDownloadPolicy.checkAfterVerify(track, ytRecipe, "opus", "opus", true, PonifyDownloadQuality.BEST_AVAILABLE),
        )
        assertEquals(
            SpotikExpectedContract.RejectFormat,
            SpotikDownloadPolicy.expectedContract(track, null, "opus", "opus", PonifyDownloadQuality.LOSSLESS_ONLY),
        )
        assertEquals(
            SpotikExpectedContract.None,
            SpotikDownloadPolicy.expectedContract(track, null, "opus", "opus", PonifyDownloadQuality.BEST_AVAILABLE),
        )
    }

    @Test
    fun rejectsInsecureHttpAndCredentialsAndMatchesEquivalentFormats() {
        val track = Track(id = "trk_1", format = "flac")
        assertEquals(
            "insecure_http_recipe",
            SpotikDownloadPolicy.checkBeforeDownload(track, RecipeDto(type = "http", url = "http://example.com/a.flac"), false),
        )
        assertNull(
            SpotikDownloadPolicy.checkBeforeDownload(track, RecipeDto(type = "http", url = "http://127.0.0.1:8080/a.flac"), true),
        )
        assertEquals(
            "manual_required",
            SpotikDownloadPolicy.checkBeforeDownload(track, RecipeDto(type = "http", url = "https://u:p@example.com/a.flac"), false),
        )
        assertTrue(SpotikDownloadPolicy.formatMatches("alac", "m4a", "alac"))
        assertTrue(SpotikDownloadPolicy.formatMatches("wave", "wav"))
        assertTrue(SpotikDownloadPolicy.formatMatches("oga", "opus", "opus"))
    }
}
