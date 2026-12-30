package com.varuna.rustify.ponify.download

import com.varuna.rustify.spotik.core.Track
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class SpotikAudioVerifierTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    private fun sampleFile(name: String, bytes: ByteArray): File =
        tempFolder.newFile(name).apply { writeBytes(bytes) }

    @Test
    fun verifiesDurationToleranceAndStrictShaAndSize() = runBlocking {
        val file = sampleFile("audio.flac", "fLaC0123456789".toByteArray())
        val expectedSha = SpotikDigest.sha256(file)!!
        val recipe = RecipeDto(type = "http", url = "https://example.com/a.flac", quality = "flac")
        val downloadResult = DownloadResult(
            stagingFile = file,
            format = "flac",
            quality = "flac",
            sha256 = expectedSha,
            sizeBytes = file.length(),
            durationMs = 180_000L,
            lossy = false,
            recipe = recipe,
        )
        val verifier = SpotikAudioVerifier(
            probe = object : SpotikAudioProbe {
                override suspend fun probe(file: File): SpotikProbedAudio =
                    SpotikProbedAudio(format = "flac", codec = "flac", durationMs = 182_000L)
            },
            decoder = object : SpotikAudioDecoder {
                override suspend fun decodeFully(file: File): Boolean = true
            },
        )
        val okTrack = Track(
            id = "trk_ok",
            format = "flac",
            durationMs = 180_000L,
            sha256 = expectedSha,
            sizeBytes = file.length(),
        )
        val okRes = verifier.verify(okTrack, recipe, downloadResult)
        assertTrue(okRes.ok)
        assertEquals(182_000L, okRes.info!!.durationMs)

        // Duration mismatch > 3000ms (catches any accidental * 1000L bug too).
        val badDurationTrack = okTrack.copy(durationMs = 100_000L)
        val badDurRes = verifier.verify(badDurationTrack, recipe, downloadResult)
        assertFalse(badDurRes.ok)
        assertEquals("duration_mismatch", badDurRes.errorCode)

        // Strict sha256 mismatch.
        val badShaRes = verifier.verify(okTrack.copy(sha256 = "f".repeat(64)), recipe, downloadResult)
        assertFalse(badShaRes.ok)
        assertEquals("sha_mismatch", badShaRes.errorCode)

        // Strict size mismatch.
        val badSizeRes = verifier.verify(okTrack.copy(sizeBytes = file.length() + 10), recipe, downloadResult)
        assertFalse(badSizeRes.ok)
        assertEquals("size_mismatch", badSizeRes.errorCode)
    }

    @Test
    fun detectsContainerMagicBytesCorrectly() {
        assertEquals("flac", SpotikAudioFormatDetector.detectMagic("fLaC\u0000\u0000\u0000\u0022".toByteArray()))
        assertEquals("wav", SpotikAudioFormatDetector.detectMagic("RIFF\u0000\u0000\u0000\u0000WAVE".toByteArray()))
        assertEquals("mp3", SpotikAudioFormatDetector.detectMagic("ID3\u0003\u0000\u0000".toByteArray()))
        assertEquals("opus", SpotikAudioFormatDetector.detectMagic("OggS\u0000\u0002...OpusHead".toByteArray()))
        assertEquals("ogg", SpotikAudioFormatDetector.detectMagic("OggS\u0000\u0002...\u0001vorbis".toByteArray()))
        assertEquals("m4a", SpotikAudioFormatDetector.detectMagic("\u0000\u0000\u0000\u0020ftypM4A ".toByteArray()))
    }
}
