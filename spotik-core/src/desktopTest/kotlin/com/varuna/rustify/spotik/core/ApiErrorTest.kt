package com.varuna.rustify.spotik.core

import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import kotlinx.coroutines.runBlocking
import java.io.BufferedInputStream
import java.net.InetAddress
import java.net.ServerSocket
import kotlin.concurrent.thread
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class ApiErrorTest {
    private fun serveOnce(status: Int, reason: String, body: String, extraHeaders: String = ""): Pair<Int, Thread> {
        val server = ServerSocket(0, 1, InetAddress.getByName("127.0.0.1"))
        val port = server.localPort
        val worker = thread(name = "spotik-mock-http") {
            server.use { socket ->
                socket.soTimeout = 5_000
                val client = socket.accept()
                client.use { conn ->
                    val input = BufferedInputStream(conn.getInputStream())
                    val headers = StringBuilder()
                    while (!headers.endsWith("\r\n\r\n")) {
                        val b = input.read()
                        if (b < 0) break
                        headers.append(b.toChar())
                    }
                    val bytes = body.toByteArray(Charsets.UTF_8)
                    val response = buildString {
                        append("HTTP/1.1 $status $reason\r\n")
                        append("Content-Type: application/json; charset=utf-8\r\n")
                        append("Content-Length: ${bytes.size}\r\n")
                        append("Connection: close\r\n")
                        append(extraHeaders)
                        append("\r\n")
                    }
                    conn.getOutputStream().apply {
                        write(response.toByteArray(Charsets.US_ASCII))
                        write(bytes)
                        flush()
                    }
                }
            }
        }
        return port to worker
    }

    private fun errorFromMock(status: Int, reason: String, body: String, extraHeaders: String = ""): SpotikApiException {
        val (port, worker) = serveOnce(status, reason, body, extraHeaders)
        val client = HttpClient(OkHttp)
        try {
            val api = SpotikApi(client, "http://127.0.0.1:$port", { null }, maxAttempts = 1)
            val error = assertFailsWith<SpotikApiException> { runBlocking { api.healthz() } }
            worker.join(5_000)
            return error
        } finally {
            client.close()
        }
    }

    @Test
    fun maps500And413ErrorBodies() {
        val internal = errorFromMock(500, "Internal Server Error", """{"error":{"code":"internal_error","message":"db down"}}""")
        assertEquals(500, internal.status)
        assertEquals("internal_error", internal.code)
        assertTrue("db down" in (internal.message ?: ""))

        val tooLarge = errorFromMock(413, "Payload Too Large", """{"error":{"code":"payload_too_large","message":"body too large"}}""")
        assertEquals(413, tooLarge.status)
        assertEquals("payload_too_large", tooLarge.code)
    }

    @Test
    fun exhausted429CarriesRetryAfterAndNonJsonErrorFallsBackToStatusCode() {
        val limited = errorFromMock(
            429, "Too Many Requests",
            """{"error":{"code":"rate_limited","message":"slow down"}}""",
            extraHeaders = "Retry-After: 7\r\n",
        )
        assertEquals(429, limited.status)
        assertEquals("rate_limited", limited.code)
        assertEquals(7L, limited.retryAfterSeconds)

        val weird = errorFromMock(502, "Bad Gateway", "not json at all")
        assertEquals(502, weird.status)
        assertEquals("http_502", weird.code)
        assertTrue("not json" in (weird.message ?: ""))

        assertEquals(1L, SpotikApi.parseRetryAfter(null))
        assertEquals(1L, SpotikApi.parseRetryAfter("abc"))
        assertEquals(1L, SpotikApi.parseRetryAfter("0"))
        assertEquals(1L, SpotikApi.parseRetryAfter("-3"))
        assertEquals(12L, SpotikApi.parseRetryAfter(" 12 "))
    }
}
