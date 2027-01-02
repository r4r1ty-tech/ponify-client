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
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive

/**
 * Optional extension interface implemented by persistent [SpotikStore] implementations
 * that support marking permanently rejected listening events (`synced = -1`).
 */
interface ListeningEventRejectStore {
    fun markListeningEventsRejected(eventIds: List<String>)
}

/** Extended response payload of `POST /v1/stats/events` including partial-reject fields. */
data class StatsEventsBatchResult(
    val accepted: Int = 0,
    val duplicates: Int = 0,
    val rejected: Int = 0,
    val rejectedEventIds: List<String> = emptyList(),
)

/** Outcome of `POST /v1/stats/events` distinguishing 2xx partial-accept from 400 batch rejection. */
sealed class StatsBatchPostResult {
    data class Ok(val response: StatsEventsBatchResult) : StatsBatchPostResult()
    data class BadRequest(
        val error: SpotikApiException,
        val rejectedEventIds: List<String> = emptyList(),
    ) : StatsBatchPostResult()
}

/**
 * Ktor client for Ponify Listening Stats endpoints matching server 0.4.0+ (`server/internal/api/stats.go`).
 */
class ListeningStatsApi(
    private val client: HttpClient,
    private val allowInsecureHttp: Boolean = false,
) {
    /**
     * `POST /v1/stats/events` (sends sanitized strict wire DTO without `synced`).
     * Parses both partial-accept `200 OK` responses and `400 Bad Request` `rejected_event_ids`.
     */
    suspend fun postEventsDetailed(
        serverUrl: String,
        token: String,
        events: List<ListeningEvent>,
    ): StatsBatchPostResult {
        val root = normalizeRoot(serverUrl)
        val wireEvents = events.map { ListeningStatsTracker.sanitizeEvent(it).toWire() }
        val payload = SpotikJson.encodeToString(
            StatsEventsBatchRequest.serializer(),
            StatsEventsBatchRequest(wireEvents),
        )
        SpotikLog.registerSecret(token)
        val response = try {
            client.post("$root/v1/stats/events") {
                header(HttpHeaders.Authorization, "Bearer $token")
                contentType(ContentType.Application.Json)
                setBody(payload)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: SpotikApiException) {
            throw e
        } catch (e: Exception) {
            throw SpotikApiException(0, "network", SpotikLog.redact(e.message ?: "network error"))
        }
        val status = response.status.value
        val body = response.bodyAsText().trim()
        if (status in 200..299) {
            return StatsBatchPostResult.Ok(parseBatchOkResponse(body, defaultAccepted = events.size))
        }
        val detail = runCatching {
            SpotikJson.decodeFromString(ApiErrorBody.serializer(), body).error
        }.getOrNull()
        val apiException = SpotikApiException(
            status = status,
            code = detail?.code ?: "http_$status",
            message = SpotikLog.redact(detail?.message ?: body.take(500)),
            retryAfterSeconds = if (status == 429) {
                SpotikApi.parseRetryAfter(response.headers[HttpHeaders.RetryAfter])
            } else {
                null
            },
        )
        if (status == 400) {
            return StatsBatchPostResult.BadRequest(
                error = apiException,
                rejectedEventIds = parseRejectedEventIds(body),
            )
        }
        throw apiException
    }

    /** `POST /v1/stats/events` (legacy API keeping `StatsEventsBatchResponse` return type). */
    suspend fun postEvents(
        serverUrl: String,
        token: String,
        events: List<ListeningEvent>,
    ): StatsEventsBatchResponse {
        return when (val outcome = postEventsDetailed(serverUrl, token, events)) {
            is StatsBatchPostResult.Ok -> StatsEventsBatchResponse(
                accepted = outcome.response.accepted,
                duplicates = outcome.response.duplicates,
            )
            is StatsBatchPostResult.BadRequest -> throw outcome.error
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

    companion object {
        internal fun parseBatchOkResponse(body: String, defaultAccepted: Int): StatsEventsBatchResult {
            if (body.isEmpty()) return StatsEventsBatchResult(accepted = defaultAccepted)
            return runCatching {
                val obj = SpotikJson.parseToJsonElement(body) as? JsonObject
                    ?: return@runCatching StatsEventsBatchResult(accepted = defaultAccepted)
                val accepted = obj["accepted"]?.jsonPrimitive?.intOrNull ?: 0
                val duplicates = obj["duplicates"]?.jsonPrimitive?.intOrNull ?: 0
                val rejectedIds = extractRejectedIds(obj)
                val rejected = obj["rejected"]?.jsonPrimitive?.intOrNull ?: rejectedIds.size
                StatsEventsBatchResult(
                    accepted = accepted,
                    duplicates = duplicates,
                    rejected = rejected,
                    rejectedEventIds = rejectedIds,
                )
            }.getOrElse {
                StatsEventsBatchResult(accepted = defaultAccepted)
            }
        }

        internal fun parseRejectedEventIds(body: String): List<String> {
            if (body.isEmpty()) return emptyList()
            return runCatching {
                val obj = SpotikJson.parseToJsonElement(body) as? JsonObject ?: return@runCatching emptyList()
                val direct = extractRejectedIds(obj)
                if (direct.isNotEmpty()) return@runCatching direct
                val nested = obj["error"] as? JsonObject ?: return@runCatching emptyList()
                extractRejectedIds(nested)
            }.getOrDefault(emptyList())
        }

        private fun extractRejectedIds(obj: JsonObject): List<String> {
            val arr = obj["rejected_event_ids"] as? JsonArray ?: return emptyList()
            return arr.mapNotNull { el ->
                runCatching { el.jsonPrimitive.content }.getOrNull()?.trim()?.takeIf { it.isNotEmpty() }
            }.distinct()
        }
    }
}
