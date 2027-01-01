package com.varuna.rustify.ponify.download

import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class HttpDownloadExecutorTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    private data class RecordedRequest(val path: String, val headers: Map<String, String>)
    private data class MockResponse(
        val status: Int,
        val statusText: String = "OK",
        val headers: Map<String, String> = emptyMap(),
        val body: ByteArray = ByteArray(0),
    )

    private class LocalHttpServer(
        private val handler: (RecordedRequest) -> MockResponse,
    ) : AutoCloseable {
        private val socket = ServerSocket(0, 16, InetAddress.getByName("127.0.0.1"))
        private val running = AtomicBoolean(true)
        val requests = CopyOnWriteArrayList<RecordedRequest>()
        val port: Int get() = socket.localPort
        val baseUrl: String get() = "http://127.0.0.1:$port"

        private val thread = Thread {
            while (running.get()) {
                val client: Socket = try {
                    socket.accept()
                } catch (_: Exception) {
                    break
                }
                handleClient(client)
            }
        }.apply {
            isDaemon = true
            start()
        }

        private fun handleClient(client: Socket) {
            client.use { s ->
                val reader = BufferedReader(InputStreamReader(s.getInputStream(), Charsets.ISO_8859_1))
                val requestLine = reader.readLine() ?: return
                val path = requestLine.split(' ').getOrNull(1).orEmpty()
                val headers = LinkedHashMap<String, String>()
                while (true) {
                    val line = reader.readLine() ?: break
                    if (line.isEmpty()) break
                    val sep = line.indexOf(':')
                    if (sep > 0) {
                        headers[line.substring(0, sep).trim().lowercase()] = line.substring(sep + 1).trim()
                    }
                }
                val req = RecordedRequest(path, headers)
                requests += req
                val res = handler(req)
                val out = s.getOutputStream()
                val head = buildString {
                    append("HTTP/1.1 ${res.status} ${res.statusText}\r\n")
                    append("Connection: close\r\n")
                    if (!res.headers.keys.any { it.equals("Content-Length", ignoreCase = true) }) {
                        append("Content-Length: ${res.body.size}\r\n")
                    }
                    for ((k, v) in res.headers) append("$k: $v\r\n")
                    append("\r\n")
                }
                out.write(head.toByteArray(Charsets.ISO_8859_1))
                if (res.body.isNotEmpty()) out.write(res.body)
                out.flush()
            }
        }

        override fun close() {
            running.set(false)
            runCatching { socket.close() }
            thread.join(1_000)
        }
    }

    private fun localExecutor(): HttpDownloadExecutor {
        val config = SpotikHttpDownloadConfig(
            allowInsecureLocalHttp = true,
            retryBackoffMs = 1_000L,
        )
        val client = HttpDownloadExecutor.buildStrictClient(config)
        return HttpDownloadExecutor(
            client = client,
            config = config,
            chunkedClient = ChunkedDownloadClient(client = client, delayFn = {}),
        )
    }

    @Test
    fun downloadsResumesWithRangeIfRangeAndRestartsOn416() = runBlocking {
        val fullBytes = "fLaC".toByteArray() + ByteArray(200) { (it % 127).toByte() }
        val etag = "\"v1-strong\""
        var first = true
        LocalHttpServer { req ->
            when {
                req.headers["range"]?.startsWith("bytes=50-") == true && req.headers["if-range"] == etag -> {
                    MockResponse(
                        status = 206,
                        statusText = "Partial Content",
                        headers = mapOf(
                            "Content-Type" to "audio/flac",
                            "Content-Range" to "bytes 50-${fullBytes.size - 1}/${fullBytes.size}",
                            "ETag" to etag,
                        ),
                        body = fullBytes.copyOfRange(50, fullBytes.size),
                    )
                }
                req.path == "/stale.flac" && first -> {
                    first = false
                    MockResponse(status = 416, statusText = "Range Not Satisfiable")
                }
                else -> {
                    MockResponse(
                        status = 200,
                        headers = mapOf("Content-Type" to "audio/flac", "ETag" to etag),
                        body = fullBytes,
                    )
                }
            }
        }.use { server ->
            val targetDir = tempFolder.newFolder("resume")
            val partStore = ChunkedPartStore(targetDir, "download")
            val url = "${server.baseUrl}/track.flac"
            val sourceKey = "$url|"
            partStore.append().use { it.write(fullBytes.copyOfRange(0, 50)) }
            partStore.save(
                PartialDownloadMeta(
                    trackId = "job_resume",
                    sourceKey = sourceKey,
                    urlOrSource = url,
                    etag = etag,
                    contentType = "audio/flac",
                    totalBytes = fullBytes.size.toLong(),
                    downloadedBytes = 50L,
                )
            )

            val exec = localExecutor()
            val outcome = exec.download(
                jobId = "job_resume",
                recipe = RecipeDto(type = "http", url = url),
                pinned = null,
                targetDir = targetDir,
                onProgress = { _, _ -> },
            )
            assertTrue("expected Done, got $outcome", outcome is DownloadOutcome.Done)
            val result = (outcome as DownloadOutcome.Done).result
            assertEquals("flac", result.format)
            assertEquals(fullBytes.size.toLong(), result.sizeBytes)
            assertTrue(fullBytes.contentEquals(result.stagingFile.readBytes()))
            assertTrue(
                "expected Range starting with bytes=50-, got ${server.requests.first().headers["range"]}",
                server.requests.first().headers["range"]?.startsWith("bytes=50-") == true,
            )
            assertEquals(etag, server.requests.first().headers["if-range"])

            // 416 discards stale partial and restarts cleanly with 200.
            val staleDir = tempFolder.newFolder("stale")
            val staleStore = ChunkedPartStore(staleDir, "download")
            val staleUrl = "${server.baseUrl}/stale.flac"
            staleStore.append().use { it.write(ByteArray(99)) }
            staleStore.save(
                PartialDownloadMeta(
                    trackId = "job_stale",
                    sourceKey = "$staleUrl|",
                    urlOrSource = staleUrl,
                    etag = etag,
                    contentType = "audio/flac",
                    totalBytes = fullBytes.size.toLong(),
                    downloadedBytes = 99L,
                )
            )
            val staleOutcome = exec.download(
                jobId = "job_stale",
                recipe = RecipeDto(type = "http", url = staleUrl),
                pinned = null,
                targetDir = staleDir,
                onProgress = { _, _ -> },
            )
            assertTrue("expected Done after 416, got $staleOutcome", staleOutcome is DownloadOutcome.Done)
            assertTrue(fullBytes.contentEquals((staleOutcome as DownloadOutcome.Done).result.stagingFile.readBytes()))
        }
    }

    @Test
    fun followsSafeSameHostRedirectAndBlocksMetadataAndForeignHttpRedirect() = runBlocking {
        val flac = "fLaC1234567890".toByteArray()
        LocalHttpServer { req ->
            when (req.path) {
                "/start.flac" -> MockResponse(
                    status = 302,
                    statusText = "Found",
                    headers = mapOf("Location" to "/final.flac"),
                )
                "/final.flac" -> MockResponse(
                    status = 200,
                    headers = mapOf("Content-Type" to "audio/flac"),
                    body = flac,
                )
                "/to-meta.flac" -> MockResponse(
                    status = 302,
                    statusText = "Found",
                    headers = mapOf("Location" to "http://169.254.169.254/latest/meta-data"),
                )
                "/notfound.flac" -> MockResponse(status = 404, statusText = "Not Found")
                "/ratelimit.flac" -> MockResponse(status = 429, statusText = "Too Many Requests")
                else -> MockResponse(status = 500, statusText = "Error")
            }
        }.use { server ->
            val exec = localExecutor()

            val okOutcome = exec.download(
                "j_redir",
                RecipeDto(type = "http", url = "${server.baseUrl}/start.flac"),
                null,
                tempFolder.newFolder("redir"),
            ) { _, _ -> }
            assertTrue(okOutcome is DownloadOutcome.Done)

            val blocked = exec.download(
                "j_meta",
                RecipeDto(type = "http", url = "${server.baseUrl}/to-meta.flac"),
                null,
                tempFolder.newFolder("meta"),
            ) { _, _ -> }
            assertEquals(DownloadOutcome.Failed("redirect_blocked"), blocked)

            val manual404 = exec.download(
                "j_404",
                RecipeDto(type = "http", url = "${server.baseUrl}/notfound.flac"),
                null,
                tempFolder.newFolder("nf"),
            ) { _, _ -> }
            assertEquals(DownloadOutcome.NeedsManual("http_404"), manual404)

            val retry429 = exec.download(
                "j_429",
                RecipeDto(type = "http", url = "${server.baseUrl}/ratelimit.flac"),
                null,
                tempFolder.newFolder("rl"),
            ) { _, _ -> }
            assertTrue(retry429 is DownloadOutcome.Retry)
            assertEquals("rate_limited", (retry429 as DownloadOutcome.Retry).reason)
        }
    }
}
