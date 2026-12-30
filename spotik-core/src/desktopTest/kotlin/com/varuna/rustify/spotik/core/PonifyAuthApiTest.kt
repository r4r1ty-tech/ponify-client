package com.varuna.rustify.spotik.core

import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PonifyAuthApiTest {
    @Test
    fun telegramPairApprovePollDevicesAndRevokeMatchServerContract() = runBlocking {
        val secretToken = "tok_super_secret_auth_test_12345"
        val secretPoll = "poll_super_secret_auth_test_67890"
        var pollCount = 0

        MockSpotikServer { req, _ ->
            when {
                req.method == "POST" && req.path == "/v1/auth/telegram/start" -> {
                    assertTrue("dev_linux" in req.bodyText)
                    assertNull(req.headers["authorization"])
                    MockResponse(
                        200,
                        """{"challenge_id":"chl_tg1","poll_token":"$secretPoll","bot_username":"ponify_bot","deep_link":"https://t.me/ponify_bot?start=login_chl_tg1","expires_at":"2026-12-30T23:00:00.000Z"}""",
                    )
                }
                req.method == "POST" && req.path == "/v1/auth/pair/start" -> {
                    assertTrue("dev_phone" in req.bodyText)
                    MockResponse(
                        200,
                        """{"challenge_id":"chl_pair1","poll_token":"$secretPoll","pair_code":"ABCD2345","qr_uri":"ponify://pair?c=chl_pair1&code=ABCD2345","expires_at":"2026-12-30T23:00:00.000Z"}""",
                    )
                }
                req.method == "POST" && req.path == "/v1/auth/pair/approve" -> {
                    assertEquals("Bearer $secretToken", req.headers["authorization"])
                    assertTrue("ABCD2345" in req.bodyText)
                    MockResponse(200, """{"status":"approved","challenge_id":"chl_pair1"}""")
                }
                req.method == "POST" && req.path == "/v1/auth/poll" -> {
                    pollCount += 1
                    if (pollCount == 1) {
                        MockResponse(200, """{"status":"pending","expires_at":"2026-12-30T23:00:00.000Z"}""")
                    } else {
                        MockResponse(
                            200,
                            """{"status":"approved","device_token":"$secretToken","device_id":"dev_phone","user_id":"usr_1"}""",
                        )
                    }
                }
                req.method == "GET" && req.path == "/v1/auth/devices" -> {
                    assertEquals("Bearer $secretToken", req.headers["authorization"])
                    MockResponse(
                        200,
                        """{"devices":[{"device_id":"dev_phone","device_name":"Pixel","platform":"android","created_by":"pair","created_at":"2026-12-30T20:00:00.000Z","last_seen_at":"2026-12-30T21:00:00.000Z","revoked":false,"current":true}]}""",
                    )
                }
                req.method == "POST" && req.path == "/v1/auth/devices/dev_old%201/revoke" -> {
                    assertEquals("Bearer $secretToken", req.headers["authorization"])
                    MockResponse(200, """{"status":"revoked","device_id":"dev_old 1"}""")
                }
                else -> MockResponse(404, """{"error":{"code":"not_found","message":"unexpected ${req.path}"}}""")
            }
        }.use { server ->
            HttpClient(OkHttp).use { client ->
                val api = PonifyAuthApi(
                    client = client,
                    baseUrl = server.url,
                    tokenProvider = { secretToken },
                    allowInsecureHttp = true,
                )

                val tg = api.startTelegramAuth("dev_linux", "Fedora Laptop", "linux")
                assertEquals("chl_tg1", tg.challengeId)
                assertEquals("ponify_bot", tg.botUsername)
                assertTrue(tg.deepLink.contains("login_chl_tg1"))

                val pair = api.startPairAuth("dev_phone", "Pixel 9", "android")
                assertEquals("chl_pair1", pair.challengeId)
                assertEquals("ABCD2345", pair.pairCode)
                assertTrue(pair.qrUri.startsWith("ponify://pair"))

                val approved = api.approvePairAuth(pair.challengeId, pair.pairCode)
                assertEquals("approved", approved.status)
                assertEquals("chl_pair1", approved.challengeId)

                val pending = api.pollAuth(pair.challengeId, pair.pollToken)
                assertEquals("pending", pending.status)
                assertNull(pending.deviceToken)

                val done = api.pollAuth(pair.challengeId, pair.pollToken)
                assertEquals("approved", done.status)
                assertEquals(secretToken, done.deviceToken)
                assertEquals("dev_phone", done.deviceId)
                assertEquals("usr_1", done.userId)

                val devices = api.listDevices()
                assertEquals(1, devices.size)
                assertEquals("dev_phone", devices[0].deviceId)
                assertTrue(devices[0].current)
                assertFalse(devices[0].revoked)

                val revoked = api.revokeDevice("dev_old 1")
                assertEquals("revoked", revoked.status)
                assertEquals("dev_old 1", revoked.deviceId)
            }
        }
    }

    @Test
    fun authApiMapsErrorsAndRedactsTokens() = runBlocking {
        val secretToken = "tok_must_not_leak_in_error_999"
        MockSpotikServer { _, _ ->
            MockResponse(403, """{"error":{"code":"invalid_pair_code","message":"bad code with $secretToken"}}""")
        }.use { server ->
            HttpClient(OkHttp).use { client ->
                val api = PonifyAuthApi(client, server.url, allowInsecureHttp = true)
                val err = assertFailsWith<SpotikApiException> {
                    api.approvePairAuth("chl_1", "BADCODE", token = secretToken)
                }
                assertEquals(403, err.status)
                assertEquals("invalid_pair_code", err.code)
                assertFalse(secretToken in err.message.orEmpty(), "token leaked in exception message")
            }
        }
    }

    @Test
    fun authApiRejectsMissingTokenOnAuthenticatedCalls() = runBlocking {
        HttpClient(OkHttp).use { client ->
            val api = PonifyAuthApi(client, "http://127.0.0.1:9999", allowInsecureHttp = true)
            val err = assertFailsWith<SpotikApiException> {
                api.listDevices()
            }
            assertEquals(401, err.status)
            assertEquals("unauthorized", err.code)
        }
    }
}
