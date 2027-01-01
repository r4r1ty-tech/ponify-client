package com.varuna.rustify.ponify.download

import java.io.IOException
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody
import okio.Buffer
import okio.BufferedSource
import okio.Source
import okio.Timeout
import okio.buffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ChunkedDownloadClientTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun adaptiveChunkSizerShrinksOnFailureAndGrowsAfterThreeFastChunks() {
        val sizer = AdaptiveChunkSizer()
        assertEquals(1024 * 1024, sizer.currentChunkSize)

        sizer.onFailure()
        assertEquals(512 * 1024, sizer.currentChunkSize)

        sizer.onFailure()
        assertEquals(256 * 1024, sizer.currentChunkSize)

        sizer.onFailure()
        assertEquals(128 * 1024, sizer.currentChunkSize)

        // Floor stays at 128 KiB.
        sizer.onFailure()
        assertEquals(128 * 1024, sizer.currentChunkSize)

        // Two fast chunks do not yet promote.
        sizer.onChunkSuccess(bytes = 128 * 1024L, elapsedMs = 200L)
        sizer.onChunkSuccess(bytes = 128 * 1024L, elapsedMs = 200L)
        assertEquals(128 * 1024, sizer.currentChunkSize)

        // Third consecutive fast chunk promotes to 256 KiB.
        sizer.onChunkSuccess(bytes = 128 * 1024L, elapsedMs = 200L)
        assertEquals(256 * 1024, sizer.currentChunkSize)

        // Slow chunk resets streak.
        sizer.onChunkSuccess(bytes = 64 * 1024L, elapsedMs = 5_000L)
        sizer.onChunkSuccess(bytes = 256 * 1024L, elapsedMs = 500L)
        sizer.onChunkSuccess(bytes = 256 * 1024L, elapsedMs = 500L)
        assertEquals(256 * 1024, sizer.currentChunkSize)
        sizer.onChunkSuccess(bytes = 256 * 1024L, elapsedMs = 500L)
        assertEquals(512 * 1024, sizer.currentChunkSize)
    }

    @Test
    fun partStoreTruncatesLongerPartAndDeletesOnMismatch() {
        val dir = tempFolder.newFolder("partstore")
        val store = ChunkedPartStore(dir, "dl")
        store.append().use { it.write(ByteArray(120) { 7 }) }
        store.save(
            PartialDownloadMeta(
                trackId = "t1",
                sourceKey = "src:1",
                urlOrSource = "https://example.com/a.flac",
                downloadedBytes = 80L,
                totalBytes = 200L,
            )
        )
        val opened = store.openOrReset("src:1")
        assertNotNull(opened)
        assertEquals(80L, store.partLength)

        // Mismatched sourceKey wipes both files.
        assertNull(store.openOrReset("src:other"))
        assertEquals(0L, store.partLength)
    }

    @Test
    fun resumesAfterMidChunkIoExceptionAndPreservesBytes() = runBlocking {
        val payload = ByteArray(1024) { (it % 251).toByte() }
        val etag = "\"etag-v1\""
        var callCount = 0
        val delays = mutableListOf<Long>()
        val client = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val req = chain.request()
                callCount++
                val range = req.header("Range") ?: error("missing Range")
                val start = range.removePrefix("bytes=").substringBefore('-').toInt()
                val end = minOf(payload.size - 1, start + 255)
                val slice = payload.copyOfRange(start, end + 1)
                if (callCount == 1) {
                    // Fail mid-chunk after delivering the first 100 bytes.
                    val failingBody = object : ResponseBody() {
                        override fun contentType(): MediaType = "audio/flac".toMediaType()
                        override fun contentLength(): Long = slice.size.toLong()
                        override fun source(): BufferedSource = object : Source {
                            private var sent = false
                            override fun read(sink: Buffer, byteCount: Long): Long {
                                if (!sent) {
                                    sent = true
                                    sink.write(slice, 0, 100)
                                    return 100L
                                }
                                throw IOException("simulated drop mid-chunk")
                            }
                            override fun timeout(): Timeout = Timeout.NONE
                            override fun close() = Unit
                        }.buffer()
                    }
                    Response.Builder()
                        .request(req)
                        .protocol(Protocol.HTTP_1_1)
                        .code(206)
                        .message("Partial Content")
                        .header("Content-Type", "audio/flac")
                        .header("Content-Range", "bytes $start-$end/${payload.size}")
                        .header("ETag", etag)
                        .body(failingBody)
                        .build()
                } else {
                    Response.Builder()
                        .request(req)
                        .protocol(Protocol.HTTP_1_1)
                        .code(206)
                        .message("Partial Content")
                        .header("Content-Type", "audio/flac")
                        .header("Content-Range", "bytes $start-$end/${payload.size}")
                        .header("ETag", etag)
                        .body(Buffer().write(slice).let { buf ->
                            object : ResponseBody() {
                                override fun contentType(): MediaType = "audio/flac".toMediaType()
                                override fun contentLength(): Long = slice.size.toLong()
                                override fun source(): BufferedSource = buf
                            }
                        })
                        .build()
                }
            }
            .build()

        val chunked = ChunkedDownloadClient(
            client = client,
            delayFn = { delays += it },
            baseBackoffMs = 10L,
            maxBackoffMs = 50L,
        )
        val targetDir = tempFolder.newFolder("midchunk")
        val outcome = chunked.download(
            ChunkedDownloadRequest(
                jobId = "j1",
                trackId = "t1",
                sourceKey = "src:midchunk",
                initialUrl = "https://example.com/a.flac",
                targetDir = targetDir,
                stem = "dl",
            )
        )
        assertTrue("expected Done, got $outcome", outcome is ChunkedDownloadOutcome.Done)
        val done = outcome as ChunkedDownloadOutcome.Done
        assertEquals(payload.size.toLong(), done.bytes)
        assertTrue(payload.contentEquals(done.file.readBytes()))
        assertTrue("expected retry backoff delay", delays.isNotEmpty())
        assertTrue("expected resume from offset 100", callCount >= 2)
    }

    @Test
    fun restartsCleanlyWhenEtagOrProxySourceChanges() = runBlocking {
        val v1 = ByteArray(400) { 1 }
        val v2 = ByteArray(400) { 2 }
        var step = 0
        val client = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val req = chain.request()
                step++
                val range = req.header("Range") ?: "bytes=0-399"
                val start = range.removePrefix("bytes=").substringBefore('-').toInt()
                when (step) {
                    1 -> build206(req, v1.copyOfRange(0, 150), 0, 149, v1.size, "\"v1\"", "youtube")
                    2 -> build206(req, v2.copyOfRange(start, v2.size), start, v2.size - 1, v2.size, "\"v2\"", "innertube")
                    else -> build206(req, v2.copyOfRange(start, v2.size), start, v2.size - 1, v2.size, "\"v2\"", "innertube")
                }
            }
            .build()

        val chunked = ChunkedDownloadClient(client = client, delayFn = {})
        val targetDir = tempFolder.newFolder("restart")
        val outcome = chunked.download(
            ChunkedDownloadRequest(
                jobId = "j2",
                trackId = "t2",
                sourceKey = "src:restart",
                initialUrl = "https://example.com/proxy",
                targetDir = targetDir,
                stem = "dl",
            )
        )
        assertTrue("expected Done, got $outcome", outcome is ChunkedDownloadOutcome.Done)
        val done = outcome as ChunkedDownloadOutcome.Done
        assertEquals("innertube", done.proxySource)
        assertTrue(v2.contentEquals(done.file.readBytes()))
    }

    @Test
    fun handles200NoRangeFallbackAnd416ExactCompletion() = runBlocking {
        val payload = "fLaC".toByteArray() + ByteArray(100) { 9 }
        val client200 = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val req = chain.request()
                Response.Builder()
                    .request(req)
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .header("Content-Type", "audio/flac")
                    .header("Content-Length", payload.size.toString())
                    .body(object : ResponseBody() {
                        override fun contentType(): MediaType = "audio/flac".toMediaType()
                        override fun contentLength(): Long = payload.size.toLong()
                        override fun source(): BufferedSource = Buffer().write(payload)
                    })
                    .build()
            }
            .build()

        val dir200 = tempFolder.newFolder("no_range")
        val out200 = ChunkedDownloadClient(client = client200, delayFn = {}).download(
            ChunkedDownloadRequest(
                jobId = "j200",
                trackId = "t200",
                sourceKey = "src:200",
                initialUrl = "https://example.com/full.flac",
                targetDir = dir200,
                stem = "dl",
            )
        )
        assertTrue(out200 is ChunkedDownloadOutcome.Done)
        assertTrue(payload.contentEquals((out200 as ChunkedDownloadOutcome.Done).file.readBytes()))

        // 416 with bytes */total matching existing offset finishes cleanly as Done.
        val dir416 = tempFolder.newFolder("exact_416")
        val store = ChunkedPartStore(dir416, "dl")
        store.append().use { it.write(payload) }
        store.save(
            PartialDownloadMeta(
                trackId = "t416",
                sourceKey = "src:416",
                urlOrSource = "https://example.com/done.flac",
                downloadedBytes = payload.size.toLong(),
                totalBytes = null,
            )
        )
        val client416 = OkHttpClient.Builder()
            .addInterceptor { chain ->
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(416)
                    .message("Range Not Satisfiable")
                    .header("Content-Range", "bytes */${payload.size}")
                    .body(object : ResponseBody() {
                        override fun contentType(): MediaType? = null
                        override fun contentLength(): Long = 0L
                        override fun source(): BufferedSource = Buffer()
                    })
                    .build()
            }
            .build()
        val out416 = ChunkedDownloadClient(client = client416, delayFn = {}).download(
            ChunkedDownloadRequest(
                jobId = "j416",
                trackId = "t416",
                sourceKey = "src:416",
                initialUrl = "https://example.com/done.flac",
                targetDir = dir416,
                stem = "dl",
            )
        )
        assertTrue("expected Done on exact 416, got $out416", out416 is ChunkedDownloadOutcome.Done)
        assertEquals(payload.size.toLong(), (out416 as ChunkedDownloadOutcome.Done).bytes)
    }

    private fun build206(
        req: okhttp3.Request,
        data: ByteArray,
        start: Int,
        end: Int,
        total: Int,
        etag: String,
        proxySource: String,
    ): Response = Response.Builder()
        .request(req)
        .protocol(Protocol.HTTP_1_1)
        .code(206)
        .message("Partial Content")
        .header("Content-Type", "audio/flac")
        .header("Content-Range", "bytes $start-$end/$total")
        .header("ETag", etag)
        .header(ChunkedDownloadClient.HEADER_PROXY_SOURCE, proxySource)
        .body(object : ResponseBody() {
            override fun contentType(): MediaType = "audio/flac".toMediaType()
            override fun contentLength(): Long = data.size.toLong()
            override fun source(): BufferedSource = Buffer().write(data)
        })
        .build()
}
