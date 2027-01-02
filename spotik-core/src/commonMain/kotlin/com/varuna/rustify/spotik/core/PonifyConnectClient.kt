package com.varuna.rustify.spotik.core

import io.ktor.client.HttpClient
import io.ktor.client.plugins.HttpTimeoutCapability
import io.ktor.client.plugins.HttpTimeoutConfig
import io.ktor.client.plugins.timeout
import io.ktor.client.request.delete
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.prepareGet
import io.ktor.client.request.put
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsChannel
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.contentType
import io.ktor.utils.io.readLine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.buffer
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.isActive
import kotlinx.serialization.json.JsonElement
import kotlin.random.Random

/**
 * Ponify Connect client for SSE event streaming and REST endpoints matching server 0.4.0
 * (`server/internal/api/connect.go` and `server/internal/connect/hub.go`).
 *
 * Tokens are only sent in the `Authorization` header, registered with [SpotikLog], and redacted
 * before appearing in any error message or [ConnectEvent.Disconnected.reason].
 */
class PonifyConnectClient(
    private val client: HttpClient,
    private val allowInsecureHttp: Boolean = false,
    private val baseBackoffMs: Long = 500L,
    private val maxBackoffMs: Long = 30_000L,
    private val sleep: suspend (Long) -> Unit = { delay(it) },
    private val jitter: () -> Long = { Random.nextLong(0L, 250L) },
) {
    /**
     * Subscribes to `GET /v1/connect/stream` (Server-Sent Events) with keep-alive handling and
     * exponential backoff reconnect. Stops on `401`/`403` or coroutine cancellation.
     */
    fun streamEvents(serverUrl: String, token: String): Flow<ConnectEvent> = channelFlow {
        val root = normalizeRoot(serverUrl)
        SpotikLog.registerSecret(token)
        var attempt = 0
        while (currentCoroutineContext().isActive) {
            var stop = false
            var receivedAny = false
            try {
                client.prepareGet("$root/v1/connect/stream") {
                    header(HttpHeaders.Authorization, "Bearer $token")
                    header(HttpHeaders.Accept, "text/event-stream")
                    header(HttpHeaders.CacheControl, "no-cache")
                    timeout {
                        requestTimeoutMillis = HttpTimeoutConfig.INFINITE_TIMEOUT_MS
                        socketTimeoutMillis = HttpTimeoutConfig.INFINITE_TIMEOUT_MS
                    }
                    // Also set capability directly in case HttpTimeout plugin is not installed on caller's client.
                    setCapability(
                        HttpTimeoutCapability,
                        HttpTimeoutConfig(
                            requestTimeoutMillis = HttpTimeoutConfig.INFINITE_TIMEOUT_MS,
                            socketTimeoutMillis = HttpTimeoutConfig.INFINITE_TIMEOUT_MS,
                        ),
                    )
                }.execute { response ->
                    val status = response.status.value
                    if (status == 401 || status == 403) {
                        send(ConnectEvent.Disconnected(reason = "unauthorized ($status)", retryInMs = null))
                        stop = true
                        return@execute
                    }
                    if (status !in 200..299) {
                        val wait = nextBackoffMs(++attempt)
                        send(ConnectEvent.Disconnected(reason = "http_$status", retryInMs = wait))
                        sleep(wait)
                        return@execute
                    }
                    attempt = 0
                    val channel = response.bodyAsChannel()
                    var currentEvent: String? = null
                    val dataLines = ArrayList<String>()

                    suspend fun dispatchFrame() {
                        if (dataLines.isEmpty() && currentEvent == null) return
                        val rawData = dataLines.joinToString("\n")
                        val evName = currentEvent
                        currentEvent = null
                        dataLines.clear()
                        val parsed = parseSseEvent(evName, rawData)
                        if (parsed != null) {
                            receivedAny = true
                            send(parsed)
                        }
                    }

                    while (!channel.isClosedForRead && currentCoroutineContext().isActive) {
                        val line = channel.readLine() ?: break
                        when {
                            line.isEmpty() -> dispatchFrame()
                            line.startsWith(":") -> {
                                // SSE comment / keep-alive ping (`: ping`).
                            }
                            line.startsWith("event:") -> {
                                currentEvent = line.removePrefix("event:").trim()
                            }
                            line.startsWith("data:") -> {
                                dataLines += line.removePrefix("data:").removePrefix(" ")
                            }
                        }
                    }
                    dispatchFrame()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val safeReason = SpotikLog.redact(e.message ?: e::class.simpleName ?: "stream_error")
                val wait = nextBackoffMs(++attempt)
                send(ConnectEvent.Disconnected(reason = safeReason, retryInMs = wait))
                sleep(wait)
                continue
            }
            if (stop || !currentCoroutineContext().isActive) break
            val wait = nextBackoffMs(if (receivedAny) 1 else ++attempt)
            send(ConnectEvent.Disconnected(reason = "eof", retryInMs = wait))
            sleep(wait)
        }
    }.buffer(Channel.RENDEZVOUS)

    /** `GET /v1/connect/devices` */
    suspend fun fetchDevices(serverUrl: String, token: String): List<ConnectDevice> {
        val root = normalizeRoot(serverUrl)
        val response = execute(token) {
            client.get("$root/v1/connect/devices") {
                header(HttpHeaders.Authorization, "Bearer $token")
            }
        }
        return SpotikJson.decodeFromString(ConnectDevicesResponse.serializer(), response.bodyAsText()).devices
    }

    /** `POST /v1/connect/state` (strict server schema: no `device_id` field). */
    suspend fun pushState(
        serverUrl: String,
        token: String,
        state: ConnectPlaybackState,
    ): ConnectCommandResult {
        val root = normalizeRoot(serverUrl)
        val payload = SpotikJson.encodeToString(ConnectPlaybackState.serializer(), state)
        val response = execute(token) {
            client.post("$root/v1/connect/state") {
                header(HttpHeaders.Authorization, "Bearer $token")
                contentType(ContentType.Application.Json)
                setBody(payload)
            }
        }
        return parseCommandResult(response)
    }

    /** `POST /v1/connect/command` (`{"target_device_id", "type", "payload"?}`). */
    suspend fun sendCommand(
        serverUrl: String,
        token: String,
        targetDeviceId: String,
        type: String,
        payload: JsonElement? = null,
    ): ConnectCommandResult {
        val root = normalizeRoot(serverUrl)
        val body = SpotikJson.encodeToString(
            ConnectCommandRequest.serializer(),
            ConnectCommandRequest(targetDeviceId = targetDeviceId, type = type, payload = payload),
        )
        val response = execute(token) {
            client.post("$root/v1/connect/command") {
                header(HttpHeaders.Authorization, "Bearer $token")
                contentType(ContentType.Application.Json)
                setBody(body)
            }
        }
        return parseCommandResult(response)
    }

    /** `POST /v1/connect/transfer` */
    suspend fun transferPlayback(
        serverUrl: String,
        token: String,
        request: ConnectTransferRequest,
    ): ConnectCommandResult {
        val root = normalizeRoot(serverUrl)
        val payload = SpotikJson.encodeToString(ConnectTransferRequest.serializer(), request)
        val response = execute(token) {
            client.post("$root/v1/connect/transfer") {
                header(HttpHeaders.Authorization, "Bearer $token")
                contentType(ContentType.Application.Json)
                setBody(payload)
            }
        }
        return parseCommandResult(response)
    }

    /** `POST /v1/connect/event` with `type = "track_missing"`. */
    suspend fun reportTrackMissing(
        serverUrl: String,
        token: String,
        trackId: String,
        title: String? = null,
        skippedToTrackId: String? = null,
        payload: JsonElement? = null,
    ): ConnectCommandResult {
        val root = normalizeRoot(serverUrl)
        val body = SpotikJson.encodeToString(
            ConnectClientEventRequest.serializer(),
            ConnectClientEventRequest(
                type = "track_missing",
                trackId = trackId,
                title = title,
                skippedToTrackId = skippedToTrackId,
                payload = payload,
            ),
        )
        val response = execute(token) {
            client.post("$root/v1/connect/event") {
                header(HttpHeaders.Authorization, "Bearer $token")
                contentType(ContentType.Application.Json)
                setBody(body)
            }
        }
        return parseCommandResult(response)
    }

    /** `GET /v1/connect/pending` (authenticated device inferred from Bearer token). */
    suspend fun fetchPendingCommands(
        serverUrl: String,
        token: String,
    ): List<ConnectCommand> {
        val root = normalizeRoot(serverUrl)
        val response = execute(token) {
            client.get("$root/v1/connect/pending") {
                header(HttpHeaders.Authorization, "Bearer $token")
            }
        }
        return SpotikJson.decodeFromString(ConnectPendingCommandsResponse.serializer(), response.bodyAsText()).commands
    }

    /** `PUT /v1/connect/push` with strict body `{"endpoint": "..."}`. */
    suspend fun registerPushEndpoint(
        serverUrl: String,
        token: String,
        endpoint: String,
    ): ConnectCommandResult {
        val root = normalizeRoot(serverUrl)
        val body = SpotikJson.encodeToString(
            ConnectPushEndpointRequest.serializer(),
            ConnectPushEndpointRequest(endpoint = endpoint),
        )
        val response = execute(token) {
            client.put("$root/v1/connect/push") {
                header(HttpHeaders.Authorization, "Bearer $token")
                contentType(ContentType.Application.Json)
                setBody(body)
            }
        }
        return parseCommandResult(response)
    }

    /** `DELETE /v1/connect/push` (no request body). */
    suspend fun unregisterPushEndpoint(
        serverUrl: String,
        token: String,
    ): ConnectCommandResult {
        val root = normalizeRoot(serverUrl)
        val response = execute(token) {
            client.delete("$root/v1/connect/push") {
                header(HttpHeaders.Authorization, "Bearer $token")
            }
        }
        return parseCommandResult(response)
    }

    /** `POST /v1/connect/offline` (explicit goodbye before closing stream / exiting). */
    suspend fun goOffline(
        baseUrl: String,
        token: String,
    ): Result<Unit> = try {
        val root = normalizeRoot(baseUrl)
        execute(token) {
            client.post("$root/v1/connect/offline") {
                header(HttpHeaders.Authorization, "Bearer $token")
            }
        }
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    private fun normalizeRoot(serverUrl: String): String {
        val root = serverUrl.trimEnd('/')
        SpotikApi.validateBaseUrl(root, allowInsecureHttp)
        return root
    }

    private fun nextBackoffMs(attempt: Int): Long {
        val shift = (attempt - 1).coerceIn(0, 10)
        val raw = (baseBackoffMs * (1L shl shift)).coerceAtMost(maxBackoffMs)
        return (raw + jitter()).coerceAtMost(maxBackoffMs + 250L)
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

    private suspend fun parseCommandResult(response: HttpResponse): ConnectCommandResult {
        val body = response.bodyAsText().trim()
        if (body.isEmpty()) return ConnectCommandResult(status = "ok")
        return runCatching {
            SpotikJson.decodeFromString(ConnectCommandResult.serializer(), body)
        }.getOrElse {
            ConnectCommandResult(status = "ok")
        }
    }

    internal companion object {
        fun parseSseEvent(eventType: String?, rawData: String): ConnectEvent? {
            val data = rawData.trim()
            val normalizedType = eventType?.trim()?.lowercase().orEmpty()
            if (normalizedType == "ping" || normalizedType == "keepalive") return null
            if (data.isEmpty()) return null
            return runCatching {
                when (normalizedType) {
                    "devices_updated" -> {
                        val env = SpotikJson.decodeFromString(ConnectDevicesResponse.serializer(), data)
                        ConnectEvent.DevicesUpdated(
                            devices = env.devices,
                            activeDeviceId = env.activeDeviceId,
                            activeEpoch = env.activeEpoch,
                            serverTimeMs = env.serverTimeMs,
                            reason = env.reason,
                        )
                    }
                    "state_updated" -> {
                        val env = SpotikJson.decodeFromString(ConnectStateUpdatedEnvelope.serializer(), data)
                        ConnectEvent.StateUpdated(
                            deviceId = env.deviceId,
                            isActive = env.isActive,
                            state = env.state,
                            activeDeviceId = env.activeDeviceId,
                            activeEpoch = env.activeEpoch,
                            serverTimeMs = env.serverTimeMs,
                            reason = env.reason,
                        )
                    }
                    "command" -> {
                        ConnectEvent.CommandReceived(
                            SpotikJson.decodeFromString(ConnectCommand.serializer(), data),
                        )
                    }
                    "transfer" -> {
                        ConnectEvent.TransferReceived(
                            SpotikJson.decodeFromString(ConnectTransferEvent.serializer(), data),
                        )
                    }
                    "track_missing" -> {
                        val payload = SpotikJson.decodeFromString(ConnectTrackMissingEventWire.serializer(), data)
                        ConnectEvent.TrackMissing(
                            fromDeviceId = payload.fromDeviceId,
                            trackId = payload.trackId,
                            title = payload.title,
                            skippedToTrackId = payload.skippedToTrackId,
                            ts = payload.ts,
                            payload = payload.payload,
                        )
                    }
                    else -> null
                }
            }.getOrNull()
        }
    }
}
