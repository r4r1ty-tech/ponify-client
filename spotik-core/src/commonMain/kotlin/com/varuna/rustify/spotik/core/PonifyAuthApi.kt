package com.varuna.rustify.spotik.core

import io.ktor.client.HttpClient
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.contentType
import io.ktor.http.encodeURLPathPart
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class AuthStartRequest(
    @SerialName("device_id") val deviceId: String = "",
    @SerialName("device_name") val deviceName: String = "",
    val platform: String = "",
)

@Serializable
data class TelegramAuthStartResponse(
    @SerialName("challenge_id") val challengeId: String,
    @SerialName("poll_token") val pollToken: String,
    @SerialName("bot_username") val botUsername: String,
    @SerialName("deep_link") val deepLink: String,
    @SerialName("expires_at") val expiresAt: String,
)

@Serializable
data class PairAuthStartResponse(
    @SerialName("challenge_id") val challengeId: String,
    @SerialName("poll_token") val pollToken: String,
    @SerialName("pair_code") val pairCode: String,
    @SerialName("qr_uri") val qrUri: String,
    @SerialName("expires_at") val expiresAt: String,
)

@Serializable
data class PairApproveRequest(
    @SerialName("challenge_id") val challengeId: String,
    @SerialName("pair_code") val pairCode: String,
)

@Serializable
data class PairApproveResponse(
    val status: String,
    @SerialName("challenge_id") val challengeId: String,
)

@Serializable
data class AuthPollRequest(
    @SerialName("challenge_id") val challengeId: String,
    @SerialName("poll_token") val pollToken: String,
)

@Serializable
data class AuthPollResponse(
    val status: String,
    @SerialName("device_token") val deviceToken: String? = null,
    @SerialName("device_id") val deviceId: String? = null,
    @SerialName("user_id") val userId: String? = null,
    @SerialName("expires_at") val expiresAt: String? = null,
)

@Serializable
data class AuthDeviceView(
    @SerialName("device_id") val deviceId: String,
    @SerialName("device_name") val deviceName: String,
    val platform: String,
    @SerialName("created_by") val createdBy: String,
    @SerialName("created_at") val createdAt: String,
    @SerialName("last_seen_at") val lastSeenAt: String? = null,
    val revoked: Boolean = false,
    val current: Boolean = false,
)

@Serializable
data class AuthDevicesResponse(
    val devices: List<AuthDeviceView> = emptyList(),
)

@Serializable
data class RevokeDeviceResponse(
    val status: String,
    @SerialName("device_id") val deviceId: String,
)

@Serializable
data class AuthMeResponse(
    @SerialName("user_id") val userId: String = "",
    @SerialName("display_name") val displayName: String = "",
    val role: String = "",
    @SerialName("telegram_username") val telegramUsername: String? = null,
    @SerialName("device_id") val deviceId: String = "",
    @SerialName("device_name") val deviceName: String = "",
    val platform: String = "",
)

/**
 * Ktor client for `/v1/auth/...` endpoints (`server/internal/api/auth.go`).
 *
 * Tokens and poll tokens are never logged; all errors map to [SpotikApiException].
 */
class PonifyAuthApi(
    private val client: HttpClient,
    baseUrl: String,
    private val tokenProvider: () -> String? = { null },
    private val allowInsecureHttp: Boolean = false,
) {
    val root: String = baseUrl.trimEnd('/')

    init {
        SpotikApi.validateBaseUrl(root, allowInsecureHttp)
    }

    /** `POST /v1/auth/telegram/start` */
    suspend fun startTelegramAuth(
        deviceId: String = "",
        deviceName: String = "",
        platform: String = "",
    ): TelegramAuthStartResponse = parse(execute {
        val body = SpotikJson.encodeToString(
            AuthStartRequest.serializer(),
            AuthStartRequest(deviceId = deviceId, deviceName = deviceName, platform = platform),
        )
        client.post("$root/v1/auth/telegram/start") {
            contentType(ContentType.Application.Json)
            setBody(body)
        }
    })

    /** `POST /v1/auth/pair/start` */
    suspend fun startPairAuth(
        deviceId: String = "",
        deviceName: String = "",
        platform: String = "",
    ): PairAuthStartResponse = parse(execute {
        val body = SpotikJson.encodeToString(
            AuthStartRequest.serializer(),
            AuthStartRequest(deviceId = deviceId, deviceName = deviceName, platform = platform),
        )
        client.post("$root/v1/auth/pair/start") {
            contentType(ContentType.Application.Json)
            setBody(body)
        }
    })

    /** `POST /v1/auth/pair/approve` (requires Bearer token). */
    suspend fun approvePairAuth(
        challengeId: String,
        pairCode: String,
        token: String? = null,
    ): PairApproveResponse = parse(execute {
        val body = SpotikJson.encodeToString(
            PairApproveRequest.serializer(),
            PairApproveRequest(challengeId = challengeId, pairCode = pairCode),
        )
        client.post("$root/v1/auth/pair/approve") {
            authenticated(token)
            contentType(ContentType.Application.Json)
            setBody(body)
        }
    })

    /** `POST /v1/auth/poll` */
    suspend fun pollAuth(
        challengeId: String,
        pollToken: String,
    ): AuthPollResponse {
        SpotikLog.registerSecret(pollToken)
        val resp: AuthPollResponse = parse(execute {
            val body = SpotikJson.encodeToString(
                AuthPollRequest.serializer(),
                AuthPollRequest(challengeId = challengeId, pollToken = pollToken),
            )
            client.post("$root/v1/auth/poll") {
                contentType(ContentType.Application.Json)
                setBody(body)
            }
        })
        resp.deviceToken?.let { SpotikLog.registerSecret(it) }
        return resp
    }

    /** `GET /v1/auth/devices` (requires Bearer token). */
    suspend fun listDevices(token: String? = null): List<AuthDeviceView> {
        val resp: AuthDevicesResponse = parse(execute {
            client.get("$root/v1/auth/devices") {
                authenticated(token)
            }
        })
        return resp.devices
    }

    /** `POST /v1/auth/devices/{deviceId}/revoke` (requires Bearer token). */
    suspend fun revokeDevice(deviceId: String, token: String? = null): RevokeDeviceResponse =
        parse(execute {
            val encodedId = deviceId.encodeURLPathPart()
            client.post("$root/v1/auth/devices/$encodedId/revoke") {
                authenticated(token)
            }
        })

    /** `GET /v1/auth/me` (requires Bearer token). */
    suspend fun me(token: String? = null): AuthMeResponse =
        parse(execute {
            client.get("$root/v1/auth/me") {
                authenticated(token)
            }
        })

    private fun HttpRequestBuilder.authenticated(explicitToken: String?) {
        val resolved = explicitToken?.takeIf { it.isNotBlank() }
            ?: tokenProvider()?.takeIf { it.isNotBlank() }
            ?: throw SpotikApiException(401, "unauthorized", "token is not configured")
        SpotikLog.registerSecret(resolved)
        header(HttpHeaders.Authorization, "Bearer $resolved")
    }

    private suspend fun execute(send: suspend () -> HttpResponse): HttpResponse {
        val response = try {
            send()
        } catch (e: CancellationException) {
            throw e
        } catch (e: SpotikApiException) {
            throw e
        } catch (e: Exception) {
            val message = SpotikLog.redact(e.message ?: e::class.simpleName ?: "network error")
            throw SpotikApiException(0, "network", "network error: $message")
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

    private suspend inline fun <reified T> parse(response: HttpResponse): T =
        SpotikJson.decodeFromString<T>(response.bodyAsText())
}
