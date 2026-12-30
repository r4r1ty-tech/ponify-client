package com.varuna.rustify.spotik.core

import io.ktor.client.HttpClient
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.Url
import io.ktor.http.contentType
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.builtins.ListSerializer
import kotlin.math.ceil
import kotlin.random.Random

/** Error returned by `ponify-syncd` (or synthesized for transport failures). */
class SpotikApiException(
    val status: Int,
    val code: String?,
    message: String,
    val retryAfterSeconds: Long? = null,
) : Exception(message)

@Serializable
private data class PostOpsRequest(val ops: List<WireOp>)

/**
 * Ktor client for the Ponify v1/v2 HTTP contract (`docs/protocol.md` §6/§10).
 *
 * Tokens are only ever placed in the `Authorization` header; nothing here logs headers or bodies.
 * `429` is checked before `401/403`, `Retry-After` supports both seconds and HTTP-date, `401/403`
 * never retry, `5xx`/network use bounded exponential backoff with jitter, and TLS uses system CAs.
 */
class SpotikApi(
    private val client: HttpClient,
    baseUrl: String,
    private val tokenProvider: () -> String?,
    private val maxAttempts: Int = 4,
    private val onRetry: (attempt: Int, retryAfterSeconds: Long) -> Unit = { _, _ -> },
    private val allowInsecureHttp: Boolean = false,
    private val sleep: suspend (Long) -> Unit = { delay(it) },
    private val jitter: () -> Long = { Random.nextLong(0L, 200L) },
    private val nowMs: () -> Long = ::spotikNowMs,
) {
    val root: String = baseUrl.trimEnd('/')

    init {
        validateBaseUrl(root, allowInsecureHttp)
    }

    /** `GET /healthz`; absence of `protocol` means v1. */
    suspend fun healthz(): HealthResponse = parse(callWithRetry { client.get("$root/healthz") })

    /** `GET /v1/time` for HLC sync. */
    suspend fun time(): TimeResponse = parse(callWithRetry { client.get("$root/v1/time") })

    /** `GET /v1/snapshot?include_deleted=1` — the mandatory first sync. */
    suspend fun snapshot(includeDeleted: Boolean = true): Snapshot {
        val snapshot: Snapshot = parse(callWithRetry {
            client.get("$root/v1/snapshot") {
                authenticated()
                parameter("include_deleted", if (includeDeleted) "1" else "0")
            }
        })
        for (track in snapshot.tracks) {
            if (!SpotikValidation.isValidTrackId(track.id)) {
                throw SpotikApiException(422, "invalid_response", "snapshot contains an invalid track id")
            }
        }
        return snapshot
    }

    /** `POST /v1/ops` — one atomic batch (caller enforces ≤500 ops / ≤1 MiB). */
    suspend fun postOps(ops: List<WireOp>): PostOpsResponse {
        // Size/count limits are enforced by OutboxPusher; direct callers may intentionally probe
        // server-side 413/too_many_ops contract errors (live contract tests).
        val payload = encodePostOpsPayload(ops)
        return parse(callWithRetry {
            client.post("$root/v1/ops") {
                authenticated()
                contentType(ContentType.Application.Json)
                setBody(payload)
            }
        })
    }

    /** `GET /v1/ops?since=<seq>&limit=<n>`. */
    suspend fun ops(since: Long, limit: Int = 500): OpsPage {
        val page: OpsPage = parse(callWithRetry {
            client.get("$root/v1/ops") {
                authenticated()
                parameter("since", since)
                parameter("limit", limit.coerceIn(1, 500))
            }
        })
        for (op in page.ops) {
            if (!SpotikValidation.isValidTrackId(op.trackId) || !SpotikValidation.isValidOpId(op.opId)) {
                throw SpotikApiException(422, "invalid_response", "ops page contains an invalid track/op id")
            }
        }
        return page
    }

    private fun HttpRequestBuilder.authenticated() {
        val token = tokenProvider() ?: throw SpotikApiException(401, "unauthorized", "token is not configured")
        header(HttpHeaders.Authorization, "Bearer $token")
    }

    private suspend fun callWithRetry(send: suspend () -> HttpResponse): HttpResponse {
        var attempt = 0
        while (true) {
            attempt += 1
            val response: HttpResponse
            try {
                response = send()
            } catch (e: CancellationException) {
                throw e
            } catch (e: SpotikApiException) {
                throw e
            } catch (e: Exception) {
                if (attempt >= maxAttempts) {
                    throw SpotikApiException(0, "network", "network error after $attempt attempts: ${e.message}")
                }
                val wait = backoffMs(attempt) + jitter()
                onRetry(attempt, ceil(wait / 1000.0).toLong())
                sleep(wait)
                continue
            }
            val status = response.status.value
            if (status == 429) {
                val body = response.bodyAsText()
                val retryAfter = parseRetryAfter(response.headers[HttpHeaders.RetryAfter], nowMs())
                if (attempt >= maxAttempts) {
                    throw SpotikApiException(429, "rate_limited", "rate limited: ${body.take(500)}", retryAfter)
                }
                onRetry(attempt, retryAfter)
                // Never retry sooner than server asked; additive small jitter avoids a thundering herd.
                sleep(retryAfter * 1000L + 50L + jitter())
                continue
            }
            if (status in 500..599) {
                val text = response.bodyAsText()
                if (attempt >= maxAttempts) {
                    val detail = parseErrorDetail(text)
                    throw SpotikApiException(status, detail?.code ?: fallbackCode(status), detail?.message ?: text.take(500))
                }
                val wait = backoffMs(attempt) + jitter()
                onRetry(attempt, ceil(wait / 1000.0).toLong())
                sleep(wait)
                continue
            }
            if (status !in 200..299) {
                val text = response.bodyAsText()
                val detail = parseErrorDetail(text)
                throw SpotikApiException(status, detail?.code ?: fallbackCode(status), detail?.message ?: text.take(500))
            }
            return response
        }
    }

    private fun parseErrorDetail(text: String): ApiErrorDetail? =
        runCatching { SpotikJson.decodeFromString(ApiErrorBody.serializer(), text).error }.getOrNull()

    private suspend inline fun <reified T> parse(response: HttpResponse): T =
        SpotikJson.decodeFromString<T>(response.bodyAsText())

    private fun backoffMs(attempt: Int): Long {
        val base = 250L
        return (base * (1L shl (attempt - 1).coerceAtMost(5))).coerceAtMost(8_000L)
    }

    companion object {
        const val MAX_BODY_BYTES: Int = 1_048_576
        const val MAX_BATCH_OPS: Int = 500
        const val CONNECT_TIMEOUT_MS: Long = 10_000L
        const val READ_TIMEOUT_MS: Long = 30_000L
        const val WRITE_TIMEOUT_MS: Long = 30_000L

        /** Exact JSON body sent to `POST /v1/ops` (same serialization as [postOps]). */
        fun encodePostOpsPayload(ops: List<WireOp>): String =
            SpotikJson.encodeToString(PostOpsRequest.serializer(), PostOpsRequest(ops))

        fun postOpsPayloadSize(ops: List<WireOp>): Int = encodePostOpsPayload(ops).encodeToByteArray().size

        /**
         * Validate the server URL defensively: only http(s), never userinfo, and plain http only
         * for exact loopback hosts (localhost / 127.0.0.1 / ::1) unless explicitly opted in.
         * Error messages never echo the raw URL (it may contain credentials).
         */
        fun validateBaseUrl(url: String, allowInsecureHttp: Boolean) {
            require(url.isNotBlank()) { "server URL must not be empty" }
            require(url == url.trim()) { "server URL must not contain surrounding whitespace" }
            val schemeEnd = url.indexOf("://")
            require(schemeEnd > 0) { "server URL must be an absolute http(s) URL" }
            val authority = url.substring(schemeEnd + 3).substringBefore('/').substringBefore('?').substringBefore('#')
            require(authority.isNotEmpty()) { "server URL must include a host" }
            // Reject userinfo before parsing too: raw '@' in authority is always rejected.
            require('@' !in authority) { "server URL must not contain userinfo" }
            val parsed = try {
                Url(url)
            } catch (e: Exception) {
                throw IllegalArgumentException("invalid server URL")
            }
            require(parsed.user.isNullOrEmpty() && parsed.password.isNullOrEmpty()) {
                "server URL must not contain userinfo"
            }
            val scheme = parsed.protocol.name.lowercase()
            require(scheme == "https" || scheme == "http") { "server URL must use https (or explicit local http)" }
            val host = parsed.host.lowercase().removeSurrounding("[", "]")
            require(host.isNotEmpty()) { "server URL must include a host" }
            if (scheme == "http") {
                val local = host == "localhost" || host == "127.0.0.1" || host == "::1"
                require(allowInsecureHttp || local) {
                    "plain http is only allowed for localhost/127.0.0.1/::1 without --allow-insecure-http"
                }
            }
        }

        /**
         * Parse `Retry-After`: integer seconds (>=1) or IMF-fixdate HTTP-date. Falls back to 1s.
         */
        fun parseRetryAfter(value: String?, nowMs: Long = spotikNowMs()): Long {
            val v = value?.trim().orEmpty()
            if (v.isEmpty()) return 1L
            v.toLongOrNull()?.let { return it.coerceAtLeast(1L) }
            val dateMs = parseHttpDateMs(v) ?: return 1L
            return maxOf(1L, ceil((dateMs - nowMs) / 1000.0).toLong())
        }

        private fun parseHttpDateMs(value: String): Long? {
            // IMF-fixdate: "Sun, 06 Nov 1994 08:49:37 GMT"
            val m = Regex("""^[A-Za-z]{3}, (\d{2}) ([A-Za-z]{3}) (\d{4}) (\d{2}):(\d{2}):(\d{2}) GMT$""").matchEntire(value)
                ?: return null
            val day = m.groupValues[1].toIntOrNull() ?: return null
            val month = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")
                .indexOfFirst { it == m.groupValues[2] }.let { if (it < 0) return null else it + 1 }
            val year = m.groupValues[3].toIntOrNull() ?: return null
            val hour = m.groupValues[4].toIntOrNull() ?: return null
            val minute = m.groupValues[5].toIntOrNull() ?: return null
            val second = m.groupValues[6].toIntOrNull() ?: return null
            if (day !in 1..31 || hour !in 0..23 || minute !in 0..59 || second !in 0..60) return null
            val y = if (month <= 2) year - 1 else year
            val era = (if (y >= 0) y else y - 399) / 400
            val yoe = y - era * 400
            val mp = month + if (month > 2) -3 else 9
            val doy = (153 * mp + 2) / 5 + day - 1
            val doe = yoe * 365 + yoe / 4 - yoe / 100 + doy
            val days = era * 146_097 + doe - 719_468
            return days * 86_400_000L + hour * 3_600_000L + minute * 60_000L + second * 1_000L
        }

        private fun fallbackCode(status: Int): String = when (status) {
            401 -> "unauthorized"
            403 -> "forbidden"
            404 -> "not_found"
            413 -> "payload_too_large"
            429 -> "rate_limited"
            else -> "http_$status"
        }
    }
}
