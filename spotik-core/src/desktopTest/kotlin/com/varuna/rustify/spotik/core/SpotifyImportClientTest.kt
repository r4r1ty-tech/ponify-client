package com.varuna.rustify.spotik.core

import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class SpotifyImportClientTest {

    @Test
    fun rfc6238TotpVectorsMatchStandard() {
        val secret = "12345678901234567890".encodeToByteArray()
        val vectors = listOf(
            59L to "94287082",
            1_111_111_109L to "07081804",
            1_111_111_111L to "14050471",
            1_234_567_890L to "89005924",
            2_000_000_000L to "69279037",
            20_000_000_000L to "65353130",
        )
        for ((ts, expected8) in vectors) {
            assertEquals(expected8, SpotifyTotp.generate(secret, ts, periodSeconds = 30L, digits = 8))
            assertEquals(expected8.takeLast(6), SpotifyTotp.generate(secret, ts, periodSeconds = 30L, digits = 6))
        }
    }

    @Test
    fun extractTotpNuanceMatchesWebPlayerReferenceVector() {
        val js = """x=1;ej=[{secret:'Ab9_x"z',version:7},{secret:"old!",version:3}].map(e=>e)"""
        val nuance = SpotifyTotp.extractTotpNuance(js)!!
        assertEquals(7, nuance.version)
        assertEquals("72104508311744117", nuance.secretBytes.decodeToString())
        val fromBase32 = SpotifyTotp.base32Decode("G4ZDCMBUGUYDQMZRGE3TINBRGE3Q")
        assertTrue(nuance.secretBytes.contentEquals(fromBase32))
        assertEquals(null, SpotifyTotp.extractTotpNuance("no secret here"))
    }

    @Test
    fun exchangeSpDcForAccessTokenScrapesBundleAndFallsBackToGist() = runBlocking {
        val serverTimeSec = 1_700_000_000L
        val localNowMs = 1_700_000_060_000L // +60s offset to verify totp != totpServer
        val expectedSecret = "72104508311744117".encodeToByteArray()
        val expectedLocalTotp = SpotifyTotp.generate(expectedSecret, localNowMs / 1000L)
        val expectedServerTotp = SpotifyTotp.generate(expectedSecret, serverTimeSec)

        // 1) Web-player bundle scraping path
        MockSpotikServer { req, _ ->
            when {
                req.path == "/" -> MockResponse(
                    200,
                    """<html><script src="/cdn/web-player/web-player.abc123.js"></script></html>""",
                    headers = mapOf("Content-Type" to "text/html"),
                )
                req.path == "/cdn/web-player/web-player.abc123.js" -> MockResponse(
                    200,
                    """x=1;ej=[{secret:'Ab9_x"z',version:7},{secret:"old!",version:3}]""",
                    headers = mapOf("Content-Type" to "application/javascript"),
                )
                req.path == "/api/server-time" -> MockResponse(
                    200,
                    """{"serverTime":$serverTimeSec}""",
                )
                req.path == "/api/token" -> {
                    assertEquals("transport", req.query["reason"])
                    assertEquals("web-player", req.query["productType"])
                    assertEquals("7", req.query["totpVer"])
                    assertEquals(expectedLocalTotp, req.query["totp"])
                    assertEquals(expectedServerTotp, req.query["totpServer"])
                    assertEquals("WebPlayer", req.headers["app-platform"])
                    assertEquals("sp_dc=test_sp_dc_cookie;", req.headers["cookie"])
                    MockResponse(
                        200,
                        """{"clientId":"cid_1","accessToken":"tok_from_spdc","accessTokenExpirationTimestampMs":1700003600000,"isAnonymous":false}""",
                    )
                }
                else -> MockResponse(404, "{}")
            }
        }.use { server ->
            HttpClient(OkHttp).use { http ->
                val token = exchangeSpDcForAccessToken(
                    client = http,
                    spDc = "test_sp_dc_cookie",
                    tokenBaseUrl = server.url,
                    gistUrl = "${server.url}/gist",
                    nowMs = { localNowMs },
                )
                assertEquals("tok_from_spdc", token.accessToken)
                assertEquals("cid_1", token.clientId)
                assertEquals(1_700_003_600_000L, token.expiresAtMs)
            }
        }

        // 2) Fallback to GitHub Gist when bundle fails
        val gistSecret = "GEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQ"
        val gistTotpServer = SpotifyTotp.generate(SpotifyTotp.base32Decode(gistSecret), serverTimeSec)
        MockSpotikServer { req, _ ->
            when {
                req.path == "/" -> MockResponse(500, "err")
                req.path == "/gist" -> {
                    val nuances = """[{"v":12,"s":"$gistSecret"}]"""
                    val body = buildJsonObject {
                        putJsonObject("files") {
                            putJsonObject("nuances.json") {
                                put("content", nuances)
                            }
                        }
                    }.toString()
                    MockResponse(200, body)
                }
                req.path == "/api/server-time" -> MockResponse(200, """{"serverTime":$serverTimeSec}""")
                req.path == "/api/token" -> {
                    assertEquals("12", req.query["totpVer"])
                    assertEquals(gistTotpServer, req.query["totpServer"])
                    MockResponse(
                        200,
                        """{"clientId":"cid_gist","accessToken":"tok_from_gist","accessTokenExpirationTimestampMs":1700007200000,"isAnonymous":false}""",
                    )
                }
                else -> MockResponse(404, "{}")
            }
        }.use { server ->
            HttpClient(OkHttp).use { http ->
                val token = exchangeSpDcForAccessToken(
                    client = http,
                    spDc = "test_sp_dc_cookie",
                    tokenBaseUrl = server.url,
                    gistUrl = "${server.url}/gist",
                    nowMs = { serverTimeSec * 1000L },
                )
                assertEquals("tok_from_gist", token.accessToken)
                assertEquals("cid_gist", token.clientId)
            }
        }
    }

    @Test
    fun fetchAccountAndPlaylistsUsesLibraryV3AndLikedSongs() = runBlocking {
        MockSpotikServer { req, _ ->
            when {
                req.method == "POST" && req.path == "/pathfinder/v2/query" -> {
                    assertEquals("Bearer tok_live", req.headers["authorization"])
                    assertEquals("WebPlayer", req.headers["app-platform"])
                    assertEquals("ct_live", req.headers["client-token"])
                    val body = SpotikJson.parseToJsonElement(req.bodyText).jsonObject
                    val op = body["operationName"]!!.jsonPrimitive.content
                    val hash = body["extensions"]!!.jsonObject["persistedQuery"]!!.jsonObject["sha256Hash"]!!.jsonPrimitive.content
                    when (op) {
                        "fetchLibraryTracks" -> {
                            assertEquals(SpotifyImportClient.HASH_FETCH_LIBRARY_TRACKS, hash)
                            MockResponse(200, """{"data":{"me":{"library":{"tracks":{"totalCount":42,"items":[]}}}}}""")
                        }
                        "libraryV3" -> {
                            assertEquals(SpotifyImportClient.HASH_LIBRARY_V3, hash)
                            MockResponse(
                                200,
                                """
                                {
                                  "data": {
                                    "me": {
                                      "libraryV3": {
                                        "totalCount": 2,
                                        "items": [
                                          {
                                            "item": {
                                              "__typename": "PlaylistResponseWrapper",
                                              "_uri": "spotify:playlist:pl1",
                                              "data": {
                                                "__typename": "Playlist",
                                                "name": "Night Drive",
                                                "description": "Synthwave",
                                                "public": false,
                                                "images": { "items": [ { "sources": [ { "url": "https://i.scdn.co/image/pl1.jpg", "width": 640 } ] } ] },
                                                "ownerV2": { "data": { "name": "Alex" } }
                                              }
                                            }
                                          },
                                          {
                                            "item": {
                                              "__typename": "PlaylistResponseWrapper",
                                              "_uri": "spotify:playlist:pl2",
                                              "data": {
                                                "__typename": "Playlist",
                                                "name": "Gym Mix",
                                                "public": true,
                                                "ownerV2": { "data": { "name": "Spotify" } }
                                              }
                                            }
                                          }
                                        ]
                                      }
                                    }
                                  }
                                }
                                """.trimIndent(),
                            )
                        }
                        else -> MockResponse(400, "{}")
                    }
                }
                req.method == "GET" && req.path == "/v1/me" -> MockResponse(
                    200,
                    """{"id":"user_42","display_name":"Alexey","images":[{"url":"https://i.scdn.co/image/avatar.jpg","width":300}]}""",
                )
                else -> MockResponse(404, "{}")
            }
        }.use { server ->
            val client = SpotifyImportClient(
                pathfinderUrl = "${server.url}/pathfinder/v2/query",
                restBaseUrl = "${server.url}/v1",
                tokenBaseUrl = server.url,
            )
            HttpClient(OkHttp).use { http ->
                val (account, playlists) = client.fetchAccountAndPlaylists(
                    http,
                    ExternalAuthCredential.SpotifySession(bearerToken = "tok_live", clientToken = "ct_live"),
                )
                assertEquals("user_42", account.userId)
                assertEquals("Alexey", account.displayName)
                assertEquals("https://i.scdn.co/image/avatar.jpg", account.avatarUrl)
                assertEquals(3, playlists.size)

                val liked = playlists[0]
                assertEquals("spotify:liked", liked.id)
                assertTrue(liked.isLiked)
                assertTrue(liked.isPrivate)
                assertEquals(42, liked.trackCount)

                val pl1 = playlists[1]
                assertEquals("pl1", pl1.id)
                assertEquals("Night Drive", pl1.name)
                assertEquals("Alex", pl1.ownerName)
                assertEquals("https://i.scdn.co/image/pl1.jpg", pl1.coverUrl)
                assertTrue(pl1.isPrivate)

                assertEquals("pl2", playlists[2].id)
                assertEquals("Gym Mix", playlists[2].name)
            }
        }
    }

    @Test
    fun fetchPlaylistTracksPaginatesOver100AndHandlesLocalTracks() = runBlocking {
        val progressEvents = ArrayList<Pair<Int, Int?>>()
        MockSpotikServer { req, _ ->
            if (req.method == "POST" && req.path == "/pathfinder/v2/query") {
                val body = SpotikJson.parseToJsonElement(req.bodyText).jsonObject
                val vars = body["variables"]!!.jsonObject
                assertEquals("spotify:playlist:big120", vars["uri"]!!.jsonPrimitive.content)
                val offset = vars["offset"]!!.jsonPrimitive.int
                val count = if (offset == 0) 100 else 20
                val items = buildJsonArray {
                    for (i in 0 until count) {
                        val idx = offset + i + 1
                        if (idx == 119) {
                            add(
                                buildJsonObject {
                                    putJsonObject("itemV2") {
                                        putJsonObject("data") {
                                            put("__typename", "Track")
                                            put("uri", "spotify:local:Local+Artist:Local+Album:Local+Song:185")
                                            put("name", "Local Song")
                                        }
                                    }
                                },
                            )
                        } else if (idx == 120) {
                            add(
                                buildJsonObject {
                                    putJsonObject("itemV2") {
                                        putJsonObject("data") {
                                            put("__typename", "Episode")
                                            put("uri", "spotify:episode:ep120")
                                            put("name", "Podcast Episode")
                                        }
                                    }
                                },
                            )
                        } else {
                            add(
                                buildJsonObject {
                                    putJsonObject("itemV2") {
                                        putJsonObject("data") {
                                            put("__typename", "Track")
                                            put("uri", "spotify:track:trk$idx")
                                            put("name", "Song $idx")
                                            putJsonObject("duration") { put("totalMilliseconds", 180_000 + idx) }
                                            putJsonObject("externalIds") { put("isrc", "USRC17607839") }
                                            putJsonObject("artists") {
                                                putJsonArray("items") {
                                                    add(
                                                        buildJsonObject {
                                                            putJsonObject("profile") { put("name", "Artist $idx") }
                                                        },
                                                    )
                                                }
                                            }
                                            putJsonObject("albumOfTrack") {
                                                put("name", "Album $idx")
                                                putJsonObject("coverArt") {
                                                    putJsonArray("sources") {
                                                        add(
                                                            buildJsonObject {
                                                                put("url", "https://i.scdn.co/image/t$idx.jpg")
                                                                put("width", 640)
                                                            },
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                },
                            )
                        }
                    }
                }
                val respBody = buildJsonObject {
                    putJsonObject("data") {
                        putJsonObject("playlistV2") {
                            put("__typename", "Playlist")
                            putJsonObject("content") {
                                put("totalCount", 120)
                                put("items", items)
                            }
                        }
                    }
                }.toString()
                MockResponse(200, respBody)
            } else {
                MockResponse(404, "{}")
            }
        }.use { server ->
            val client = SpotifyImportClient(
                pathfinderUrl = "${server.url}/pathfinder/v2/query",
                restBaseUrl = "${server.url}/v1",
                tokenBaseUrl = server.url,
            )
            HttpClient(OkHttp).use { http ->
                val result = client.fetchPlaylistTracks(
                    client = http,
                    credential = ExternalAuthCredential.SpotifySession(bearerToken = "tok_live"),
                    playlist = ExternalPlaylistSummary(id = "big120", name = "Big 120", trackCount = 120),
                    onProgress = { loaded, total -> progressEvents += loaded to total },
                )
                // 118 regular tracks + 1 cleanly mapped local track (1 episode skipped)
                assertEquals(119, result.tracks.size)
                assertEquals("Song 1", result.tracks.first().title)
                assertEquals("trk1", result.tracks.first().externalId)
                assertEquals("spotify", result.tracks.first().externalSource)
                assertEquals("USRC17607839", result.tracks.first().isrc)
                assertEquals("https://i.scdn.co/image/t1.jpg", result.tracks.first().artworkUrl)
                assertEquals("Local Song", result.tracks.last().title)
                assertEquals(listOf("Local Artist"), result.tracks.last().artists)
                assertEquals(185_000L, result.tracks.last().durationMs)
                assertEquals("spotify_local", result.tracks.last().externalSource)
                assertEquals<List<Pair<Int, Int?>>>(listOf(100 to 120, 119 to 120), progressEvents)
            }
        }
    }

    @Test
    fun persistedQueryNotFoundFallsBackToRestAndTracksEndpoint() = runBlocking {
        MockSpotikServer { req, _ ->
            when {
                req.method == "POST" && req.path == "/pathfinder/v2/query" -> MockResponse(
                    200,
                    """{"errors":[{"message":"PersistedQueryNotFound","extensions":{"code":"PERSISTED_QUERY_NOT_FOUND"}}]}""",
                )
                req.method == "GET" && req.path == "/v1/me" -> MockResponse(
                    200,
                    """{"id":"u_rest","display_name":"REST User"}""",
                )
                req.method == "GET" && req.path == "/v1/me/tracks" -> MockResponse(
                    200,
                    """{"total":7,"items":[]}""",
                )
                req.method == "GET" && req.path == "/v1/me/playlists" -> MockResponse(
                    200,
                    """{"items":[{"id":"rpl1","name":"REST Playlist","tracks":{"total":1},"public":true,"owner":{"display_name":"Owner"}}],"next":null}""",
                )
                req.method == "GET" && req.path == "/v1/playlists/rpl1/items" -> MockResponse(404, "{}")
                req.method == "GET" && req.path == "/v1/playlists/rpl1/tracks" -> MockResponse(
                    200,
                    """
                    {
                      "total": 1,
                      "next": null,
                      "items": [
                        {
                          "track": {
                            "type": "track",
                            "id": "rest_trk_1",
                            "name": "Fallback Track",
                            "duration_ms": 210000,
                            "artists": [{"name": "Fallback Artist"}],
                            "album": {"name": "Fallback Album", "images": [{"url": "https://i.scdn.co/image/fb.jpg", "width": 640}]},
                            "external_ids": {"isrc": "GBUM71505078"}
                          }
                        }
                      ]
                    }
                    """.trimIndent(),
                )
                else -> MockResponse(404, "{}")
            }
        }.use { server ->
            val client = SpotifyImportClient(
                pathfinderUrl = "${server.url}/pathfinder/v2/query",
                restBaseUrl = "${server.url}/v1",
                tokenBaseUrl = server.url,
            )
            HttpClient(OkHttp).use { http ->
                val (account, playlists) = client.fetchAccountAndPlaylists(
                    http,
                    ExternalAuthCredential.SpotifySession(bearerToken = "tok_rest"),
                )
                assertEquals("REST User", account.displayName)
                assertEquals(2, playlists.size)
                assertEquals(7, playlists[0].trackCount)
                assertEquals("rpl1", playlists[1].id)

                val tracks = client.fetchPlaylistTracks(
                    http,
                    ExternalAuthCredential.SpotifySession(bearerToken = "tok_rest"),
                    playlists[1],
                )
                assertEquals(1, tracks.tracks.size)
                assertEquals("Fallback Track", tracks.tracks[0].title)
                assertEquals("rest_trk_1", tracks.tracks[0].externalId)
                assertEquals("GBUM71505078", tracks.tracks[0].isrc)
            }
        }
    }

    @Test
    fun unauthorizedReturnsAuthExpiredAndRefreshesOnceWithSpDc() = runBlocking {
        // 1) No sp_dc -> auth_expired
        MockSpotikServer { _, _ -> MockResponse(401, """{"error":"unauthorized"}""") }.use { server ->
            val client = SpotifyImportClient(
                pathfinderUrl = "${server.url}/pathfinder/v2/query",
                restBaseUrl = "${server.url}/v1",
                tokenBaseUrl = server.url,
            )
            HttpClient(OkHttp).use { http ->
                val ex = assertFailsWith<ExternalImportException> {
                    client.fetchAccountAndPlaylists(
                        http,
                        ExternalAuthCredential.SpotifySession(bearerToken = "expired_tok"),
                    )
                }
                assertEquals("auth_expired", ex.code)
            }
        }

        // 2) With sp_dc -> refreshes once on 401 and retries
        MockSpotikServer { req, _ ->
            when {
                req.path == "/" -> MockResponse(
                    200,
                    """<script src="/cdn/web-player/web-player.v1.js"></script>""",
                )
                req.path == "/cdn/web-player/web-player.v1.js" -> MockResponse(
                    200,
                    """ej=[{secret:'Ab9_x"z',version:7}]""",
                )
                req.path == "/api/server-time" -> MockResponse(200, """{"serverTime":1700000000}""")
                req.path == "/api/token" -> MockResponse(
                    200,
                    """{"clientId":"c","accessToken":"fresh_tok","accessTokenExpirationTimestampMs":1700003600000,"isAnonymous":false}""",
                )
                req.method == "POST" && req.path == "/pathfinder/v2/query" -> {
                    if (req.headers["authorization"] == "Bearer stale_tok") {
                        MockResponse(401, """{"error":"expired"}""")
                    } else {
                        assertEquals("Bearer fresh_tok", req.headers["authorization"])
                        MockResponse(200, """{"data":{"me":{"library":{"tracks":{"totalCount":3,"items":[]}},"libraryV3":{"totalCount":0,"items":[]}}}}""")
                    }
                }
                req.method == "GET" && req.path == "/v1/me" -> MockResponse(200, """{"id":"u1","display_name":"U1"}""")
                else -> MockResponse(404, "{}")
            }
        }.use { server ->
            val client = SpotifyImportClient(
                pathfinderUrl = "${server.url}/pathfinder/v2/query",
                restBaseUrl = "${server.url}/v1",
                tokenBaseUrl = server.url,
                nowMs = { 1_700_000_000_000L },
            )
            HttpClient(OkHttp).use { http ->
                val (_, playlists) = client.fetchAccountAndPlaylists(
                    http,
                    ExternalAuthCredential.SpotifySession(bearerToken = "stale_tok", spDc = "refresh_cookie"),
                )
                assertEquals(1, playlists.size)
                assertEquals(3, playlists[0].trackCount)
            }
        }
    }

    @Test
    fun rejectsForeignScriptUrlsAndForeignOrOutOfPrefixNextUrls() = runBlocking {
        // 1) Foreign/insecure/credentialed script URLs must be rejected
        val evilScriptHtml = """<script src="https://evil.example/web-player/web-player.abc.js"></script>"""
        assertEquals(null, SpotifyTotp.extractWebPlayerScriptUrl(evilScriptHtml, "https://open.spotify.com"))

        val httpScriptHtml = """<script src="http://open.spotify.com/web-player/web-player.abc.js"></script>"""
        assertEquals(null, SpotifyTotp.extractWebPlayerScriptUrl(httpScriptHtml, "https://open.spotify.com"))

        val userInfoScriptHtml = """<script src="https://u:p@open.spotify.com/web-player/web-player.abc.js"></script>"""
        assertEquals(null, SpotifyTotp.extractWebPlayerScriptUrl(userInfoScriptHtml, "https://open.spotify.com"))

        val validCdnHtml = """<script src="https://open.spotifycdn.com/cdn/build/web-player/web-player.abc.js"></script>"""
        assertEquals(
            "https://open.spotifycdn.com/cdn/build/web-player/web-player.abc.js",
            SpotifyTotp.extractWebPlayerScriptUrl(validCdnHtml, "https://open.spotify.com"),
        )

        // 2) REST pagination must reject foreign host and paths outside restBaseUrl path prefix
        val requestedPaths = ArrayList<String>()
        MockSpotikServer { req, _ ->
            requestedPaths += "${req.method} ${req.path}"
            when {
                req.method == "POST" && req.path == "/pathfinder/v2/query" ->
                    MockResponse(200, """{"errors":[{"message":"PersistedQueryNotFound"}]}""")
                req.method == "GET" && req.path == "/v1/playlists/p_evil/items" ->
                    MockResponse(
                        200,
                        """{"total":2,"next":"https://evil.example/v1/playlists/p_evil/items?offset=1","items":[{"track":{"type":"track","id":"t1","name":"One","duration_ms":1000}}]}""",
                    )
                req.method == "GET" && req.path == "/v1/playlists/p_prefix/items" ->
                    MockResponse(
                        200,
                        """{"total":2,"next":"http://127.0.0.1:${req.headers["host"]?.substringAfter(':') ?: "0"}/other/path?offset=1","items":[{"track":{"type":"track","id":"t2","name":"Two","duration_ms":1000}}]}""",
                    )
                req.method == "GET" && req.path == "/v1/playlists/p_loop/items" ->
                    MockResponse(
                        200,
                        """{"total":2,"next":"http://127.0.0.1:${req.headers["host"]?.substringAfter(':') ?: "0"}/v1/playlists/p_loop/items?limit=100&offset=0","items":[{"track":{"type":"track","id":"t3","name":"Three","duration_ms":1000}}]}""",
                    )
                else -> MockResponse(404, "{}")
            }
        }.use { server ->
            val client = SpotifyImportClient(
                pathfinderUrl = "${server.url}/pathfinder/v2/query",
                restBaseUrl = "${server.url}/v1",
                tokenBaseUrl = server.url,
            )
            HttpClient(OkHttp).use { http ->
                val evilRes = client.fetchPlaylistTracks(
                    http,
                    ExternalAuthCredential.SpotifySession(bearerToken = "bEaReR raw_secret_tok_99"),
                    ExternalPlaylistSummary(id = "p_evil", name = "Evil Next"),
                )
                assertEquals(1, evilRes.tracks.size)
                assertEquals("t1", evilRes.tracks[0].externalId)
                assertEquals("<скрыто>", SpotikLog.redact("raw_secret_tok_99"))

                val prefixRes = client.fetchPlaylistTracks(
                    http,
                    ExternalAuthCredential.SpotifySession(bearerToken = "tok_ok"),
                    ExternalPlaylistSummary(id = "p_prefix", name = "Bad Prefix Next"),
                )
                assertEquals(1, prefixRes.tracks.size)
                assertEquals("t2", prefixRes.tracks[0].externalId)
                assertTrue(requestedPaths.none { it.contains("/other/path") })

                val loopRes = client.fetchPlaylistTracks(
                    http,
                    ExternalAuthCredential.SpotifySession(bearerToken = "tok_ok"),
                    ExternalPlaylistSummary(id = "p_loop", name = "Loop Next"),
                )
                assertEquals(1, loopRes.tracks.size)
                assertEquals("t3", loopRes.tracks[0].externalId)
            }
        }
    }

    @Test
    fun gqlTrackParserSkipsNonTrackUriWithoutTypename() = runBlocking {
        MockSpotikServer { req, _ ->
            if (req.method == "POST" && req.path == "/pathfinder/v2/query") {
                MockResponse(
                    200,
                    """
                    {
                      "data": {
                        "playlistV2": {
                          "__typename": "Playlist",
                          "content": {
                            "totalCount": 3,
                            "items": [
                              {"itemV2": {"data": {"uri": "spotify:episode:ep_no_type", "name": "Episode Without Type"}}},
                              {"itemV2": {"data": {"uri": "spotify:show:sh_no_type", "name": "Show Without Type"}}},
                              {"itemV2": {"data": {"uri": "spotify:track:trk_ok", "name": "Real Track"}}}
                            ]
                          }
                        }
                      }
                    }
                    """.trimIndent(),
                )
            } else {
                MockResponse(404, "{}")
            }
        }.use { server ->
            val client = SpotifyImportClient(
                pathfinderUrl = "${server.url}/pathfinder/v2/query",
                restBaseUrl = "${server.url}/v1",
                tokenBaseUrl = server.url,
            )
            HttpClient(OkHttp).use { http ->
                val res = client.fetchPlaylistTracks(
                    http,
                    ExternalAuthCredential.SpotifySession(bearerToken = "tok_ok"),
                    ExternalPlaylistSummary(id = "mixed", name = "Mixed"),
                )
                assertEquals(1, res.tracks.size)
                assertEquals("trk_ok", res.tracks[0].externalId)
                assertEquals("Real Track", res.tracks[0].title)
            }
        }
    }
}
