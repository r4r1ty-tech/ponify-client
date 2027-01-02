package com.varuna.rustify.spotik.core

import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import kotlinx.coroutines.runBlocking
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import java.util.Collections
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DeezerImportClientTest {

    private data class GwRequest(
        val method: String,
        val path: String,
        val query: Map<String, String>,
        val headers: Map<String, String>,
        val bodyText: String,
    )

    private data class GwResponse(
        val status: Int = 200,
        val body: String = "{}",
        val contentType: String = "application/json; charset=utf-8",
        val setCookies: List<String> = emptyList(),
    )

    private class MultiCookieMockServer(
        private val handler: (GwRequest, Int) -> GwResponse,
    ) : AutoCloseable {
        private val socket = ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"))
        val url: String = "http://127.0.0.1:${socket.localPort}/ajax/gw-light.php"
        val requests: MutableList<GwRequest> = Collections.synchronizedList(ArrayList())
        private val running = AtomicBoolean(true)
        private val thread = thread(isDaemon = true, name = "deezer-mock-server") {
            while (running.get()) {
                val client = try { socket.accept() } catch (_: Exception) { null } ?: continue
                try {
                    client.soTimeout = 5000
                    handle(client)
                } catch (_: Exception) {
                } finally {
                    runCatching { client.close() }
                }
            }
        }

        private fun handle(client: Socket) {
            val input = BufferedInputStream(client.getInputStream())
            val head = ByteArrayOutputStream()
            while (true) {
                val b = input.read()
                if (b < 0) return
                head.write(b)
                val arr = head.toByteArray()
                if (arr.size >= 4 &&
                    arr[arr.size - 4] == 13.toByte() && arr[arr.size - 3] == 10.toByte() &&
                    arr[arr.size - 2] == 13.toByte() && arr[arr.size - 1] == 10.toByte()
                ) break
            }
            val lines = head.toString(Charsets.ISO_8859_1.name()).split("\r\n")
            val requestLine = lines.first().split(" ")
            val method = requestLine[0]
            val target = requestLine[1]
            val headers = LinkedHashMap<String, String>()
            for (line in lines.drop(1)) {
                val idx = line.indexOf(':')
                if (idx > 0) headers[line.substring(0, idx).trim().lowercase()] = line.substring(idx + 1).trim()
            }
            val length = headers["content-length"]?.toIntOrNull() ?: 0
            val body = ByteArray(length)
            var off = 0
            while (off < length) {
                val n = input.read(body, off, length - off)
                if (n < 0) break
                off += n
            }
            val path = target.substringBefore('?')
            val query = LinkedHashMap<String, String>()
            target.substringAfter('?', "").split('&').filter { it.isNotEmpty() }.forEach { part ->
                val k = part.substringBefore('=')
                val v = part.substringAfter('=', "")
                query[URLDecoder.decode(k, "UTF-8")] = URLDecoder.decode(v, "UTF-8")
            }
            val req = GwRequest(method, path, query, headers, body.copyOf(off).toString(Charsets.UTF_8))
            requests += req
            val resp = handler(req, requests.size)
            val bytes = resp.body.toByteArray(Charsets.UTF_8)
            val out = client.getOutputStream()
            val sb = StringBuilder()
            sb.append("HTTP/1.1 ${resp.status} Status\r\n")
            sb.append("Content-Type: ${resp.contentType}\r\n")
            sb.append("Content-Length: ${bytes.size}\r\n")
            sb.append("Connection: close\r\n")
            for (cookie in resp.setCookies) {
                sb.append("Set-Cookie: $cookie\r\n")
            }
            sb.append("\r\n")
            out.write(sb.toString().toByteArray(Charsets.US_ASCII))
            out.write(bytes)
            out.flush()
        }

        override fun close() {
            running.set(false)
            runCatching { socket.close() }
            runCatching { thread.join(1500) }
        }
    }

    private fun testArl(): String = "a".repeat(64)

    @Test
    fun getUserDataExtractsSidAmongMultipleSetCookiesAndParsesPageProfile() = runBlocking {
        MultiCookieMockServer { req, _ ->
            when (req.query["method"]) {
                "deezer.getUserData" -> GwResponse(
                    body = """
                        {
                          "error": [],
                          "results": {
                            "checkForm": "csrf_token_xyz",
                            "USER": {
                              "USER_ID": "123456",
                              "BLOG_NAME": "Alex Deezer",
                              "LOVEDTRACKS_ID": 999888
                            }
                          }
                        }
                    """.trimIndent(),
                    setCookies = listOf(
                        "dzr_uniq_id=dzr_uniq_id_123; Path=/; HttpOnly",
                        "sid=session_sid_42; Path=/; Secure; HttpOnly",
                        "comeback=1; Path=/",
                    ),
                )
                "deezer.pageProfile" -> GwResponse(
                    body = """
                        {
                          "error": [],
                          "results": {
                            "TAB": {
                              "playlists": {
                                "data": [
                                  {
                                    "PLAYLIST_ID": "101",
                                    "TITLE": "Secret Mix",
                                    "NB_SONG": "15",
                                    "STATUS": 1,
                                    "PARENT_USERNAME": "alex",
                                    "PLAYLIST_PICTURE": "abc123hash",
                                    "PICTURE_TYPE": "playlist"
                                  },
                                  {
                                    "PLAYLIST_ID": 202,
                                    "TITLE": "Public Road",
                                    "NB_SONG": 40,
                                    "STATUS": "0",
                                    "PARENT_USERNAME": "friend",
                                    "PLAYLIST_PICTURE": "def456hash",
                                    "PICTURE_TYPE": "cover"
                                  }
                                ]
                              }
                            }
                          }
                        }
                    """.trimIndent(),
                )
                else -> GwResponse(status = 404)
            }
        }.use { server ->
            HttpClient(OkHttp).use { http ->
                val client = DeezerImportClient(gwUrl = server.url)
                val (account, playlists) = client.fetchAccountAndPlaylists(
                    client = http,
                    credential = ExternalAuthCredential.DeezerArl(testArl()),
                )

                assertEquals(ExternalMusicService.DEEZER, account.service)
                assertEquals("123456", account.userId)
                assertEquals("Alex Deezer", account.displayName)

                assertEquals(3, playlists.size)
                val loved = playlists[0]
                assertEquals("999888", loved.id)
                assertEquals("Любимые треки", loved.name)
                assertTrue(loved.isLiked)
                assertTrue(loved.isPrivate)

                val privatePl = playlists[1]
                assertEquals("101", privatePl.id)
                assertEquals("Secret Mix", privatePl.name)
                assertEquals(15, privatePl.trackCount)
                assertTrue(privatePl.isPrivate)
                assertFalse(privatePl.isLiked)
                assertEquals("alex", privatePl.ownerName)
                assertEquals(
                    "https://e-cdn-images.dzcdn.net/images/playlist/abc123hash/500x500-000000-80-0-0.jpg",
                    privatePl.coverUrl,
                )

                val publicPl = playlists[2]
                assertEquals("202", publicPl.id)
                assertEquals(40, publicPl.trackCount)
                assertFalse(publicPl.isPrivate)
                assertEquals(
                    "https://e-cdn-images.dzcdn.net/images/cover/def456hash/500x500-000000-80-0-0.jpg",
                    publicPl.coverUrl,
                )

                assertEquals(2, server.requests.size)
                val userReq = server.requests[0]
                assertEquals("null", userReq.query["api_token"])
                assertEquals("arl=${testArl()}", userReq.headers["cookie"])

                val profileReq = server.requests[1]
                assertEquals("csrf_token_xyz", profileReq.query["api_token"])
                assertEquals("arl=${testArl()}; sid=session_sid_42", profileReq.headers["cookie"])
                assertTrue(profileReq.bodyText.contains(""""user_id":"123456""""))
            }
        }
    }

    @Test
    fun getUserDataMarksExistingLovedPlaylistInsteadOfDuplicating() = runBlocking {
        MultiCookieMockServer { req, _ ->
            when (req.query["method"]) {
                "deezer.getUserData" -> GwResponse(
                    body = """{"error":[],"results":{"checkForm":"tok","USER":{"USER_ID":7,"BLOG_NAME":"U","LOVEDTRACKS_ID":"555"}}}""",
                )
                "deezer.pageProfile" -> GwResponse(
                    body = """
                        {
                          "error": [],
                          "results": {
                            "TAB": {
                              "playlists": {
                                "data": [
                                  {"PLAYLIST_ID": 555, "TITLE": "Loved Music", "NB_SONG": 3, "STATUS": 1}
                                ]
                              }
                            }
                          }
                        }
                    """.trimIndent(),
                )
                else -> GwResponse(status = 404)
            }
        }.use { server ->
            HttpClient(OkHttp).use { http ->
                val (_, playlists) = DeezerImportClient(server.url).fetchAccountAndPlaylists(
                    http,
                    ExternalAuthCredential.DeezerArl(testArl()),
                )
                assertEquals(1, playlists.size)
                assertEquals("555", playlists[0].id)
                assertTrue(playlists[0].isLiked)
            }
        }
    }

    @Test
    fun getUserDataZeroUserIdThrowsAuthExpired() = runBlocking {
        MultiCookieMockServer { _, _ ->
            GwResponse(
                body = """{"error":[],"results":{"checkForm":"tok","USER":{"USER_ID":0,"BLOG_NAME":""}}}""",
            )
        }.use { server ->
            HttpClient(OkHttp).use { http ->
                val ex = assertFailsWith<ExternalImportException> {
                    DeezerImportClient(server.url).fetchAccountAndPlaylists(
                        http,
                        ExternalAuthCredential.DeezerArl(testArl()),
                    )
                }
                assertEquals("auth_expired", ex.code)
            }
        }
    }

    @Test
    fun cloudflareHtml403ThrowsVpnRequired() = runBlocking {
        MultiCookieMockServer { _, _ ->
            GwResponse(
                status = 403,
                contentType = "text/html; charset=utf-8",
                body = "<!DOCTYPE html><html><head><title>Just a moment...</title></head><body>cf</body></html>",
            )
        }.use { server ->
            HttpClient(OkHttp).use { http ->
                val ex = assertFailsWith<ExternalImportException> {
                    DeezerImportClient(server.url).fetchAccountAndPlaylists(
                        http,
                        ExternalAuthCredential.DeezerArl(testArl()),
                    )
                }
                assertEquals("vpn_required", ex.code)
                assertTrue(ex.message.contains("VPN"))
            }
        }
    }

    @Test
    fun pagePlaylistPaginatesWithGetSongsAndParsesFlexibleStringAndNumericFields() = runBlocking {
        val progressEvents = ArrayList<Pair<Int, Int?>>()
        MultiCookieMockServer { req, _ ->
            when (req.query["method"]) {
                "deezer.getUserData" -> GwResponse(
                    body = """{"error":[],"results":{"checkForm":"tok_1","USER":{"USER_ID":"42","BLOG_NAME":"Tester","LOVEDTRACKS_ID":"0"}}}""",
                    setCookies = listOf("sid=sid_1; Path=/"),
                )
                "deezer.pagePlaylist" -> GwResponse(
                    body = """
                        {
                          "error": [],
                          "results": {
                            "SONGS": {
                              "total": "3",
                              "data": [
                                {
                                  "SNG_ID": "1001",
                                  "SNG_TITLE": "First Song",
                                  "VERSION": "(Live)",
                                  "ARTISTS": [{"ART_NAME": "Artist A"}, {"ART_NAME": "Artist B"}],
                                  "ALB_TITLE": "Album One",
                                  "DURATION": "215",
                                  "ISRC": "usabc1234567",
                                  "ALB_PICTURE": "coverhash1"
                                },
                                {
                                  "SNG_ID": 1002,
                                  "SNG_TITLE": "Second Song",
                                  "ART_NAME": "Solo Artist",
                                  "ALB_TITLE": "Album Two",
                                  "DURATION": 180,
                                  "ISRC": "BAD",
                                  "ALB_PICTURE": "coverhash2"
                                }
                              ]
                            }
                          }
                        }
                    """.trimIndent(),
                )
                "playlist.getSongs" -> GwResponse(
                    body = """
                        {
                          "error": [],
                          "results": {
                            "total": 3,
                            "data": [
                              {
                                "SNG_ID": 1003,
                                "SNG_TITLE": "Third Song",
                                "VERSION": "",
                                "ARTISTS": [],
                                "ART_NAME": "Fallback Artist",
                                "DURATION": "95"
                              }
                            ]
                          }
                        }
                    """.trimIndent(),
                )
                else -> GwResponse(status = 404)
            }
        }.use { server ->
            HttpClient(OkHttp).use { http ->
                val result = DeezerImportClient(server.url).fetchPlaylistTracks(
                    client = http,
                    credential = ExternalAuthCredential.DeezerArl(testArl()),
                    playlist = ExternalPlaylistSummary(id = "777", name = "Mixed", trackCount = 3),
                    onProgress = { loaded, total -> progressEvents += loaded to total },
                )

                assertEquals(3, result.tracks.size)
                assertTrue(result.warnings.isEmpty())

                val t1 = result.tracks[0]
                assertEquals("First Song (Live)", t1.title)
                assertEquals(listOf("Artist A", "Artist B"), t1.artists)
                assertEquals("Album One", t1.album)
                assertEquals(215_000L, t1.durationMs)
                assertEquals("USABC1234567", t1.isrc)
                assertEquals(
                    "https://e-cdn-images.dzcdn.net/images/cover/coverhash1/500x500-000000-80-0-0.jpg",
                    t1.artworkUrl,
                )
                assertEquals("1001", t1.externalId)
                assertEquals("deezer", t1.externalSource)

                val t2 = result.tracks[1]
                assertEquals("Second Song", t2.title)
                assertEquals(listOf("Solo Artist"), t2.artists)
                assertEquals(180_000L, t2.durationMs)
                assertNull(t2.isrc)
                assertEquals("1002", t2.externalId)

                val t3 = result.tracks[2]
                assertEquals("Third Song", t3.title)
                assertEquals(listOf("Fallback Artist"), t3.artists)
                assertEquals(95_000L, t3.durationMs)
                assertNull(t3.artworkUrl)
                assertEquals("1003", t3.externalId)

                assertEquals<List<Pair<Int, Int?>>>(listOf(2 to 3, 3 to 3), progressEvents)

                val getSongsReq = server.requests.first { it.query["method"] == "playlist.getSongs" }
                assertTrue(getSongsReq.bodyText.contains(""""start":2"""))
                assertTrue(getSongsReq.bodyText.contains(""""nb":500"""))
            }
        }
    }

    @Test
    fun likedPlaylistFallsBackToFavoriteSongGetListWhenPagePlaylistEmpty() = runBlocking {
        MultiCookieMockServer { req, _ ->
            when (req.query["method"]) {
                "deezer.getUserData" -> GwResponse(
                    body = """{"error":[],"results":{"checkForm":"tok","USER":{"USER_ID":42,"BLOG_NAME":"U","LOVEDTRACKS_ID":"999"}}}""",
                )
                "deezer.pagePlaylist" -> GwResponse(
                    body = """{"error":[],"results":{"SONGS":{"total":0,"data":[]}}}""",
                )
                "favorite_song.getList" -> GwResponse(
                    body = """
                        {
                          "error": [],
                          "results": {
                            "total": 1,
                            "data": [
                              {
                                "SNG_ID": "8888",
                                "SNG_TITLE": "Loved Track",
                                "ART_NAME": "Fav Artist",
                                "ALB_TITLE": "Fav Album",
                                "DURATION": 200,
                                "ALB_PICTURE": "favpic"
                              }
                            ]
                          }
                        }
                    """.trimIndent(),
                )
                else -> GwResponse(status = 404)
            }
        }.use { server ->
            HttpClient(OkHttp).use { http ->
                val result = DeezerImportClient(server.url).fetchPlaylistTracks(
                    client = http,
                    credential = ExternalAuthCredential.DeezerArl(testArl()),
                    playlist = ExternalPlaylistSummary(id = "999", name = "Любимые треки", isLiked = true),
                )

                assertEquals(1, result.tracks.size)
                assertEquals("Loved Track", result.tracks[0].title)
                assertEquals("8888", result.tracks[0].externalId)
                assertEquals("deezer", result.tracks[0].externalSource)
                assertTrue(server.requests.any { it.query["method"] == "favorite_song.getList" })
            }
        }
    }

    @Test
    fun gwTokenErrorRefreshesSessionOnceAndRetries() = runBlocking {
        var userDataCalls = 0
        var pagePlaylistCalls = 0
        MultiCookieMockServer { req, _ ->
            when (req.query["method"]) {
                "deezer.getUserData" -> {
                    userDataCalls += 1
                    GwResponse(
                        body = """{"error":[],"results":{"checkForm":"tok_$userDataCalls","USER":{"USER_ID":1,"BLOG_NAME":"U"}}}""",
                        setCookies = listOf("sid=sid_$userDataCalls; Path=/"),
                    )
                }
                "deezer.pagePlaylist" -> {
                    pagePlaylistCalls += 1
                    if (pagePlaylistCalls == 1) {
                        GwResponse(
                            body = """{"error":{"VALID_TOKEN_REQUIRED":"Invalid CSRF token"},"results":[]}""",
                        )
                    } else {
                        GwResponse(
                            body = """{"error":[],"results":{"SONGS":{"total":1,"data":[{"SNG_ID":7,"SNG_TITLE":"Recovered","ART_NAME":"Band","DURATION":120}]}}}""",
                        )
                    }
                }
                else -> GwResponse(status = 404)
            }
        }.use { server ->
            HttpClient(OkHttp).use { http ->
                val result = DeezerImportClient(server.url).fetchPlaylistTracks(
                    client = http,
                    credential = ExternalAuthCredential.DeezerArl(testArl()),
                    playlist = ExternalPlaylistSummary(id = "55", name = "Retry Me"),
                )
                assertEquals(2, userDataCalls)
                assertEquals(2, pagePlaylistCalls)
                assertEquals(1, result.tracks.size)
                assertEquals("Recovered", result.tracks[0].title)
                val secondPlaylistReq = server.requests.last { it.query["method"] == "deezer.pagePlaylist" }
                assertEquals("tok_2", secondPlaylistReq.query["api_token"])
                assertEquals("arl=${testArl()}; sid=sid_2", secondPlaylistReq.headers["cookie"])
            }
        }
    }
}
