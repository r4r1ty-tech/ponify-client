package com.varuna.rustify.spotik.core

import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.nio.file.Files
import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SyncApiL3Test {
    private fun newClient(): HttpClient = newSpotikHttpClient()

    private val fixedNow = 1_798_545_600_123L // 2026-12-29T12:00:00.123Z
    private val tsBase = "2026-12-29T12:00:00.000Z"

    @Test
    fun canonicalJsonMatchesGoEscapingAndUtf8Ordering() {
        val obj = SpotikJson.parseToJsonElement("""{"z":1,"ä":"x","a":"<&>","line":"\u2028\u2029"}""")
        assertEquals("""{"a":"\u003c\u0026\u003e","line":"\u2028\u2029","z":1,"ä":"x"}""", CanonicalJson.compact(obj))
        val recipes = listOf(
            buildJsonObject { put("type", "youtube"); put("video_id", "v1") },
            buildJsonObject { put("type", "http"); put("url", "https://example.invalid/f.flac") },
            buildJsonObject { put("type", "youtube"); put("video_id", "v1") },
        )
        val sorted = CanonicalJson.canonicalRecipeList(recipes)
        assertEquals(2, sorted.size)
        assertEquals("http", sorted[0]["type"]!!.jsonPrimitive.content)
        assertEquals("youtube", sorted[1]["type"]!!.jsonPrimitive.content)
        assertTrue(CanonicalJson.compareUtf8("a", "z") < 0)
    }

    @Test
    fun explicitNullsAreOmittedOnModelsButPreservedInRawUpdateSets() {
        val ac = AlbumCompletion("Album", null, true, 1, listOf("trk_X"))
        val encoded = SpotikJson.encodeToString(AlbumCompletion.serializer(), ac)
        assertFalse("album_artist" in encoded, "explicitNulls=false omits null model fields: $encoded")
        val update = Sets.update(buildJsonObject {
            put("album_completion", JsonNull)
            put("top_rank", JsonNull)
            put("album_artist", JsonNull)
        })
        val raw = SpotikJson.encodeToString(JsonObject.serializer(), update)
        assertTrue("\"album_completion\":null" in raw, raw)
        assertTrue("\"top_rank\":null" in raw, raw)
        assertTrue("\"album_artist\":null" in raw, raw)
        // Unknown fields in server responses are ignored (v1/v2 compatibility).
        val health = SpotikJson.decodeFromString(HealthResponse.serializer(), """{"status":"ok","version":"0.2.0","max_seq":5,"protocol":2,"features":["album_completion"],"future_field":true}""")
        assertEquals(2, health.protocolVersion)
        assertTrue("album_completion" in health.features)
        val v1 = SpotikJson.decodeFromString(HealthResponse.serializer(), """{"status":"ok","version":"0.1.0","max_seq":5}""")
        assertEquals(1, v1.protocolVersion)
        val track = SpotikJson.decodeFromString(Track.serializer(), """{"id":"trk_X","title":"T","unknown_future":{"a":1}}""")
        assertEquals("T", track.title)
        assertEquals(false, track.deleted)
        // Validation helpers.
        assertEquals("USABC1234567", SpotikValidation.normalizeIsrc(" usabc1234567 "))
        assertNull(SpotikValidation.normalizeIsrc("bad"))
        assertTrue(SpotikValidation.isValidOpId("op-a_1:x.y"))
        assertFailsWith<IllegalArgumentException> { SpotikValidation.validateRelPath("../evil.flac") }
        assertFailsWith<IllegalArgumentException> { SpotikValidation.validateRelPath("/abs.flac") }
        assertFailsWith<IllegalArgumentException> { SpotikValidation.validateRelPath("a//b.flac") }
        assertEquals("a/b.flac", SpotikValidation.validateRelPath("a/b.flac"))
        assertTrue(SpotikValidation.hasSecretKey(SpotikJson.parseToJsonElement("""{"source":{"type":"http","Cookie":"x"}}""")))
        val v2Set = buildJsonObject {
            put("add", buildJsonObject {
                put("title", "T")
                put("album_completion", JsonObject(mapOf("album" to JsonPrimitive("A"))))
            })
        }
        val stripped = SpotikValidation.stripV2Fields(v2Set, 1)
        assertFalse("album_completion" in stripped["add"]!!.jsonObject)
        assertTrue("album_completion" in SpotikValidation.stripV2Fields(v2Set, 2)["add"]!!.jsonObject)
    }

    @Test
    fun validateBaseUrlRejectsUserinfoAndOnlyAllowsExactLoopbackHttp() {
        val rejectedWithoutOptIn = listOf(
            "http://127.0.0.1@evil.example",
            "http://localhost:80@evil.example",
            "http://[::1]@evil.example",
            "http://127.0.0.1:8080@evil.example/",
            "http://localhost:8080@evil.example/?x=1",
            "https://user:super-secret-pass@example.com",
            "https://example.com@evil.example",
            "http://127.0.0.1.evil.example",
            "http://localhost.evil.example",
            "http://evil.example/?next=http://localhost:80",
            "http://example.com",
            "http://[2001:db8::1]",
            "ftp://example.com",
            "http:///no-host",
            " http://localhost:8080",
            "localhost:8080",
        )
        for (raw in rejectedWithoutOptIn) {
            val err = assertFailsWith<IllegalArgumentException>(raw) { SpotikApi.validateBaseUrl(raw, false) }
            assertFalse("super-secret-pass" in err.message.orEmpty(), "URL error must not leak credentials")
            assertFalse("@evil.example" in err.message.orEmpty(), "URL error must not echo authority: ${err.message}")
        }
        // Explicit opt-in allows non-local plain http, but never userinfo or non-http(s) schemes.
        SpotikApi.validateBaseUrl("http://example.com", true)
        SpotikApi.validateBaseUrl("http://203.0.113.10:8080", true)
        for (raw in rejectedWithoutOptIn.filter { '@' in it || it.startsWith("ftp://") || it.startsWith(" http") || !it.contains("://") }) {
            assertFailsWith<IllegalArgumentException>(raw) { SpotikApi.validateBaseUrl(raw, true) }
        }
        // Exact loopback hosts (including bracketed IPv6) keep working without opt-in.
        SpotikApi.validateBaseUrl("http://localhost:8080", false)
        SpotikApi.validateBaseUrl("http://127.0.0.1:8080", false)
        SpotikApi.validateBaseUrl("http://[::1]:8080", false)
        SpotikApi.validateBaseUrl("http://[::1]", false)
        SpotikApi.validateBaseUrl("https://[2001:db8::1]:8443/api", false)
        SpotikApi.validateBaseUrl("https://player.r4r1ty.fun", false)
        // The constructor enforces the same validation (no bypass through base URL).
        val client = newClient()
        try {
            assertFailsWith<IllegalArgumentException> { SpotikApi(client, "http://127.0.0.1@evil.example", { "tok" }) }
        } finally {
            client.close()
        }
    }

    @Test
    fun snapshotAndOpsRejectInvalidTrackAndOpIdsFromServer() {
        val badTrack = Track(id = "trk_../escape", title = "Bad", updatedAt = tsBase, updatedBy = "srv")
        val badSnapshot = SpotikStorageJson.encodeToString(Snapshot.serializer(), Snapshot(seq = 1, tracks = listOf(badTrack)))
        val badOp = StoredOp(
            seq = 1, opId = "op-1", deviceId = "dev", trackId = "trk_../escape", ts = tsBase,
            set = Sets.update(buildJsonObject { put("title", "Bad") }),
        )
        val badPage = SpotikStorageJson.encodeToString(OpsPage.serializer(), OpsPage(listOf(badOp), 1, false))
        val badOpId = badOp.copy(opId = "../op").let { SpotikStorageJson.encodeToString(OpsPage.serializer(), OpsPage(listOf(it), 1, false)) }
        MockSpotikServer { req, _ ->
            when (req.path) {
                "/v1/snapshot" -> MockResponse(200, badSnapshot)
                "/v1/ops" -> {
                    if (req.query["since"] == "1") MockResponse(200, badOpId) else MockResponse(200, badPage)
                }
                else -> MockResponse(404, """{"error":{"code":"not_found","message":"x"}}""")
            }
        }.use { server ->
            val client = newClient()
            try {
                val api = SpotikApi(client, server.url, { "tok" }, maxAttempts = 1, sleep = { })
                val snapErr = assertFailsWith<SpotikApiException> { runBlocking { api.snapshot() } }
                assertEquals(422, snapErr.status)
                assertEquals("invalid_response", snapErr.code)
                val opsErr = assertFailsWith<SpotikApiException> { runBlocking { api.ops(0) } }
                assertEquals(422, opsErr.status)
                val opIdErr = assertFailsWith<SpotikApiException> { runBlocking { api.ops(1) } }
                assertEquals(422, opIdErr.status)
            } finally {
                client.close()
            }
        }
    }

    @Test
    fun reducerRejectsInvalidTrackIdsInSnapshotAndOps() {
        val badTrack = Track(id = "trk_../escape", title = "Bad", updatedAt = tsBase, updatedBy = "srv")
        assertFailsWith<IllegalArgumentException> {
            ReducerState.fromSnapshot(Snapshot(seq = 1, tracks = listOf(badTrack)))
        }
        val valid = Track(id = "trk_VALID00000001", title = "Ok", updatedAt = tsBase, updatedBy = "srv")
        assertFailsWith<IllegalArgumentException> {
            ReducerState.fromSnapshot(Snapshot(seq = 1, tracks = listOf(valid)), listOf(FieldClock("trk_../x", "title", tsBase, "d", "o")))
        }
        val badOp = StoredOp(1, "op-1", "dev", "trk_../escape", tsBase, Sets.add(buildJsonObject { put("title", "Bad") }))
        assertFailsWith<IllegalArgumentException> { ReducerState().apply(badOp) }
        val badOpId = StoredOp(1, "../op", "dev", "trk_VALID00000001", tsBase, Sets.add(buildJsonObject { put("title", "Bad") }))
        assertFailsWith<IllegalArgumentException> { ReducerState().apply(badOpId) }
    }

    @Test
    fun retryPolicyHandles429Date5xxNetworkAndNoRetryOn401() {
        val dateMs = Instant.parse("1994-11-06T08:49:37Z").toEpochMilli()
        assertEquals(6L, SpotikApi.parseRetryAfter("Sun, 06 Nov 1994 08:49:37 GMT", dateMs - 5500))
        assertEquals(1L, SpotikApi.parseRetryAfter("Sun, 06 Nov 1994 08:49:37 GMT", dateMs))
        assertEquals(7L, SpotikApi.parseRetryAfter("7", fixedNow))
        assertEquals(1L, SpotikApi.parseRetryAfter("0", fixedNow))
        assertEquals(1L, SpotikApi.parseRetryAfter("garbage", fixedNow))
        assertEquals(10_000L, SpotikApi.CONNECT_TIMEOUT_MS)
        assertEquals(30_000L, SpotikApi.READ_TIMEOUT_MS)
        assertEquals(30_000L, SpotikApi.WRITE_TIMEOUT_MS)

        SpotikApi.validateBaseUrl("https://player.r4r1ty.fun", false)
        SpotikApi.validateBaseUrl("http://127.0.0.1:8080", false)
        SpotikApi.validateBaseUrl("http://localhost:8080", false)
        assertFailsWith<IllegalArgumentException> { SpotikApi.validateBaseUrl("http://example.com", false) }
        SpotikApi.validateBaseUrl("http://example.com", true)
        assertFailsWith<IllegalArgumentException> { SpotikApi.validateBaseUrl("ftp://example.com", false) }

        var healthCalls = 0
        val sleeps = ArrayList<Long>()
        val retries = ArrayList<Pair<Int, Long>>()
        MockSpotikServer { req, _ ->
            when (req.path) {
                "/healthz" -> {
                    healthCalls += 1
                    if (healthCalls == 1) MockResponse(429, """{"error":{"code":"rate_limited","message":"slow"}}""", mapOf("Retry-After" to "3"))
                    else if (healthCalls == 2) MockResponse(503, """{"error":{"code":"internal_error","message":"busy"}}""")
                    else MockResponse(200, """{"status":"ok","version":"0.2.0","max_seq":1,"protocol":2,"features":["album_completion"]}""")
                }
                else -> MockResponse(404, """{"error":{"code":"not_found","message":"x"}}""")
            }
        }.use { server ->
            val client = newClient()
            try {
                val api = SpotikApi(
                    client, server.url, { "tok" }, maxAttempts = 4,
                    onRetry = { attempt, ra -> retries += attempt to ra },
                    sleep = { sleeps += it },
                    jitter = { 0L },
                    nowMs = { fixedNow },
                )
                val health = runBlocking { api.healthz() }
                assertEquals(2, health.protocolVersion)
                assertEquals(3, server.requests.size)
                assertTrue(sleeps[0] >= 3000L, "must respect Retry-After 3s, got ${sleeps[0]}")
                assertEquals(listOf(1 to 3L, 2 to 1L), retries)
                assertEquals(3, server.requests.count { it.path == "/healthz" })
                assertTrue(server.requests.all { it.headers["authorization"] == null })
            } finally {
                client.close()
            }
        }

        // HTTP-date Retry-After with injected clock.
        MockSpotikServer { req, n ->
            if (n == 1) MockResponse(429, """{"error":{"code":"rate_limited","message":"slow"}}""", mapOf("Retry-After" to "Tue, 29 Dec 2026 12:00:04 GMT"))
            else MockResponse(200, """{"status":"ok","version":"0.2.0","max_seq":1,"protocol":2}""")
        }.use { server ->
            val client = newClient()
            try {
                val sleeps = ArrayList<Long>()
                val api = SpotikApi(
                    client, server.url, { "tok" }, maxAttempts = 2,
                    sleep = { sleeps += it }, jitter = { 0L },
                    nowMs = { Instant.parse("2026-12-29T12:00:00Z").toEpochMilli() },
                )
                runBlocking { api.healthz() }
                assertTrue(sleeps.single() >= 4000L && sleeps.single() <= 4200L, "sleep=${sleeps.single()}")
            } finally {
                client.close()
            }
        }

        // 401/403 must not be retried.
        for (status in listOf(401, 403)) {
            MockSpotikServer { _, _ -> MockResponse(status, """{"error":{"code":"unauthorized","message":"no"}}""") }.use { server ->
                val client = newClient()
                try {
                    var slept = 0
                    val api = SpotikApi(client, server.url, { "bad" }, maxAttempts = 4, sleep = { slept += 1 }, jitter = { 0L })
                    val err = assertFailsWith<SpotikApiException> { runBlocking { api.ops(since = 0, limit = 1) } }
                    assertEquals(status, err.status)
                    assertEquals(1, server.requests.size, "401/403 must not retry")
                    assertEquals(0, slept)
                } finally {
                    client.close()
                }
            }
        }

        // Network errors use exponential backoff and end with status 0/code network.
        val client = newClient()
        try {
            val waits = ArrayList<Long>()
            val api = SpotikApi(
                client, "http://127.0.0.1:1", { "tok" }, maxAttempts = 3,
                sleep = { waits += it }, jitter = { 0L },
            )
            val err = assertFailsWith<SpotikApiException> { runBlocking { api.healthz() } }
            assertEquals(0, err.status)
            assertEquals("network", err.code)
            assertEquals(listOf(250L, 500L), waits)
        } finally {
            client.close()
        }
    }

    private fun sampleOps(): List<StoredOp> {
        val t1 = "trk_SYNC00000001"
        val t2 = "trk_SYNC00000002"
        return listOf(
            StoredOp(1, "op-1", "dev-a", t1, "2026-12-29T12:00:01.000Z", Sets.add(buildJsonObject {
                put("title", "Old Title"); put("artists", JsonArray(listOf(JsonPrimitive("Artist"))))
                put("album", "Album"); put("isrc", "SYNC00000001"); put("path", "a/one.flac")
                put("duration_ms", 1000); put("contexts", JsonArray(listOf(JsonPrimitive("liked"))))
            })),
            StoredOp(2, "op-2", "dev-b", t1, "2026-12-29T12:00:02.000Z", Sets.update(buildJsonObject { put("title", "New Title") })),
            StoredOp(3, "op-3", "dev-a", t2, "2026-12-29T12:00:03.000Z", Sets.add(buildJsonObject {
                put("title", "Gone"); put("artists", JsonArray(listOf(JsonPrimitive("Other"))))
                put("isrc", "SYNC00000002"); put("path", "b/two.flac")
            })),
            StoredOp(4, "op-4", "dev-b", t2, "2026-12-29T12:00:04.000Z", Sets.delete()),
        )
    }

    private inner class FakeStateServer(val initialOps: MutableList<StoredOp>, val protocol: Int = 2) : AutoCloseable {
        @Volatile var mismatchSnapshot = false
        @Volatile var opsErrorStatus: Int? = null
        @Volatile var pageLimitOverride: Int? = null
        @Volatile var replayRequests = 0
        private val server = MockSpotikServer { req, _ ->
            when {
                req.path == "/healthz" -> MockResponse(200, SpotikStorageJson.encodeToString(
                    HealthResponse.serializer(),
                    HealthResponse("ok", if (protocol == 2) "0.2.0" else "0.1.0", initialOps.size.toLong(), if (protocol == 2) 2 else null, if (protocol == 2) listOf("album_completion") else emptyList()),
                ))
                req.path == "/v1/time" -> MockResponse(200, SpotikStorageJson.encodeToString(TimeResponse.serializer(), TimeResponse(Hlc.format(fixedNow), fixedNow)))
                req.path == "/v1/snapshot" -> {
                    if (req.query["include_deleted"] != "1") {
                        MockResponse(400, """{"error":{"code":"invalid_query","message":"include_deleted required"}}""")
                    } else {
                        val snap = Reducer.reduce(initialOps.toList())
                        val body = if (mismatchSnapshot) {
                            val broken = snap.copy(tracks = snap.tracks.map { if (it.id == "trk_SYNC00000001") it.copy(title = "CORRUPTED") else it })
                            SpotikStorageJson.encodeToString(Snapshot.serializer(), broken)
                        } else SpotikStorageJson.encodeToString(Snapshot.serializer(), snap)
                        MockResponse(200, body)
                    }
                }
                req.path == "/v1/ops" && req.method == "GET" -> {
                    if (req.query["since"] == "0") replayRequests += 1
                    val err = opsErrorStatus
                    if (err != null) {
                        MockResponse(err, """{"error":{"code":"internal_error","message":"ops down"}}""")
                    } else {
                        val since = req.query["since"]!!.toLong()
                        val limit = (pageLimitOverride ?: req.query["limit"]!!.toInt()).coerceIn(1, 500)
                        val matching = initialOps.filter { it.seq > since }.sortedBy { it.seq }
                        val pageOps = matching.take(limit)
                        val next = pageOps.lastOrNull()?.seq ?: since
                        val hasMore = matching.size > pageOps.size
                        val body = SpotikStorageJson.encodeToString(OpsPage.serializer(), OpsPage(pageOps, next, hasMore))
                        MockResponse(200, body)
                    }
                }
                req.path == "/v1/ops" && req.method == "POST" -> {
                    val ops = SpotikJson.parseToJsonElement(req.bodyText).jsonObject["ops"]!!.jsonArray
                    val ids = ops.map { it.jsonObject["op_id"]!!.jsonPrimitive.content }
                    MockResponse(200, SpotikStorageJson.encodeToString(PostOpsResponse.serializer(), PostOpsResponse(ids, emptyList(), initialOps.size.toLong())))
                }
                else -> MockResponse(404, """{"error":{"code":"not_found","message":"x"}}""")
            }
        }
        val url get() = server.url
        val requests get() = server.requests
        override fun close() = server.close()
    }

    @Test
    fun firstSyncReplaysExactClocksAndIncrementalPullAppliesOps() {
        val ops = sampleOps().toMutableList()
        val server = FakeStateServer(ops)
        val dir = Files.createTempDirectory("ponify-sync-first")
        val db = dir.resolve("ponify.sqlite")
        val client = newClient()
        try {
            val api = SpotikApi(client, server.url, { "tok" }, maxAttempts = 1, sleep = { })
            SqliteSpotikStore(db).use { store ->
                val clock = HlcClock { fixedNow }
                val engine = SpotikSyncEngine(api, store, "linux-a", { fixedNow }, clock)
                runBlocking {
                    val (health, time) = engine.handshake()
                    assertEquals(2, health.protocolVersion)
                    assertEquals(Hlc.format(fixedNow), time.time)
                    val first = engine.ensureFirstSync(health.protocolVersion)
                    assertNotNull(first)
                    assertEquals(2, first.snapshotTracks)
                    assertEquals(1, first.tombstones)
                    assertEquals("replayed", first.clockSource)
                    assertTrue(first.clocksExact)
                    assertEquals(4, first.replayOps)
                    assertTrue(first.warnings.isEmpty(), "warnings=${first.warnings}")
                    assertNull(engine.ensureFirstSync(health.protocolVersion))
                }
                // Order: healthz, time, snapshot?include_deleted=1, then replay ops since=0.
                val paths = server.requests.map { it.method + " " + it.path }
                assertEquals(listOf("GET /healthz", "GET /v1/time", "GET /v1/snapshot", "GET /v1/ops"), paths)
                assertEquals("1", server.requests[2].query["include_deleted"])
                assertEquals("0", server.requests[3].query["since"])
                assertEquals(4L, store.cursor)
                assertTrue(store.initialized)
                val tracks = store.loadTracks().associateBy { it.id }
                assertEquals("New Title", tracks.getValue("trk_SYNC00000001").title)
                assertTrue(tracks.getValue("trk_SYNC00000002").deleted)
                assertEquals("dev-b", tracks.getValue("trk_SYNC00000002").updatedBy)
                val clocks = store.fieldClocks().associateBy { it.trackId to it.field }
                assertEquals(FieldClock("trk_SYNC00000001", "title", "2026-12-29T12:00:02.000Z", "dev-b", "op-2"), clocks.getValue("trk_SYNC00000001" to "title"))
                assertEquals(FieldClock("trk_SYNC00000001", "album", "2026-12-29T12:00:01.000Z", "dev-a", "op-1"), clocks.getValue("trk_SYNC00000001" to "album"))
                assertEquals(FieldClock("trk_SYNC00000002", "deleted", "2026-12-29T12:00:04.000Z", "dev-b", "op-4"), clocks.getValue("trk_SYNC00000002" to "deleted"))

                // Incremental pull: new album update + restore.
                ops += StoredOp(5, "op-5", "dev-c", "trk_SYNC00000001", "2026-12-29T12:00:05.000Z", Sets.update(buildJsonObject { put("album", "New Album") }))
                ops += StoredOp(6, "op-6", "dev-c", "trk_SYNC00000002", "2026-12-29T12:00:06.000Z", Sets.restore())
                val pulled = runBlocking { engine.pull() }
                assertEquals(2, pulled.pulledOps)
                assertEquals(6L, pulled.cursor)
                assertEquals(6L, store.cursor)
                val after = store.loadTracks().associateBy { it.id }
                assertEquals("New Album", after.getValue("trk_SYNC00000001").album)
                assertEquals("New Title", after.getValue("trk_SYNC00000001").title)
                assertFalse(after.getValue("trk_SYNC00000002").deleted)
                val clocks2 = store.fieldClocks().associateBy { it.trackId to it.field }
                assertEquals(FieldClock("trk_SYNC00000001", "album", "2026-12-29T12:00:05.000Z", "dev-c", "op-5"), clocks2.getValue("trk_SYNC00000001" to "album"))
                assertEquals(FieldClock("trk_SYNC00000001", "title", "2026-12-29T12:00:02.000Z", "dev-b", "op-2"), clocks2.getValue("trk_SYNC00000001" to "title"))
                assertEquals(FieldClock("trk_SYNC00000002", "deleted", "2026-12-29T12:00:06.000Z", "dev-c", "op-6"), clocks2.getValue("trk_SYNC00000002" to "deleted"))
            }
        } finally {
            client.close()
            server.close()
        }
    }

    @Test
    fun replayMismatchErrorAndLimitsFallBackToSeededClocksWithWarning() {
        val ops = sampleOps().toMutableList()
        val dir = Files.createTempDirectory("ponify-sync-fallback")
        val client = newClient()
        try {
            // Mismatch -> seeded fallback.
            FakeStateServer(ops.toMutableList()).use { server ->
                server.mismatchSnapshot = true
                val api = SpotikApi(client, server.url, { "tok" }, maxAttempts = 1, sleep = { })
                SqliteSpotikStore(dir.resolve("a.sqlite")).use { store ->
                    val engine = SpotikSyncEngine(api, store, "linux-a", { fixedNow }, HlcClock { fixedNow }, onWarn = { })
                    val first = runBlocking { engine.handshake(); engine.ensureFirstSync(2) }
                    assertNotNull(first)
                    assertEquals("seeded", first.clockSource)
                    assertFalse(first.clocksExact)
                    assertTrue(first.warnings.any { "clock_replay_fallback" in it })
                    val titleClock = store.fieldClocks().first { it.trackId == "trk_SYNC00000001" && it.field == "title" }
                    val track = store.loadTracks().first { it.id == "trk_SYNC00000001" }
                    assertEquals(track.updatedAt, titleClock.ts)
                    assertEquals(track.updatedBy, titleClock.deviceId)
                    assertEquals("", titleClock.opId)
                    assertEquals(4L, store.cursor)
                }
            }
            // Ops error -> seeded fallback, never aborts first sync.
            FakeStateServer(ops.toMutableList()).use { server ->
                server.opsErrorStatus = 500
                val api = SpotikApi(client, server.url, { "tok" }, maxAttempts = 1, sleep = { })
                SqliteSpotikStore(dir.resolve("b.sqlite")).use { store ->
                    val warnings = ArrayList<String>()
                    val engine = SpotikSyncEngine(api, store, "linux-a", { fixedNow }, HlcClock { fixedNow }, onWarn = { warnings += it })
                    val first = runBlocking { engine.handshake(); engine.ensureFirstSync(2) }
                    assertEquals("seeded", first!!.clockSource)
                    assertTrue(warnings.any { "clock_replay_fallback" in it })
                    assertEquals(4L, store.cursor)
                    assertEquals(2, store.loadTracks().size)
                }
            }
            // Replay page/op limit -> fallback.
            FakeStateServer(ops.toMutableList()).use { server ->
                val api = SpotikApi(client, server.url, { "tok" }, maxAttempts = 1, sleep = { })
                SqliteSpotikStore(dir.resolve("c.sqlite")).use { store ->
                    val engine = SpotikSyncEngine(api, store, "linux-a", { fixedNow }, HlcClock { fixedNow }, maxReplayPages = 1, maxReplayOps = 1)
                    val first = runBlocking { engine.handshake(); engine.ensureFirstSync(2) }
                    assertEquals("seeded", first!!.clockSource)
                    assertTrue(first.warnings.any { "clock_replay_fallback" in it })
                }
            }
        } finally {
            client.close()
        }
    }

    @Test
    fun outboxPusherSplitsBySizeCountErrorsQuarantinesAndStripsV2ForV1() {
        fun op(i: Int, extra: JsonObject = buildJsonObject { }): PushOp {
            val fields = buildJsonObject {
                put("title", "Track $i")
                for ((k, v) in extra) put(k, v)
            }
            return PushOp("op-$i", "trk_T$i", Hlc.format(fixedNow + i), Sets.add(fields))
        }
        val client = newClient()
        try {
            // 1200 small ops -> 500+500+200.
            MockSpotikServer { req, _ ->
                val ops = SpotikJson.parseToJsonElement(req.bodyText).jsonObject["ops"]!!.jsonArray
                val ids = ops.map { it.jsonObject["op_id"]!!.jsonPrimitive.content }
                MockResponse(200, SpotikStorageJson.encodeToString(PostOpsResponse.serializer(), PostOpsResponse(ids, emptyList(), ops.size.toLong())))
            }.use { server ->
                val api = SpotikApi(client, server.url, { "tok" }, maxAttempts = 1, sleep = { })
                val acked = ArrayList<String>()
                val summary = runBlocking {
                    OutboxPusher(api).push((1..1200).map { op(it) }, 2, onAcked = { acked += it }, onQuarantined = { _, _ -> })
                }
                assertEquals(1200, summary.accepted)
                assertEquals(3, summary.batches)
                assertEquals(1200, acked.size)
                assertTrue(server.requests.all { req ->
                    val n = SpotikJson.parseToJsonElement(req.bodyText).jsonObject["ops"]!!.jsonArray.size
                    n <= 500 && req.body.size <= SpotikApi.MAX_BODY_BYTES
                })
                assertEquals(listOf(500, 500, 200), server.requests.map { SpotikJson.parseToJsonElement(it.bodyText).jsonObject["ops"]!!.jsonArray.size })
            }

            // 413 + too_many_ops split batches.
            for ((status, code) in listOf(413 to "payload_too_large", 400 to "too_many_ops")) {
                MockSpotikServer { req, _ ->
                    val ops = SpotikJson.parseToJsonElement(req.bodyText).jsonObject["ops"]!!.jsonArray
                    if (ops.size > 2) {
                        MockResponse(status, """{"error":{"code":"$code","message":"too big"}}""")
                    } else {
                        val ids = ops.map { it.jsonObject["op_id"]!!.jsonPrimitive.content }
                        MockResponse(200, SpotikStorageJson.encodeToString(PostOpsResponse.serializer(), PostOpsResponse(ids, emptyList(), 1)))
                    }
                }.use { server ->
                    val api = SpotikApi(client, server.url, { "tok" }, maxAttempts = 1, sleep = { })
                    val acked = ArrayList<String>()
                    val quarantined = ArrayList<PushOp>()
                    val summary = runBlocking {
                        OutboxPusher(api).push((1..5).map { op(it) }, 2, onAcked = { acked += it }, onQuarantined = { o, _ -> quarantined += o })
                    }
                    assertEquals(5, summary.accepted, "status=$status")
                    assertEquals(5, acked.size)
                    assertTrue(quarantined.isEmpty())
                    assertTrue(server.requests.size > 1)
                }
            }

            // One invalid op is quarantined; other ops still delivered.
            MockSpotikServer { req, _ ->
                val ops = SpotikJson.parseToJsonElement(req.bodyText).jsonObject["ops"]!!.jsonArray
                val ids = ops.map { it.jsonObject["op_id"]!!.jsonPrimitive.content }
                if ("op-bad" in ids) {
                    MockResponse(400, """{"error":{"code":"invalid_op","message":"bad op"}}""")
                } else {
                    MockResponse(200, SpotikStorageJson.encodeToString(PostOpsResponse.serializer(), PostOpsResponse(ids, emptyList(), 1)))
                }
            }.use { server ->
                val api = SpotikApi(client, server.url, { "tok" }, maxAttempts = 1, sleep = { })
                val acked = ArrayList<String>()
                val quarantined = ArrayList<Pair<String, String>>()
                val ops = listOf(op(1), PushOp("op-bad", "trk_BAD", Hlc.format(fixedNow), Sets.add(buildJsonObject { put("path", "../evil") })), op(2), op(3))
                val summary = runBlocking {
                    OutboxPusher(api).push(ops, 2, onAcked = { acked += it }, onQuarantined = { o, r -> quarantined += o.opId to r })
                }
                assertEquals(listOf("op-1", "op-2", "op-3"), acked.sorted())
                assertEquals(listOf("op-bad"), quarantined.map { it.first })
                assertEquals(3, summary.accepted)
                assertEquals(1, summary.quarantined.size)
            }

            // 401 stops immediately without acking or retrying.
            MockSpotikServer { _, _ -> MockResponse(401, """{"error":{"code":"unauthorized","message":"bad token"}}""") }.use { server ->
                val api = SpotikApi(client, server.url, { "tok" }, maxAttempts = 4, sleep = { }, jitter = { 0L })
                var acked = false
                val err = assertFailsWith<SpotikApiException> {
                    runBlocking { OutboxPusher(api).push(listOf(op(1), op(2)), 2, onAcked = { acked = true }, onQuarantined = { _, _ -> }) }
                }
                assertEquals(401, err.status)
                assertFalse(acked)
                assertEquals(1, server.requests.size)
            }

            // Byte-size splitting: two 600 KB ops cannot share a 1 MiB request.
            MockSpotikServer { req, _ ->
                val ops = SpotikJson.parseToJsonElement(req.bodyText).jsonObject["ops"]!!.jsonArray
                val ids = ops.map { it.jsonObject["op_id"]!!.jsonPrimitive.content }
                MockResponse(200, SpotikStorageJson.encodeToString(PostOpsResponse.serializer(), PostOpsResponse(ids, emptyList(), 1)))
            }.use { server ->
                val api = SpotikApi(client, server.url, { "tok" }, maxAttempts = 1, sleep = { })
                val big = "x".repeat(600_000)
                val ops = (1..2).map { i ->
                    PushOp("op-big-$i", "trk_BIG$i", Hlc.format(fixedNow), Sets.add(buildJsonObject { put("title", big); put("format", "flac") }))
                }
                val summary = runBlocking { OutboxPusher(api).push(ops, 2, onAcked = { }, onQuarantined = { _, _ -> }) }
                assertEquals(2, summary.accepted)
                assertEquals(2, server.requests.size)
                assertTrue(server.requests.all { it.body.size <= SpotikApi.MAX_BODY_BYTES })
            }

            // Protocol v1 must not send album_completion; v2 sends it.
            val acJson = buildJsonObject {
                put("album", "A"); put("album_artist", "B"); put("complete", true)
                put("expected_total", 1); put("expected_track_ids", JsonArray(listOf(JsonPrimitive("trk_T1"))))
            }
            val v2Extra = buildJsonObject { put("album_completion", acJson) }
            MockSpotikServer { req, _ ->
                val ids = SpotikJson.parseToJsonElement(req.bodyText).jsonObject["ops"]!!.jsonArray.map { it.jsonObject["op_id"]!!.jsonPrimitive.content }
                MockResponse(200, SpotikStorageJson.encodeToString(PostOpsResponse.serializer(), PostOpsResponse(ids, emptyList(), 1)))
            }.use { server ->
                val api = SpotikApi(client, server.url, { "tok" }, maxAttempts = 1, sleep = { })
                runBlocking { OutboxPusher(api).push(listOf(op(1, v2Extra)), 1, onAcked = { }, onQuarantined = { _, _ -> }) }
                val firstBody = SpotikJson.parseToJsonElement(server.requests[0].bodyText).jsonObject
                val add1 = firstBody["ops"]!!.jsonArray[0].jsonObject["set"]!!.jsonObject["add"]!!.jsonObject
                assertFalse("album_completion" in add1)
                runBlocking { OutboxPusher(api).push(listOf(op(2, v2Extra)), 2, onAcked = { }, onQuarantined = { _, _ -> }) }
                val secondBody = SpotikJson.parseToJsonElement(server.requests[1].bodyText).jsonObject
                val add2 = secondBody["ops"]!!.jsonArray[0].jsonObject["set"]!!.jsonObject["add"]!!.jsonObject
                assertTrue("album_completion" in add2)
            }
        } finally {
            client.close()
        }
    }

    @Test
    fun hlcClockUsesRttHalfOffsetObservesRemoteAndEnforcesFutureSkew() {
        var wall = 1_000_000L
        val clock = HlcClock { wall }
        clock.adoptServerTime(serverUnixMs = 2_000_000L, rttMs = 200L, localNowMs = 1_000_000L)
        assertEquals(1_000_100L, clock.offsetMs)
        assertEquals(2_000_100L, clock.serverNowMs())
        val first = clock.next()
        assertEquals(Hlc.format(2_000_101L), first)
        wall += 10
        val second = clock.next()
        assertEquals(Hlc.format(2_000_110L), second)
        wall -= 1000 // move wall back: monotonic last+1ms wins
        val third = clock.next()
        assertEquals(Hlc.format(2_000_111L), third)
        clock.observe("2026-12-29T12:00:00.000Z")
        assertEquals("2026-12-29T12:00:00.000Z", clock.lastTs)
        val nextAfterObserve = clock.next()
        assertTrue(nextAfterObserve > "2026-12-29T12:00:00.000Z")
        assertTrue(clock.withinFutureSkew(Hlc.format(clock.serverNowMs() + 5 * 60 * 1000L)))
        assertFalse(clock.withinFutureSkew(Hlc.format(clock.serverNowMs() + 5 * 60 * 1000L + 1)))
        assertTrue(clock.withinFutureSkew(Hlc.format(clock.serverNowMs() - 10_000_000L)))
        clock.restore("2026-12-29T12:00:00.000Z", 123L)
        assertEquals(123L, clock.offsetMs)
        assertEquals("2026-12-29T12:00:00.000Z", clock.lastTs)
        assertEquals(24, Hlc.format(wall).length)
    }
}
