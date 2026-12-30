package com.varuna.rustify.spotik.core

import io.ktor.client.HttpClient
import io.ktor.client.request.delete
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.contentType
import kotlinx.coroutines.CancellationException

/**
 * Ktor client for Ponify Listening Stats endpoints matching server 0.4.0 (`server/internal/api/stats.go`).
 */
class ListeningStatsApi(
    private val client: HttpClient,
    private val allowInsecureHttp: Boolean = false,
) {
    /** `POST /v1/stats/events` (sends strict wire DTO without `synced`). */
    suspend fun postEvents(
        serverUrl: String,
        token: String,
        events: List<ListeningEvent>,
    ): StatsEventsBatchResponse {
        val root = normalizeRoot(serverUrl)
        val wireEvents = events.map { it.toWire() }
        val payload = SpotikJson.encodeToString(
            StatsEventsBatchRequest.serializer(),
            StatsEventsBatchRequest(wireEvents),
        )
        val response = execute(token) {
            client.post("$root/v1/stats/events") {
                header(HttpHeaders.Authorization, "Bearer $token")
                contentType(ContentType.Application.Json)
                setBody(payload)
            }
        }
        val body = response.bodyAsText().trim()
        if (body.isEmpty()) return StatsEventsBatchResponse(accepted = events.size)
        return runCatching {
            SpotikJson.decodeFromString(StatsEventsBatchResponse.serializer(), body)
        }.getOrElse {
            StatsEventsBatchResponse(accepted = events.size)
        }
    }

    /** `GET /v1/stats/summary?period=7d|30d|365d|all` */
    suspend fun fetchServerSummary(
        serverUrl: String,
        token: String,
        period: StatsPeriod = StatsPeriod.DAYS_30,
    ): ListeningStatsSummary {
        val root = normalizeRoot(serverUrl)
        val response = execute(token) {
            client.get("$root/v1/stats/summary") {
                header(HttpHeaders.Authorization, "Bearer $token")
                parameter("period", period.key)
            }
        }
        return SpotikJson.decodeFromString(ListeningStatsSummary.serializer(), response.bodyAsText())
    }

    /** `DELETE /v1/stats/events` */
    suspend fun clearServerStats(serverUrl: String, token: String): StatsDeleteResponse {
        val root = normalizeRoot(serverUrl)
        val response = execute(token) {
            client.delete("$root/v1/stats/events") {
                header(HttpHeaders.Authorization, "Bearer $token")
            }
        }
        val body = response.bodyAsText().trim()
        if (body.isEmpty()) return StatsDeleteResponse()
        return runCatching {
            SpotikJson.decodeFromString(StatsDeleteResponse.serializer(), body)
        }.getOrElse {
            StatsDeleteResponse()
        }
    }

    private fun normalizeRoot(serverUrl: String): String {
        val root = serverUrl.trimEnd('/')
        SpotikApi.validateBaseUrl(root, allowInsecureHttp)
        return root
    }

    private suspend fun execute(token: String, send: suspend () -> HttpResponse): HttpResponse {
        SpotikLog.registerSecret(token)
        val response = try {
            send()
        } catch (e: CancellationException) {
            throw e
        } catch (e: SpotikApiException) {
            throw e
        } catch (e: Exception) {
            throw SpotikApiException(0, "network", SpotikLog.redact(e.message ?: "network error"))
        }
        val status = response.status.value
        if (status !in 200..299) {
            val text = response.bodyAsText()
            val detail = runCatching {
                SpotikJson.decodeFromString(ApiErrorBody.serializer(), text).error
            }.getOrNull()
            throw SpotikApiException(
                status = status,
                code = detail?.code ?: "http_$status",
                message = SpotikLog.redact(detail?.message ?: text.take(500)),
                retryAfterSeconds = if (status == 429) {
                    SpotikApi.parseRetryAfter(response.headers[HttpHeaders.RetryAfter])
                } else {
                    null
                },
            )
        }
        return response
    }
}
