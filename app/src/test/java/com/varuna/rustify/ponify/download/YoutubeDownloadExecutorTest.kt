package com.varuna.rustify.ponify.download

import java.io.File
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.schabi.newpipe.extractor.exceptions.ContentNotAvailableException
import org.schabi.newpipe.extractor.exceptions.ReCaptchaException

class YoutubeDownloadExecutorTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun outcomeMapperHandlesContentNotAvailableAndReCaptcha() {
        val unavailable = YoutubeOutcomeMapper.fromExtractionError(
            ContentNotAvailableException("Stream unavailable"),
            backoffMs = 30_000L,
        )
        assertEquals(DownloadOutcome.NeedsManual("youtube_unavailable"), unavailable)

        val notFound = YoutubeOutcomeMapper.fromExtractionError(
            ContentNotAvailableException("Video unavailable"),
            backoffMs = 30_000L,
        )
        assertEquals(DownloadOutcome.NeedsManual("youtube_not_found"), notFound)

        val rateLimited = YoutubeOutcomeMapper.fromExtractionError(
            ReCaptchaException("rate limited", "https://www.youtube.com/watch?v=dQw4w9WgXcQ"),
            backoffMs = 15_000L,
        )
        assertEquals(DownloadOutcome.Retry("youtube_rate_limited", 15_000L), rateLimited)
    }

    @Test
    fun executorSafelyReturnsOutcomeWithoutAndroidContextWhenExtractionFails() = runBlocking {
        val executor = YoutubeDownloadExecutor(
            client = OkHttpClient(),
            backoffMs = 5_000L,
            extractor = YoutubeExtractor { throw ContentNotAvailableException("Stream unavailable") },
            context = null,
        )
        val outcome = executor.download(
            jobId = "job_1",
            recipe = RecipeDto(type = "youtube", videoId = "dQw4w9WgXcQ"),
            pinned = null,
            targetDir = tempFolder.newFolder("yt"),
            onProgress = { _, _ -> },
        )
        assertEquals(DownloadOutcome.NeedsManual("youtube_unavailable"), outcome)
    }

    @Test
    fun proguardRulesKeepLibtorrentAndNewPipe() {
        val proguardFile = listOf(
            File("proguard-rules.pro"),
            File("app/proguard-rules.pro"),
        ).firstOrNull { it.isFile }
            ?: error("proguard-rules.pro not found from ${File(".").absolutePath}")

        val rules = proguardFile.readText()
        assertTrue(rules.contains("-keep class org.libtorrent4j.**"))
        assertTrue(rules.contains("-keep class org.libtorrent4j.swig.**"))
        assertTrue(rules.contains("-keep class org.schabi.newpipe.**"))
        assertTrue(rules.contains("-keep class com.kyant.taglib.**"))
        assertTrue(rules.contains("-keep class org.jaudiotagger.**"))
        assertTrue(rules.contains("-keep class org.mozilla.javascript.**"))
        assertTrue(rules.contains("-keep class org.jsoup.**"))
    }
}
