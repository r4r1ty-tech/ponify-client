package com.varuna.rustify.spotik.core

import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpTimeout
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Assume.assumeTrue
import java.nio.file.Files
import java.nio.file.Paths
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlin.test.fail

/**
 * Live contract tests against a local `ponify-syncd`. Skipped unless the SPIKE test environment
 * variables are set (see `artifacts/linux-spike-<timestamp>/report.md` for the exact commands).
 */
class LiveContractTest {
    private fun env(name: String): String? = System.getProperty(name) ?: System.getenv(name)

    private fun newHttp(): HttpClient = HttpClient(OkHttp) {
        install(HttpTimeout) {
            requestTimeoutMillis = 20_000
            connectTimeoutMillis = 5_000
            socketTimeoutMillis = 20_000
        }
    }

    private fun readToken(path: String): String = TokenStore.readTokenFile(Paths.get(path))

    @Test
    fun liveContractAgainstLocalSyncd() {
        val url = env("PONIFY_TEST_URL")
        val tokenFile = env("PONIFY_TEST_TOKEN_FILE")
        val tokenFileB = env("PONIFY_TEST_TOKEN_FILE_B")
        assumeTrue("PONIFY_TEST_URL / PONIFY_TEST_TOKEN_FILE not set", url != null && tokenFile != null)

        val tokenA = readToken(tokenFile!!)
        val tokenB = tokenFileB?.let(::readToken)
        val client = newHttp()
        try {
            runBlocking {
                val apiA = SpotikApi(client, url!!, { tokenA })
                // 1. /healthz (v1 omits protocol -> 1; v2 server 0.2.0 reports 2 + features) and /v1/time
                val health = apiA.healthz()
                assertEquals("ok", health.status)
                assertTrue(health.version.isNotBlank())
                assertTrue(health.protocolVersion in 1..2, "protocol=${health.protocolVersion}")
                if (health.protocolVersion >= 2) {
                    assertTrue("album_completion" in health.features, "features=${health.features}")
                }
                assertTrue((health.maxSeq ?: 0) >= 1745)
                val serverTime = apiA.time()
                assertTrue(Hlc.isValid(serverTime.time), "server time not HLC: ${serverTime.time}")
                assertTrue(kotlin.math.abs(serverTime.unixMs - System.currentTimeMillis()) < 60_000)

                // 2. First sync: snapshot?include_deleted=1 before any scan/outbox
                val storeA = InMemorySpotikStore()
                val engineA = SpotikSyncEngine(apiA, storeA, "linux-spike", System::currentTimeMillis)
                val firstReport = engineA.syncNow()
                assertTrue(firstReport.firstSync)
                assertEquals(health.protocolVersion, firstReport.protocol)
                assertTrue(firstReport.snapshotTracks >= 1745, "snapshot tracks=${firstReport.snapshotTracks}")
                assertTrue(firstReport.cursor >= 1745)
                assertTrue(storeA.tracks.isNotEmpty())

                val suffix = System.currentTimeMillis().toString()
                val trackId = "trk_LIVE$suffix"
                val isrc = ("LV" + suffix.takeLast(10)).uppercase()
                val relPath = "spike/live-$suffix.flac"
                var lastTs = firstReport.serverTime.time
                fun nextTs(): String {
                    lastTs = Hlc.next(lastTs, System.currentTimeMillis())
                    return lastTs
                }

                val addFields = buildJsonObject {
                    put("title", "Live Spike Track")
                    put("artists", buildJsonArray { add("Spike") })
                    put("isrc", isrc)
                    put("path", relPath)
                    put("format", "flac")
                    put("duration_ms", 4000)
                    put("contexts", buildJsonArray { add("liked") })
                    put("source", buildJsonObject {
                        put("type", "http")
                        put("url", "https://example.invalid/live.flac")
                    })
                }
                val addOp = WireOp("op-live-add-$suffix", "linux-spike", trackId, nextTs(), Sets.add(addFields))
                val seqBefore = storeA.cursor

                // 3. POST /v1/ops + idempotent duplicate + GET /v1/ops?since=
                val post1 = apiA.postOps(listOf(addOp))
                assertEquals(listOf(addOp.opId), post1.accepted)
                assertEquals(emptyList(), post1.duplicates)
                val postDup = apiA.postOps(listOf(addOp))
                assertEquals(emptyList(), postDup.accepted)
                assertEquals(listOf(addOp.opId), postDup.duplicates)
                val page = apiA.ops(since = seqBefore, limit = 500)
                val stored = page.ops.firstOrNull { it.opId == addOp.opId }
                assertNotNull(stored, "op not found via /v1/ops?since=$seqBefore")
                assertEquals(trackId, stored.trackId)
                assertEquals("linux-spike", stored.deviceId)

                val snap1 = apiA.snapshot(includeDeleted = false)
                val track1 = snap1.tracks.firstOrNull { it.id == trackId } ?: fail("track missing from snapshot")
                assertEquals("Live Spike Track", track1.title)
                assertTrue(track1.isLiked)
                assertFalse(track1.deleted)

                // 3b. Error contract: 401 (bad token), 403 (device mismatch), 400 (invalid_op), 413 (>1 MiB).
                suspend fun expectError(block: suspend () -> Unit): SpotikApiException =
                    try {
                        block()
                        fail("expected SpotikApiException")
                    } catch (e: SpotikApiException) {
                        e
                    }
                val badTokenApi = SpotikApi(client, url, { "definitely-not-a-valid-token" }, maxAttempts = 1)
                val unauthorized = expectError { badTokenApi.ops(since = 0, limit = 1) }
                assertEquals(401, unauthorized.status)
                assertEquals("unauthorized", unauthorized.code)

                val mismatch = expectError {
                    apiA.postOps(
                        listOf(
                            WireOp(
                                "op-live-mismatch-$suffix", "linux-spike-b", trackId, nextTs(),
                                Sets.update(buildJsonObject { put("title", "mismatch") }),
                            ),
                        ),
                    )
                }
                assertEquals(403, mismatch.status)
                assertEquals("device_mismatch", mismatch.code)

                val invalidOp = expectError {
                    apiA.postOps(
                        listOf(
                            WireOp(
                                "op-live-invalid-$suffix", "linux-spike", trackId, nextTs(),
                                Sets.update(buildJsonObject { put("path", "../evil.flac") }),
                            ),
                        ),
                    )
                }
                assertEquals(400, invalidOp.status)
                assertEquals("invalid_op", invalidOp.code)

                val hugeTitle = "a".repeat(1_100_000)
                val tooLarge = expectError {
                    apiA.postOps(
                        listOf(
                            WireOp(
                                "op-live-huge-$suffix", "linux-spike", trackId, nextTs(),
                                Sets.add(buildJsonObject { put("title", hugeTitle) }),
                            ),
                        ),
                    )
                }
                assertEquals(413, tooLarge.status)
                assertEquals("payload_too_large", tooLarge.code)

                // 4. contexts: v1 LWW of the whole array + read-modify-write + concurrent like
                val opLike = WireOp(
                    "op-live-like-$suffix", "linux-spike", trackId, nextTs(),
                    Sets.update(buildJsonObject {
                        put("contexts", buildJsonArray { add("liked"); add("top2026") })
                    }),
                )
                assertEquals(listOf(opLike.opId), apiA.postOps(listOf(opLike)).accepted)

                if (tokenB != null) {
                    val apiB = SpotikApi(client, url, { tokenB })
                    // Device B read the older state and unlikes; it arrives later -> wins LWW.
                    val opUnlike = WireOp(
                        "op-live-unlike-$suffix", "linux-spike-b", trackId, nextTs(),
                        Sets.update(buildJsonObject { put("contexts", buildJsonArray { }) }),
                    )
                    assertEquals(listOf(opUnlike.opId), apiB.postOps(listOf(opUnlike)).accepted)
                    val afterUnlike = apiA.snapshot(includeDeleted = false)
                        .tracks.first { it.id == trackId }
                    assertEquals(emptyList(), afterUnlike.contexts, "LWW whole-array contexts")

                    // A pulls (sees B's state), then re-applies its intent with a newer HLC.
                    engineA.syncNow()
                    val pulled = storeA.tracks.getValue(trackId)
                    assertEquals(emptyList(), pulled.contexts)
                    val opReadd = WireOp(
                        "op-live-readd-$suffix", "linux-spike", trackId, nextTs(),
                        Sets.update(buildJsonObject { put("contexts", buildJsonArray { add("top2026") }) }),
                    )
                    assertEquals(listOf(opReadd.opId), apiA.postOps(listOf(opReadd)).accepted)
                    assertEquals(
                        listOf("top2026"),
                        apiA.snapshot(includeDeleted = false).tracks.first { it.id == trackId }.contexts,
                    )

                    // Concurrent like: equal ts, higher device_id wins (linux-spike-b > linux-spike).
                    val tieTs = nextTs()
                    val tieA = WireOp(
                        "op-tie-a-$suffix", "linux-spike", trackId, tieTs,
                        Sets.update(buildJsonObject {
                            put("contexts", buildJsonArray { add("liked"); add("top2026") })
                        }),
                    )
                    val tieB = WireOp(
                        "op-tie-b-$suffix", "linux-spike-b", trackId, tieTs,
                        Sets.update(buildJsonObject { put("contexts", buildJsonArray { add("liked") }) }),
                    )
                    assertEquals(listOf(tieA.opId), apiA.postOps(listOf(tieA)).accepted)
                    assertEquals(listOf(tieB.opId), apiB.postOps(listOf(tieB)).accepted)
                    assertEquals(
                        listOf("liked"),
                        apiA.snapshot(includeDeleted = false).tracks.first { it.id == trackId }.contexts,
                        "equal ts: device_id tie-break must pick linux-spike-b",
                    )
                }

                // 5. Tombstone: snapshot?include_deleted=1 keeps it; new client does not resurrect.
                val delOp = WireOp("op-live-del-$suffix", "linux-spike", trackId, nextTs(), Sets.delete())
                assertEquals(listOf(delOp.opId), apiA.postOps(listOf(delOp)).accepted)
                val snapVisible = apiA.snapshot(includeDeleted = false)
                assertTrue(snapVisible.tracks.none { it.id == trackId }, "tombstone leaked into include_deleted=0")

                val storeNew = InMemorySpotikStore()
                val engineNew = SpotikSyncEngine(apiA, storeNew, "linux-spike", System::currentTimeMillis)
                val newReport = engineNew.syncNow()
                assertTrue(newReport.tombstones >= 1)
                val tomb = storeNew.tracks[trackId] ?: fail("tombstone missing from first snapshot")
                assertTrue(tomb.deleted)
                assertNotNull(tomb.deletedAt)

                val diff = ScannerDiff.diff(storeNew.tracks.values.toList(), listOf(LocalFile(relPath, isrc)))
                assertTrue(
                    diff.any { it is ScannerDiff.Result.SkippedTombstone && it.trackId == trackId },
                    "scanner diff must skip a known tombstone, got $diff",
                )
                assertTrue(diff.none { it is ScannerDiff.Result.Add && it.trackId == trackId })

                // Existing client pulls the delete op through GET /v1/ops?since=cursor.
                engineA.syncNow()
                assertTrue(storeA.tracks.getValue(trackId).deleted)

                // Explicit restore brings it back.
                val restoreOp = WireOp("op-live-restore-$suffix", "linux-spike", trackId, nextTs(), Sets.restore())
                assertEquals(listOf(restoreOp.opId), apiA.postOps(listOf(restoreOp)).accepted)
                val restored = apiA.snapshot(includeDeleted = false).tracks.firstOrNull { it.id == trackId }
                assertNotNull(restored)
                assertFalse(restored.deleted)
            }
        } finally {
            client.close()
        }
    }

    @Test
    fun liveRateLimit429AndRetryAfter() {
        val url429 = env("PONIFY_TEST_URL_429")
        val tokenFile429 = env("PONIFY_TEST_TOKEN_FILE_429")
        assumeTrue("PONIFY_TEST_URL_429 / PONIFY_TEST_TOKEN_FILE_429 not set", url429 != null && tokenFile429 != null)
        val token = readToken(tokenFile429!!)
        val client = newHttp()
        try {
            runBlocking {
                // Exhaust the unauthenticated IP bucket (burst 2): 401/401 then 429 takes precedence.
                val invalid = SpotikApi(client, url429!!, { "invalid-token-for-spike" }, maxAttempts = 1)
                val statuses = mutableListOf<Int>()
                var rateLimited: SpotikApiException? = null
                repeat(4) {
                    try {
                        invalid.ops(since = 0, limit = 1)
                        statuses += 200
                    } catch (e: SpotikApiException) {
                        statuses += e.status
                        if (e.status == 429) rateLimited = e
                    }
                }
                assertTrue(statuses.take(2).all { it == 401 }, "expected 401 before bucket exhaustion: $statuses")
                assertTrue(429 in statuses, "expected 429 after unauth burst: $statuses")
                val rl = rateLimited ?: fail("no rate-limited exception captured")
                assertEquals("rate_limited", rl.code)
                assertTrue((rl.retryAfterSeconds ?: 0) >= 1, "Retry-After must be >= 1s")

                // Valid client: burst 2, then 429 with Retry-After=1 -> client must wait and retry once.
                val retryEvents = mutableListOf<Pair<Int, Long>>()
                val valid = SpotikApi(
                    client, url429, { token }, maxAttempts = 4,
                    onRetry = { attempt, retryAfter -> retryEvents += attempt to retryAfter },
                )
                valid.ops(since = 0, limit = 1)
                valid.ops(since = 0, limit = 1)
                val start = System.nanoTime()
                val page = valid.ops(since = 0, limit = 1)
                val elapsedMs = (System.nanoTime() - start) / 1_000_000
                assertTrue(page.ops.isEmpty() || page.ops.isNotEmpty())
                assertTrue(retryEvents.isNotEmpty(), "expected a 429 retry event")
                assertTrue(retryEvents.first().second >= 1)
                assertTrue(
                    elapsedMs >= 1_000,
                    "client retried too early: elapsedMs=$elapsedMs (< Retry-After 1s)",
                )
            }
        } finally {
            client.close()
        }
    }

    @Test
    fun headlessCliRunsAndNeverLogsToken() {
        val url = env("PONIFY_TEST_URL")
        val tokenFile = env("PONIFY_TEST_TOKEN_FILE")
        assumeTrue("PONIFY_TEST_URL / PONIFY_TEST_TOKEN_FILE not set", url != null && tokenFile != null)
        val token = readToken(tokenFile!!)
        val logs = mutableListOf<String>()
        val stateOut = Files.createTempFile("spotik-state", ".json")
        Files.deleteIfExists(stateOut)
        val report = SpotikSyncCli.run(
            SpotikSyncCli.Options(
                baseUrl = url!!,
                deviceId = "linux-spike",
                tokenFile = Paths.get(tokenFile),
                stateOut = stateOut,
                legacyInMemory = true,
            ),
            log = { logs += it },
        )
        assertTrue(report.firstSync)
        assertTrue(logs.isNotEmpty())
        assertTrue(logs.all { it.startsWith("[Ponify]") }, "logs must carry the Ponify tag: $logs")
        assertTrue(logs.none { token in it }, "token leaked into logs")
        assertTrue(Files.exists(stateOut))
        val saved = Files.readString(stateOut)
        assertFalse(token in saved)
        assertTrue(saved.contains("\"tracks\""))
        Files.deleteIfExists(stateOut)
    }
}
