package com.varuna.rustify.spotik.core

import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PonifyDiscoverApiTest {

    @Test
    fun fetchFeedParsesAllFourSections() = runBlocking {
        var capturedAuth: String? = null
        var capturedRefresh: String? = null
        MockSpotikServer { req, _ ->
            capturedAuth = req.headers["authorization"]
            capturedRefresh = req.query["refresh"]
            assertEquals("/v1/discover/feed", req.path)
            MockResponse(
                200,
                """
                    {
                      "generated_at": "2027-01-02T12:00:00Z",
                      "provider_status": {"deezer": "ok", "itunes": "ok"},
                      "followed_artists": [
                        {
                          "provider": "deezer",
                          "external_id": "27",
                          "artist_key": "daft punk",
                          "name": "Daft Punk",
                          "picture_url": "https://cdn.example/dp.jpg",
                          "deezer_id": "27",
                          "in_library": true,
                          "is_followed": true
                        }
                      ],
                      "new_releases": [
                        {
                          "provider": "deezer",
                          "external_id": "999",
                          "title": "New Single",
                          "artist": "Daft Punk",
                          "release_date": "2026-12-20",
                          "record_type": "single",
                          "artwork_url": "https://cdn.example/ns.jpg",
                          "track_count": 1,
                          "in_library": false,
                          "in_library_count": 0
                        }
                      ],
                      "missing_albums": [
                        {
                          "provider": "deezer",
                          "external_id": "302127",
                          "title": "Discovery",
                          "artist": "Daft Punk",
                          "track_count": 14,
                          "in_library": false,
                          "in_library_count": 3
                        }
                      ],
                      "similar_artists": [
                        {
                          "provider": "deezer",
                          "external_id": "4050205",
                          "artist_key": "justice",
                          "name": "Justice",
                          "reason_artist": "Daft Punk",
                          "score": 0.92,
                          "top_tracks": [
                            {
                              "provider": "deezer",
                              "external_id": "111",
                              "title": "Genesis",
                              "artists": ["Justice"],
                              "duration_ms": 234000,
                              "in_library": false
                            }
                          ]
                        }
                      ]
                    }
                """.trimIndent(),
            )
        }.use { server ->
            val client = HttpClient(OkHttp)
            try {
                val api = PonifyDiscoverApi(client, server.url, "secret-tok-123", allowInsecureHttp = true)
                val feed = api.fetchFeed(refresh = true)

                assertEquals("Bearer secret-tok-123", capturedAuth)
                assertEquals("1", capturedRefresh)
                assertEquals("ok", feed.providerStatus["deezer"])
                assertEquals(1, feed.followedArtists.size)
                assertEquals("Daft Punk", feed.followedArtists.first().name)
                assertTrue(feed.followedArtists.first().isFollowed)
                assertEquals(1, feed.newReleases.size)
                assertEquals("single", feed.newReleases.first().recordType)
                assertEquals(1, feed.missingAlbums.size)
                assertEquals(3, feed.missingAlbums.first().inLibraryCount)
                assertEquals(14, feed.missingAlbums.first().trackCount)
                assertEquals(1, feed.similarArtists.size)
                assertEquals("Daft Punk", feed.similarArtists.first().reasonArtist)
                assertEquals("Genesis", feed.similarArtists.first().topTracks.first().title)
            } finally {
                client.close()
            }
        }
    }

    @Test
    fun searchAlbumAndArtistEncodeParamsAndParseJson() = runBlocking {
        val seenPaths = mutableListOf<String>()
        MockSpotikServer { req, _ ->
            seenPaths += req.path
            when (req.path) {
                "/v1/discover/search" -> {
                    assertEquals("album", req.query["type"])
                    assertEquals("30", req.query["limit"])
                    MockResponse(
                        200,
                        """{"query":"кино","provider":"deezer","artists":[],"albums":[{"provider":"deezer","external_id":"42","title":"Группа крови","artist":"Кино","track_count":11,"in_library":false,"in_library_count":2}],"tracks":[]}""",
                    )
                }
                "/v1/discover/album/deezer/42" -> MockResponse(
                    200,
                    """{"provider":"deezer","external_id":"42","title":"Группа крови","artist":"Кино","release_date":"1988-01-05","record_type":"album","tracks":[{"provider":"deezer","external_id":"t1","track_no":1,"disc_no":1,"title":"Группа крови","artists":["Кино"],"album":"Группа крови","duration_ms":285000,"isrc":"RUABC1234567","in_library":true,"matched_track_id":"trk_01"}]}""",
                )
                "/v1/discover/artist/itunes/77" -> MockResponse(
                    200,
                    """{"provider":"itunes","external_id":"77","name":"Кино","is_followed":true,"albums":[],"top_tracks":[],"related_artists":[]}""",
                )
                else -> MockResponse(404, """{"error":{"code":"not_found","message":"nope"}}""")
            }
        }.use { server ->
            val client = HttpClient(OkHttp)
            try {
                val api = PonifyDiscoverApi(client, "${server.url}/", "tok-xyz", allowInsecureHttp = true)
                val search = api.search("кино", type = "album", limit = 99)
                assertEquals("Группа крови", search.albums.first().title)
                assertEquals(2, search.albums.first().inLibraryCount)

                val album = api.fetchAlbum("deezer", "42")
                assertEquals("Группа крови", album.title)
                assertEquals(1, album.tracks.size)
                assertEquals("trk_01", album.tracks.first().matchedTrackId)
                assertTrue(album.tracks.first().inLibrary)

                val artist = api.fetchArtist("itunes", "77")
                assertEquals("Кино", artist.name)
                assertTrue(artist.isFollowed)
                assertEquals(3, seenPaths.size)
            } finally {
                client.close()
            }
        }
    }

    @Test
    fun followListAndUnfollowWorkWithEncodedKey() = runBlocking {
        val methods = mutableListOf<String>()
        MockSpotikServer { req, _ ->
            methods += "${req.method} ${req.path}"
            when {
                req.method == "GET" && req.path == "/v1/discover/following" -> MockResponse(
                    200,
                    """{"artists":[{"artist_key":"daft punk","artist_name":"Daft Punk","deezer_id":"27","source":"manual","created_at":"2027-01-01T00:00:00Z"}]}""",
                )
                req.method == "POST" && req.path == "/v1/discover/following" -> {
                    assertTrue(req.bodyText.contains("\"artist_name\":\"Daft Punk\""))
                    assertTrue(req.bodyText.contains("\"deezer_id\":\"27\""))
                    MockResponse(
                        200,
                        """{"artist":{"artist_key":"daft punk","artist_name":"Daft Punk","deezer_id":"27","source":"manual","created_at":"2027-01-01T00:00:00Z"}}""",
                    )
                }
                req.method == "DELETE" && req.path.startsWith("/v1/discover/following/") -> {
                    assertEquals("/v1/discover/following/daft%20punk", req.path)
                    MockResponse(200, """{"ok":true}""")
                }
                else -> MockResponse(404, "{}")
            }
        }.use { server ->
            val client = HttpClient(OkHttp)
            try {
                val api = PonifyDiscoverApi(client, server.url, "tok-follow", allowInsecureHttp = true)
                val list = api.fetchFollowing()
                assertEquals(1, list.size)
                val followed = api.followArtist(artistName = "Daft Punk", deezerId = "27")
                assertEquals("daft punk", followed.artistKey)
                assertTrue(api.unfollowArtist("daft punk"))
                assertEquals(3, methods.size)
            } finally {
                client.close()
            }
        }
    }

    @Test
    fun searchSourcesParsesHttpTorrentAndYoutubeCandidates() = runBlocking {
        MockSpotikServer { req, _ ->
            assertEquals("/v1/sources/search", req.path)
            assertEquals("full", req.query["mode"])
            assertEquals("Daft Punk", req.query["artist"])
            assertEquals("Discovery", req.query["album"])
            assertEquals("320000", req.query["duration_ms"])
            MockResponse(
                200,
                """
                    {
                      "candidates": [
                        {
                          "provider": "archive",
                          "source_type": "http",
                          "quality": "flac",
                          "url": "https://archive.org/download/dp/01.flac",
                          "verified": true
                        },
                        {
                          "provider": "apibay",
                          "source_type": "torrent",
                          "quality": "flac",
                          "infohash": "ABCDEF0123456789",
                          "magnet_uri": "magnet:?xt=urn:btih:ABCDEF0123456789",
                          "seeders": 12,
                          "size_bytes": 450000000,
                          "verified": false
                        },
                        {
                          "provider": "youtube",
                          "source_type": "youtube",
                          "quality": "opus",
                          "query": "Daft Punk - One More Time",
                          "verified": false
                        }
                      ]
                    }
                """.trimIndent(),
            )
        }.use { server ->
            val client = HttpClient(OkHttp)
            try {
                val api = PonifyDiscoverApi(client, server.url, "tok-src", allowInsecureHttp = true)
                val cs = api.searchSources(
                    artist = "Daft Punk",
                    album = "Discovery",
                    title = "One More Time",
                    durationMs = 320_000L,
                    mode = "full",
                )
                assertEquals(3, cs.size)
                assertEquals("http", cs[0].sourceType)
                assertTrue(cs[0].verified)
                assertEquals("torrent", cs[1].sourceType)
                assertEquals(12, cs[1].seeders)
                assertEquals("youtube", cs[2].sourceType)
                assertFalse(cs[2].verified)
            } finally {
                client.close()
            }
        }
    }

    @Test
    fun handles401And429And502AndRedactsSecret() = runBlocking {
        val secret = "super-secret-device-token-987654"
        val cases = listOf(
            Triple(401, """{"error":{"code":"unauthorized","message":"bad token $secret"}}""", emptyMap<String, String>()),
            Triple(429, """{"error":{"code":"rate_limited","message":"slow down"}}""", mapOf("Retry-After" to "15")),
            Triple(502, """{"error":{"code":"upstream_unavailable","message":"all providers down"}}""", emptyMap()),
        )
        for ((expectedStatus, body, headers) in cases) {
            MockSpotikServer { _, _ ->
                MockResponse(expectedStatus, body, headers = headers)
            }.use { server ->
                val client = HttpClient(OkHttp)
                try {
                    val api = PonifyDiscoverApi(client, server.url, secret, allowInsecureHttp = true)
                    val err = assertFailsWith<SpotikApiException> { api.fetchFeed() }
                    assertEquals(expectedStatus, err.status)
                    assertFalse(err.message.orEmpty().contains(secret), "token must be redacted from error message")
                    if (expectedStatus == 429) {
                        assertEquals(15L, err.retryAfterSeconds)
                    }
                } finally {
                    client.close()
                }
            }
        }
    }

    @Test
    fun rejectsInsecureHttpWhenDisallowed() {
        val client = HttpClient(OkHttp)
        try {
            assertFailsWith<IllegalArgumentException> {
                PonifyDiscoverApi(client, "http://example.com", "tok")
            }
        } finally {
            client.close()
        }
    }

    @Test
    fun sourcePlannerPrefersVerifiedFlacAndFallsBackToYoutube() {
        val candidates = listOf(
            SourceCandidateDto(
                provider = "archive",
                sourceType = "http",
                quality = "flac",
                url = "https://archive.org/download/dp/01%20-%20One%20More%20Time.flac",
                verified = true,
            ),
            SourceCandidateDto(
                provider = "apibay",
                sourceType = "torrent",
                quality = "flac",
                infohash = "DEADBEEF",
                magnetUri = "magnet:?xt=urn:btih:DEADBEEF",
                seeders = 5,
            ),
            SourceCandidateDto(
                provider = "youtube",
                sourceType = "youtube",
                quality = "opus",
                query = "Daft Punk - One More Time",
            ),
        )
        val withFlac = DiscoverSourcesPlanner.selectSources("Daft Punk", "One More Time", candidates)
        assertEquals("http", withFlac.primary["source_type"]?.toString()?.trim('"'))
        assertEquals("archive", withFlac.primary["provider"]?.toString()?.trim('"'))
        assertEquals(2, withFlac.alts.size)

        val mismatchedTrack = DiscoverSourcesPlanner.selectSources(
            artist = "Daft Punk",
            title = "Aerodynamic",
            candidates = candidates,
            albumLevel = true,
        )
        assertEquals("youtube", mismatchedTrack.primary["source_type"]?.toString()?.trim('"'))
        assertEquals("Daft Punk - Aerodynamic", mismatchedTrack.primary["query"]?.toString()?.trim('"'))
        assertTrue(mismatchedTrack.alts.any { it["provider"]?.toString()?.trim('"') == "archive" })

        val numberedOnlyFlac = listOf(
            SourceCandidateDto(
                provider = "archive",
                sourceType = "http",
                quality = "flac",
                url = "https://archive.org/download/dp/01.flac",
                verified = true,
            ),
        )
        val noTitleMatch = DiscoverSourcesPlanner.selectSources(
            artist = "Daft Punk",
            title = "Aerodynamic",
            candidates = numberedOnlyFlac,
            albumLevel = true,
        )
        assertEquals("youtube", noTitleMatch.primary["source_type"]?.toString()?.trim('"'))
        assertEquals(1, noTitleMatch.alts.size)

        val fileListMatch = listOf(
            SourceCandidateDto(
                provider = "archive",
                sourceType = "http",
                quality = "flac",
                url = "https://archive.org/download/dp/stream.flac",
                files = listOf("02 - Aerodynamic.flac"),
                verified = true,
            ),
        )
        val matchedViaFiles = DiscoverSourcesPlanner.selectSources(
            artist = "Daft Punk",
            title = "Aerodynamic",
            candidates = fileListMatch,
            albumLevel = true,
        )
        assertEquals("http", matchedViaFiles.primary["source_type"]?.toString()?.trim('"'))

        val withoutFlac = DiscoverSourcesPlanner.selectSources(
            "Daft Punk",
            "One More Time",
            candidates.filter { it.sourceType != "http" },
        )
        assertEquals("youtube", withoutFlac.primary["source_type"]?.toString()?.trim('"'))
        assertEquals("Daft Punk - One More Time", withoutFlac.primary["query"]?.toString()?.trim('"'))
        assertEquals(1, withoutFlac.alts.size)

        val op = DiscoverSourcesPlanner.buildTrackAddOp(
            trackId = "trk_01HTEST000000000000000000",
            deviceId = "dev_1",
            ts = "2027-01-02T12:00:00.000Z-0001-dev_1",
            nowIso = "2027-01-02T12:00:00.000Z",
            title = "One More Time",
            artists = listOf("Daft Punk"),
            album = "Discovery",
            releaseDate = "2001-03-12",
            trackNo = 1,
            discNo = 1,
            durationMs = 320_000L,
            isrc = "GBDUW0000053",
            artworkUrl = "https://cdn.example/cover.jpg",
            sources = withFlac,
        )
        assertTrue(op.set.containsKey("add"))
        val addObj = op.set["add"] as JsonObject
        assertEquals("Discovery", addObj["album"]?.toString()?.trim('"'))
        assertEquals("2001-03-12", addObj["release_date"]?.toString()?.trim('"'))
        assertEquals("1", addObj["track_no"]?.toString())
        assertEquals("1", addObj["disc_no"]?.toString())
        assertEquals("GBDUW0000053", addObj["isrc"]?.toString()?.trim('"'))
        assertFalse(SpotikValidation.hasSecretKey(op.set))
    }
}
