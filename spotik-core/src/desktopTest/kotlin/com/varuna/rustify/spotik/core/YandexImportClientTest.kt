package com.varuna.rustify.spotik.core

import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import kotlinx.coroutines.runBlocking
import java.net.URLDecoder
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class YandexImportClientTest {

    @Test
    fun extractTokenHandlesRedirectUrlsPlainTokensAndInvalidInputs() {
        val sample = "y0_AgAAAAExampleToken123456_xyz-9"
        assertEquals(
            sample,
            extractYandexOAuthToken("https://music.yandex.ru/#access_token=$sample&token_type=bearer&expires_in=31536000"),
        )
        assertEquals(sample, extractYandexOAuthToken("  $sample\n"))
        assertEquals(sample, extractYandexOAuthToken(sample))
        assertEquals(sample, extractYandexOAuthToken("#access_token=$sample&token_type=bearer"))

        assertNull(extractYandexOAuthToken(""))
        assertNull(extractYandexOAuthToken("   "))
        assertNull(extractYandexOAuthToken("y0_bad token"))
        assertNull(extractYandexOAuthToken("y0_bad\ntoken"))
        assertNull(extractYandexOAuthToken("https://music.yandex.ru/"))
        assertNull(extractYandexOAuthToken("https://music.yandex.ru/#error=access_denied"))
        assertNull(extractYandexOAuthToken("https://evil.example/#access_token=$sample"))
        assertNull(extractYandexOAuthToken("https://music.yandex.ru@evil.example/#access_token=$sample"))
        assertNull(extractYandexOAuthToken("http://music.yandex.ru/#access_token=$sample"))
        assertNull(extractYandexOAuthToken("not_a_token"))
    }

    @Test
    fun fetchAccountAndPlaylistsParsesHeadersLikesAndCoverNormalization() = runBlocking {
        val token = "y0_secret_account_token_12345"
        MockSpotikServer { req, _ ->
            assertEquals("OAuth $token", req.headers["authorization"])
            assertEquals(YandexImportClient.YANDEX_CLIENT_VALUE, req.headers["x-yandex-music-client"])
            assertEquals("ru", req.headers["accept-language"])
            assertEquals("application/json", req.headers["accept"])

            when (req.path) {
                "/account/status" -> MockResponse(
                    200,
                    """{"result":{"account":{"uid":12345678,"displayName":"Алиса","login":"alice"}}}""",
                )
                "/users/12345678/likes/tracks" -> MockResponse(
                    200,
                    """{"result":{"library":{"tracks":[{"id":"1","albumId":"10"},{"id":"2","albumId":"20"}]}}}""",
                )
                "/users/12345678/playlists/list" -> MockResponse(
                    200,
                    """{"result":[
                        {"kind":1001,"title":"Публичный микс","trackCount":15,"visibility":"public","cover":{"uri":"avatars.yandex.net/get-music-content/1/a/%%"}},
                        {"kind":1002,"title":"Личный","trackCount":3,"visibility":"private","cover":{"itemsUri":["https://avatars.yandex.net/get-music-content/2/b/%%"]}}
                    ]}""",
                )
                else -> MockResponse(404, """{"error":"unexpected ${req.path}"}""")
            }
        }.use { server ->
            HttpClient(OkHttp).use { http ->
                val client = YandexImportClient(apiBaseUrl = server.url)
                assertEquals(ExternalMusicService.YANDEX, client.service)
                val (account, playlists) = client.fetchAccountAndPlaylists(
                    http,
                    ExternalAuthCredential.YandexOAuth(token),
                )
                assertEquals("12345678", account.userId)
                assertEquals("Алиса", account.displayName)
                assertEquals(ExternalMusicService.YANDEX, account.service)

                assertEquals(3, playlists.size)
                val likes = playlists[0]
                assertEquals("yandex:likes:12345678", likes.id)
                assertEquals("Мне нравится", likes.name)
                assertEquals(2, likes.trackCount)
                assertTrue(likes.isLiked)
                assertTrue(likes.isPrivate)

                val p1 = playlists[1]
                assertEquals("12345678:1001", p1.id)
                assertEquals("Публичный микс", p1.name)
                assertEquals(15, p1.trackCount)
                assertFalse(p1.isPrivate)
                assertEquals("https://avatars.yandex.net/get-music-content/1/a/400x400", p1.coverUrl)

                val p2 = playlists[2]
                assertEquals("12345678:1002", p2.id)
                assertTrue(p2.isPrivate)
                assertEquals("https://avatars.yandex.net/get-music-content/2/b/400x400", p2.coverUrl)
            }
        }
    }

    @Test
    fun fetchLikedTracksChunksRequestsInBatchesOf250() = runBlocking {
        val token = "y0_secret_likes_token_12345"
        val totalTracks = 260
        val likesJson = (1..totalTracks).joinToString(",") { i ->
            if (i % 2 == 0) """{"id":"$i","albumId":"${i * 10}"}""" else """{"id":"$i"}"""
        }
        val chunkSizes = ArrayList<Int>()

        MockSpotikServer { req, _ ->
            assertEquals("OAuth $token", req.headers["authorization"])
            assertEquals(YandexImportClient.YANDEX_CLIENT_VALUE, req.headers["x-yandex-music-client"])
            when {
                req.method == "GET" && req.path == "/users/42/likes/tracks" ->
                    MockResponse(200, """{"result":{"library":{"tracks":[$likesJson]}}}""")
                req.method == "POST" && req.path == "/tracks" -> {
                    assertTrue(
                        req.headers["content-type"]?.startsWith("application/x-www-form-urlencoded") == true,
                    )
                    val params = req.bodyText.split('&').associate { part ->
                        URLDecoder.decode(part.substringBefore('='), "UTF-8") to
                            URLDecoder.decode(part.substringAfter('='), "UTF-8")
                    }
                    assertEquals("false", params["with-positions"])
                    val ids = params["track-ids"].orEmpty().split(',').filter { it.isNotEmpty() }
                    chunkSizes += ids.size
                    val bodyTracks = ids.joinToString(",") { raw ->
                        val id = raw.substringBefore(':')
                        """{"id":"$id","title":"Track $id","artists":[{"name":"Artist $id"}],"albums":[{"title":"Album $id","coverUri":"avatars.yandex.net/c/$id/%%"}],"durationMs":180000}"""
                    }
                    MockResponse(200, """{"result":[$bodyTracks]}""")
                }
                else -> MockResponse(404, """{"error":"unexpected ${req.method} ${req.path}"}""")
            }
        }.use { server ->
            HttpClient(OkHttp).use { http ->
                val client = YandexImportClient(apiBaseUrl = server.url)
                val progress = ArrayList<Pair<Int, Int?>>()
                val result = client.fetchPlaylistTracks(
                    client = http,
                    credential = ExternalAuthCredential.YandexOAuth(token),
                    playlist = ExternalPlaylistSummary(
                        id = "yandex:likes:42",
                        name = "Мне нравится",
                        isLiked = true,
                        isPrivate = true,
                    ),
                    onProgress = { loaded, total -> progress += loaded to total },
                )

                assertEquals(listOf(250, 10), chunkSizes)
                assertEquals(totalTracks, result.tracks.size)
                assertEquals(listOf<Pair<Int, Int?>>(250 to 260, 260 to 260), progress)
                assertEquals("Track 1", result.tracks.first().title)
                assertEquals("1", result.tracks.first().externalId)
                assertEquals("yandex", result.tracks.first().externalSource)
                assertEquals("https://avatars.yandex.net/c/1/400x400", result.tracks.first().artworkUrl)
                assertEquals("Track 260", result.tracks.last().title)
            }
        }
    }

    @Test
    fun fetchPlaylistTracksPreservesOrderWhenMixingRichAndMissingTracks() = runBlocking {
        val token = "y0_secret_playlist_token_12345"
        var requestedTrackIds: List<String> = emptyList()

        MockSpotikServer { req, _ ->
            when {
                req.method == "GET" && req.path == "/users/77/playlists/9" -> {
                    assertEquals("true", req.query["rich-tracks"])
                    MockResponse(
                        200,
                        """{"result":{"tracks":[
                            {"id":"10","track":{"id":"10","title":"First","version":"Remix","artists":[{"name":"A1"}],"albums":[{"title":"Alb1","coverUri":"avatars.yandex.net/1/%%"}],"durationMs":120000}},
                            {"id":"20","albumId":"200","track":null},
                            {"id":"30","track":{"id":"30","title":"Third (Live)","version":"Live","artists":[{"name":"A3"}],"durationMs":200000}},
                            {"id":"40","track":null}
                        ]}}""",
                    )
                }
                req.method == "POST" && req.path == "/tracks" -> {
                    val params = req.bodyText.split('&').associate { part ->
                        URLDecoder.decode(part.substringBefore('='), "UTF-8") to
                            URLDecoder.decode(part.substringAfter('='), "UTF-8")
                    }
                    requestedTrackIds = params["track-ids"].orEmpty().split(',')
                    MockResponse(
                        200,
                        """{"result":[
                            {"id":"40","title":"Fourth","artists":[{"name":"A4"}],"albums":[{"title":"Alb4"}],"durationMs":240000},
                            {"id":"20","title":"Second","artists":[{"name":"A2"}],"albums":[{"id":200,"title":"Alb2","coverUri":"avatars.yandex.net/2/%%"}],"durationMs":150000}
                        ]}""",
                    )
                }
                else -> MockResponse(404, """{"error":"unexpected ${req.path}"}""")
            }
        }.use { server ->
            HttpClient(OkHttp).use { http ->
                val client = YandexImportClient(apiBaseUrl = server.url)
                val result = client.fetchPlaylistTracks(
                    client = http,
                    credential = ExternalAuthCredential.YandexOAuth(token),
                    playlist = ExternalPlaylistSummary(id = "77:9", name = "Mixed"),
                )
                assertEquals(listOf("20:200", "40"), requestedTrackIds)
                assertEquals(
                    listOf("First (Remix)", "Second", "Third (Live)", "Fourth"),
                    result.tracks.map { it.title },
                )
                assertEquals(listOf("10", "20", "30", "40"), result.tracks.map { it.externalId })
                assertEquals("https://avatars.yandex.net/2/400x400", result.tracks[1].artworkUrl)
                assertTrue(result.warnings.isEmpty())
            }
        }
    }

    @Test
    fun fetchLikedTracksPreservesOrderWhenPostTracksResponseIsShuffled() = runBlocking {
        val rawToken = "  y0_secret_shuffled_likes_token_123  "
        val trimmedToken = rawToken.trim()
        MockSpotikServer { req, _ ->
            when {
                req.method == "GET" && req.path == "/users/55/likes/tracks" -> MockResponse(
                    200,
                    """{"result":{"library":{"tracks":[
                        {"id":"101","albumId":"1001"},
                        {"id":"102","albumId":"1002"},
                        {"id":"103"}
                    ]}}}""",
                )
                req.method == "POST" && req.path == "/tracks" -> MockResponse(
                    200,
                    """{"result":[
                        {"id":"103","title":"Third","artists":[{"name":"A3"}],"durationMs":180000},
                        {"id":"101","title":"First (Alt)","artists":[{"name":"A1"}],"albums":[{"id":9999,"title":"WrongAlb"}],"durationMs":180000},
                        {"id":"101","title":"First","artists":[{"name":"A1"}],"albums":[{"id":1001,"title":"RightAlb"}],"durationMs":180000},
                        {"id":"102","title":"Second","artists":[{"name":"A2"}],"albums":[{"id":1002,"title":"Alb2"}],"durationMs":180000}
                    ]}""",
                )
                else -> MockResponse(404, "{}")
            }
        }.use { server ->
            HttpClient(OkHttp).use { http ->
                val client = YandexImportClient(apiBaseUrl = server.url)
                val result = client.fetchPlaylistTracks(
                    client = http,
                    credential = ExternalAuthCredential.YandexOAuth(rawToken),
                    playlist = ExternalPlaylistSummary(
                        id = "yandex:likes:55",
                        name = "Мне нравится",
                        isLiked = true,
                        isPrivate = true,
                    ),
                )
                assertEquals(listOf("101", "102", "103"), result.tracks.map { it.externalId })
                assertEquals(listOf("First", "Second", "Third"), result.tracks.map { it.title })
                assertEquals("RightAlb", result.tracks[0].album)
                assertFalse(trimmedToken in SpotikLog.redact("header OAuth $trimmedToken"))
            }
        }
    }

    @Test
    fun unauthorizedMapsToAuthExpiredAndForbiddenAlwaysMapsToCaptchaOrBlocked() = runBlocking {
        val token = "y0_secret_err_token_12345"
        var statusCodeForAccount = 401
        MockSpotikServer { req, _ ->
            when (req.path) {
                "/account/status" -> MockResponse(statusCodeForAccount, """{"error":"denied"}""")
                "/users/1/likes/tracks" -> MockResponse(403, """{"error":"captcha"}""")
                else -> MockResponse(404, "{}")
            }
        }.use { server ->
            HttpClient(OkHttp).use { http ->
                val client = YandexImportClient(apiBaseUrl = server.url)
                val authErr = assertFailsWith<ExternalImportException> {
                    client.fetchAccountAndPlaylists(http, ExternalAuthCredential.YandexOAuth(token))
                }
                assertEquals("auth_expired", authErr.code)
                assertFalse(token in authErr.message)

                statusCodeForAccount = 403
                val accountCaptchaErr = assertFailsWith<ExternalImportException> {
                    client.fetchAccountAndPlaylists(http, ExternalAuthCredential.YandexOAuth(token))
                }
                assertEquals("captcha_or_blocked", accountCaptchaErr.code)
                assertFalse(token in accountCaptchaErr.message)

                val captchaErr = assertFailsWith<ExternalImportException> {
                    client.fetchPlaylistTracks(
                        http,
                        ExternalAuthCredential.YandexOAuth(token),
                        ExternalPlaylistSummary(id = "yandex:likes:1", name = "Мне нравится", isLiked = true),
                    )
                }
                assertEquals("captcha_or_blocked", captchaErr.code)
                assertFalse(token in captchaErr.message)
            }
        }
    }
}
