package com.varuna.rustify.spotik.core

import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpTimeout
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.net.InetAddress
import java.net.ServerSocket
import java.util.concurrent.atomic.AtomicInteger
import kotlin.concurrent.thread
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PonifyConnectClientTest {
    @Test
    fun restEndpointsMatchServer040StrictContracts() = runBlocking {
        val token = "tok_connect_rest_secret_040"
        MockSpotikServer { req, _ ->
            assertEquals("Bearer $token", req.headers["authorization"])
            when {
                req.method == "GET" && req.path == "/v1/connect/devices" -> MockResponse(
                    200,
                    """{"devices":[{"device_id":"dev_1","device_name":"Laptop","platform":"linux","status":"online","is_active":true,"current":true,"last_seen_at":"2026-12-30T22:00:00.000Z","playback_state":{"track_id":"trk_A","position_ms":1000,"is_playing":true}}]}""",
                )
                req.method == "POST" && req.path == "/v1/connect/state" -> {
                    val obj = SpotikJson.parseToJsonElement(req.bodyText).jsonObject
                    val allowed = setOf(
                        "track_id", "title", "artists", "album", "artwork_url",
                        "position_ms", "duration_ms", "is_playing", "volume", "can_volume",
                        "shuffle", "repeat_mode", "queue_track_ids", "queue_index",
                        "updated_at", "timestamp_ms", "state_seq",
                    )
                    assertTrue(obj.keys.all { it in allowed }, "unexpected state fields: ${obj.keys}")
                    assertFalse("device_id" in obj, "state must NOT include device_id")
                    MockResponse(200, """{"status":"ok","is_active":true}""")
                }
                req.method == "POST" && req.path == "/v1/connect/command" -> {
                    val obj = SpotikJson.parseToJsonElement(req.bodyText).jsonObject
                    assertEquals(setOf("target_device_id", "type", "payload"), obj.keys)
                    assertEquals("dev_2", obj["target_device_id"]!!.jsonPrimitive.content)
                    assertEquals("seek", obj["type"]!!.jsonPrimitive.content)
                    MockResponse(200, """{"status":"delivered","cmd_id":"cmd_1","woke_via_push":false}""")
                }
                req.method == "POST" && req.path == "/v1/connect/transfer" -> {
                    val obj = SpotikJson.parseToJsonElement(req.bodyText).jsonObject
                    val allowed = setOf(
                        "target_device_id", "source_device_id", "track_id", "position_ms", "is_playing",
                        "queue_track_ids", "queue_index", "shuffle", "repeat_mode",
                    )
                    assertTrue(obj.keys.all { it in allowed }, "unexpected transfer fields: ${obj.keys}")
                    assertEquals("dev_2", obj["target_device_id"]!!.jsonPrimitive.content)
                    MockResponse(200, """{"status":"queued_wake","cmd_id":"cmd_t1","woke_via_push":true}""")
                }
                req.method == "POST" && req.path == "/v1/connect/event" -> {
                    val obj = SpotikJson.parseToJsonElement(req.bodyText).jsonObject
                    val allowed = setOf("type", "track_id", "title", "skipped_to_track_id", "payload")
                    assertTrue(obj.keys.all { it in allowed }, "unexpected event fields: ${obj.keys}")
                    assertEquals("track_missing", obj["type"]!!.jsonPrimitive.content)
                    assertEquals("trk_missing", obj["track_id"]!!.jsonPrimitive.content)
                    assertEquals("trk_next", obj["skipped_to_track_id"]!!.jsonPrimitive.content)
                    MockResponse(200, """{"status":"ok"}""")
                }
                req.method == "GET" && req.path == "/v1/connect/pending" -> {
                    assertTrue(req.query.isEmpty(), "pending must not send query params: ${req.query}")
                    MockResponse(
                        200,
                        """{"commands":[{"cmd_id":"cmd_2","from_device_id":"dev_1","target_device_id":"dev_2","type":"pause","created_at":"2026-12-30T22:00:00.000Z","expires_at":"2026-12-30T22:01:30.000Z"}]}""",
                    )
                }
                req.method == "PUT" && req.path == "/v1/connect/push" -> {
                    val obj = SpotikJson.parseToJsonElement(req.bodyText).jsonObject
                    assertEquals(setOf("endpoint"), obj.keys, "PUT /v1/connect/push must send ONLY endpoint")
                    assertEquals("https://push.example/ep", obj["endpoint"]!!.jsonPrimitive.content)
                    MockResponse(200, """{"status":"ok"}""")
                }
                req.method == "DELETE" && req.path == "/v1/connect/push" -> {
                    assertTrue(req.bodyText.isEmpty(), "DELETE /v1/connect/push must send empty body")
                    MockResponse(200, """{"status":"ok"}""")
                }
                else -> MockResponse(404, """{"error":{"code":"not_found","message":"unexpected ${req.method} ${req.path}"}}""")
            }
        }.use { server ->
            HttpClient(OkHttp).use { client ->
                val connect = PonifyConnectClient(client, allowInsecureHttp = true)

                val devices = connect.fetchDevices(server.url, token)
                assertEquals(1, devices.size)
                assertEquals("dev_1", devices[0].deviceId)
                assertEquals("Laptop", devices[0].deviceName)
                assertEquals("online", devices[0].status)
                assertTrue(devices[0].isActive)
                assertTrue(devices[0].current)
                assertEquals("trk_A", devices[0].playbackState?.trackId)

                val pushed = connect.pushState(
                    server.url,
                    token,
                    ConnectPlaybackState(
                        trackId = "trk_A",
                        title = "Track A",
                        artists = listOf("Artist"),
                        positionMs = 42_000L,
                        durationMs = 180_000L,
                        isPlaying = true,
                        volume = 0.8,
                        shuffle = false,
                        repeatMode = "all",
                        queueTrackIds = listOf("trk_A", "trk_B"),
                        queueIndex = 0,
                    ),
                )
                assertEquals("ok", pushed.status)
                assertEquals(true, pushed.isActive)

                val cmdRes = connect.sendCommand(
                    server.url,
                    token,
                    targetDeviceId = "dev_2",
                    type = "seek",
                    payload = buildJsonObject { put("position_ms", 12_000L) },
                )
                assertEquals("delivered", cmdRes.status)
                assertEquals("cmd_1", cmdRes.cmdId)
                assertEquals(false, cmdRes.wokeViaPush)

                val xfer = connect.transferPlayback(
                    server.url,
                    token,
                    ConnectTransferRequest(
                        targetDeviceId = "dev_2",
                        trackId = "trk_A",
                        positionMs = 42_000L,
                        isPlaying = true,
                        queueTrackIds = listOf("trk_A", "trk_B"),
                        queueIndex = 0,
                        shuffle = false,
                        repeatMode = "off",
                    ),
                )
                assertEquals("queued_wake", xfer.status)
                assertEquals("cmd_t1", xfer.cmdId)
                assertEquals(true, xfer.wokeViaPush)

                val miss = connect.reportTrackMissing(
                    server.url,
                    token,
                    trackId = "trk_missing",
                    title = "Missing Song",
                    skippedToTrackId = "trk_next",
                )
                assertEquals("ok", miss.status)

                val pending = connect.fetchPendingCommands(server.url, token)
                assertEquals(1, pending.size)
                assertEquals("cmd_2", pending[0].cmdId)
                assertEquals("dev_1", pending[0].fromDeviceId)
                assertEquals("pause", pending[0].type)

                val reg = connect.registerPushEndpoint(server.url, token, "https://push.example/ep")
                assertEquals("ok", reg.status)

                val unreg = connect.unregisterPushEndpoint(server.url, token)
                assertEquals("ok", unreg.status)
            }
        }
    }

    @Test
    fun restErrorsRedactTokenRegisteredPerMethod() = runBlocking {
        val secretToken = "tok_connect_redact_only_rest_777"
        MockSpotikServer { _, _ ->
            MockResponse(403, """{"error":{"code":"forbidden","message":"bad $secretToken"}}""")
        }.use { server ->
            HttpClient(OkHttp).use { client ->
                val connect = PonifyConnectClient(client, allowInsecureHttp = true)
                val err = assertFailsWith<SpotikApiException> {
                    connect.fetchDevices(server.url, secretToken)
                }
                assertEquals(403, err.status)
                assertFalse(secretToken in err.message.orEmpty(), "token leaked in exception message")
            }
        }
    }

    @Test
    fun sseStreamsAllServer040EventTypesIncludingTransferAndReconnects() = runBlocking {
        val token = "tok_sse_secret_040"
        val connections = AtomicInteger(0)
        val delays = mutableListOf<Long>()
        val requestLines = java.util.Collections.synchronizedList(ArrayList<String>())

        val serverSocket = ServerSocket(0, 10, InetAddress.getByName("127.0.0.1"))
        val port = serverSocket.localPort
        val worker = thread(isDaemon = true, name = "ponify-sse-mock") {
            while (!serverSocket.isClosed) {
                val sock = runCatching { serverSocket.accept() }.getOrNull() ?: break
                val connNo = connections.incrementAndGet()
                val _ignored = runCatching {
                    val reader = sock.getInputStream().bufferedReader()
                    val firstLine = reader.readLine()
                    if (firstLine != null) requestLines += firstLine
                    while (true) {
                        val line = reader.readLine() ?: break
                        if (line.isEmpty()) break
                    }
                    val out = sock.getOutputStream()
                    if (connNo == 1) {
                        val payload = buildString {
                            append("HTTP/1.1 200 OK\r\n")
                            append("Content-Type: text/event-stream\r\n")
                            append("Connection: close\r\n\r\n")
                            append(": ping\n\n")
                            append("event: devices_updated\n")
                            append("""data: {"devices":[{"device_id":"d1","device_name":"Phone","platform":"android","status":"online","is_active":true,"current":true}],"active_device_id":"d1","active_epoch":7,"server_time_ms":1700000001000,"reason":"snapshot"}""")
                            append("\n\n")
                            append("event: state_updated\n")
                            append("""data: {"device_id":"d1","is_active":true,"active_device_id":"d1","active_epoch":8,"server_time_ms":1700000002000,"reason":"state","state":{"track_id":"trk_1","is_playing":true,"position_ms":5000,"can_volume":true,"timestamp_ms":1700000001999,"state_seq":42}}""")
                            append("\n\n")
                        }
                        out.write(payload.toByteArray(Charsets.UTF_8))
                        out.flush()
                    } else {
                        val payload = buildString {
                            append("HTTP/1.1 200 OK\r\n")
                            append("Content-Type: text/event-stream\r\n")
                            append("Connection: close\r\n\r\n")
                            append("event: command\n")
                            append("""data: {"cmd_id":"c1","from_device_id":"d2","target_device_id":"d1","type":"pause"}""")
                            append("\n\n")
                            append("event: transfer\n")
                            append("""data: {"cmd_id":"t1","from_device_id":"d2","target_device_id":"d1","type":"transfer","track_id":"trk_9","position_ms":1234,"is_playing":true,"queue_track_ids":["trk_9"],"queue_index":0,"shuffle":true,"repeat_mode":"one"}""")
                            append("\n\n")
                            append("event: track_missing\n")
                            append("""data: {"type":"track_missing","from_device_id":"d1","track_id":"trk_miss","title":"Ghost","skipped_to_track_id":"trk_2","ts":"2026-12-30T22:00:00.000Z"}""")
                            append("\n\n")
                        }
                        out.write(payload.toByteArray(Charsets.UTF_8))
                        out.flush()
                    }
                }
                runCatching { sock.close() }
            }
        }

        try {
            HttpClient(OkHttp).use { client ->
                val connect = PonifyConnectClient(
                    client = client,
                    allowInsecureHttp = true,
                    baseBackoffMs = 10L,
                    maxBackoffMs = 40L,
                    sleep = { delays += it },
                    jitter = { 0L },
                )
                val events = connect.streamEvents("http://127.0.0.1:$port", token).take(6).toList()
                assertTrue(requestLines.all { it.startsWith("GET /v1/connect/stream ") }, "bad SSE path: $requestLines")

                val ev0 = assertIs<ConnectEvent.DevicesUpdated>(events[0])
                assertEquals("d1", ev0.devices.single().deviceId)
                assertEquals("Phone", ev0.devices.single().deviceName)
                assertEquals("online", ev0.devices.single().status)
                assertEquals("d1", ev0.activeDeviceId)
                assertEquals(7L, ev0.activeEpoch)
                assertEquals(1700000001000L, ev0.serverTimeMs)
                assertEquals("snapshot", ev0.reason)

                val ev1 = assertIs<ConnectEvent.StateUpdated>(events[1])
                assertEquals("d1", ev1.deviceId)
                assertTrue(ev1.isActive)
                assertEquals("d1", ev1.activeDeviceId)
                assertEquals(8L, ev1.activeEpoch)
                assertEquals(1700000002000L, ev1.serverTimeMs)
                assertEquals("state", ev1.reason)
                assertEquals("trk_1", ev1.state.trackId)
                assertTrue(ev1.state.isPlaying)
                assertEquals(true, ev1.state.canVolume)
                assertEquals(1700000001999L, ev1.state.timestampMs)
                assertEquals(42L, ev1.state.stateSeq)

                val ev2 = assertIs<ConnectEvent.Disconnected>(events[2])
                assertEquals("eof", ev2.reason)
                assertFalse(token in ev2.reason.orEmpty())

                val ev3 = assertIs<ConnectEvent.CommandReceived>(events[3])
                assertEquals("c1", ev3.command.cmdId)
                assertEquals("d2", ev3.command.fromDeviceId)
                assertEquals("pause", ev3.command.type)

                val ev4 = assertIs<ConnectEvent.TransferReceived>(events[4])
                assertEquals("t1", ev4.transfer.cmdId)
                assertEquals("trk_9", ev4.transfer.trackId)
                assertEquals(1234L, ev4.transfer.positionMs)
                assertTrue(ev4.transfer.shuffle)
                assertEquals("one", ev4.transfer.repeatMode)

                val ev5 = assertIs<ConnectEvent.TrackMissing>(events[5])
                assertEquals("d1", ev5.fromDeviceId)
                assertEquals("trk_miss", ev5.trackId)
                assertEquals("Ghost", ev5.title)
                assertEquals("trk_2", ev5.skippedToTrackId)
                assertEquals("2026-12-30T22:00:00.000Z", ev5.ts)
                assertTrue(delays.isNotEmpty())
            }
        } finally {
            serverSocket.close()
            worker.join(1000)
        }
    }

    @Test
    fun sseStopsOnUnauthorizedWithoutRetry() = runBlocking {
        val token = "tok_revoked_040"
        val delays = mutableListOf<Long>()
        MockSpotikServer { _, _ ->
            MockResponse(401, """{"error":{"code":"unauthorized","message":"bad $token"}}""")
        }.use { server ->
            HttpClient(OkHttp).use { client ->
                val connect = PonifyConnectClient(
                    client = client,
                    allowInsecureHttp = true,
                    sleep = { delays += it },
                )
                val events = connect.streamEvents(server.url, token).toList()
                assertEquals(1, events.size)
                val disc = assertIs<ConnectEvent.Disconnected>(events[0])
                assertNull(disc.retryInMs)
                assertFalse(token in disc.reason.orEmpty())
                assertTrue(delays.isEmpty())
            }
        }
    }

    @Test
    fun downstreamCollectorExceptionPropagatesDirectlyWithoutDisconnected(): Unit = runBlocking {
        val token = "tok_sse_collector_throw"
        val serverSocket = ServerSocket(0, 10, InetAddress.getByName("127.0.0.1"))
        val port = serverSocket.localPort
        val worker = thread(isDaemon = true, name = "ponify-sse-throw") {
            val sock = runCatching { serverSocket.accept() }.getOrNull() ?: return@thread
            try {
                val reader = sock.getInputStream().bufferedReader()
                while (true) {
                    val line = reader.readLine() ?: break
                    if (line.isEmpty()) break
                }
                val payload = buildString {
                    append("HTTP/1.1 200 OK\r\n")
                    append("Content-Type: text/event-stream\r\n")
                    append("Connection: close\r\n\r\n")
                    append("event: command\n")
                    append("""data: {"cmd_id":"c1","type":"play"}""")
                    append("\n\n")
                }
                sock.getOutputStream().write(payload.toByteArray(Charsets.UTF_8))
                sock.getOutputStream().flush()
            } finally {
                runCatching { sock.close() }
            }
        }

        val seen = mutableListOf<ConnectEvent>()
        try {
            HttpClient(OkHttp).use { client ->
                val connect = PonifyConnectClient(client = client, allowInsecureHttp = true)
                val err = assertFailsWith<IllegalStateException> {
                    connect.streamEvents("http://127.0.0.1:$port", token).collect { ev ->
                        seen += ev
                        throw IllegalStateException("downstream_boom")
                    }
                }
                assertEquals("downstream_boom", err.message)
                assertEquals(1, seen.size)
                assertIs<ConnectEvent.CommandReceived>(seen[0])
            }
        } finally {
            serverSocket.close()
            worker.join(1000)
        }
    }

    @Test
    fun sseDisablesShortReadAndSocketTimeoutsWithAndWithoutHttpTimeoutPlugin() = runBlocking {
        val token = "tok_sse_no_timeout"
        for (installPlugin in listOf(true, false)) {
            val serverSocket = ServerSocket(0, 10, InetAddress.getByName("127.0.0.1"))
            val port = serverSocket.localPort
            val worker = thread(isDaemon = true, name = "ponify-sse-slow-$installPlugin") {
                val sock = runCatching { serverSocket.accept() }.getOrNull() ?: return@thread
                try {
                    val reader = sock.getInputStream().bufferedReader()
                    while (true) {
                        val line = reader.readLine() ?: break
                        if (line.isEmpty()) break
                    }
                    val out = sock.getOutputStream()
                    out.write(
                        ("HTTP/1.1 200 OK\r\nContent-Type: text/event-stream\r\nConnection: close\r\n\r\n")
                            .toByteArray(Charsets.UTF_8),
                    )
                    out.flush()
                    Thread.sleep(600L)
                    out.write(
                        ("event: command\ndata: {\"cmd_id\":\"after_wait\",\"type\":\"toggle\"}\n\n")
                            .toByteArray(Charsets.UTF_8),
                    )
                    out.flush()
                } finally {
                    runCatching { sock.close() }
                }
            }

            try {
                val client = HttpClient(OkHttp) {
                    if (installPlugin) {
                        install(HttpTimeout) {
                            requestTimeoutMillis = 200L
                            socketTimeoutMillis = 200L
                        }
                    }
                    engine {
                        config {
                            readTimeout(200L, TimeUnit.MILLISECONDS)
                        }
                    }
                }
                client.use { http ->
                    val connect = PonifyConnectClient(client = http, allowInsecureHttp = true)
                    val first = connect.streamEvents("http://127.0.0.1:$port", token).take(1).toList().single()
                    val cmd = assertIs<ConnectEvent.CommandReceived>(
                        first,
                        "expected CommandReceived (installPlugin=$installPlugin), got $first",
                    )
                    assertEquals("after_wait", cmd.command.cmdId)
                }
            } finally {
                serverSocket.close()
                worker.join(1500)
            }
        }
    }

    @Test
    fun goOfflinePostsToOfflineEndpointAndRedactsErrors() = runBlocking {
        val token = "tok_offline_secret_v2"
        val calls = java.util.concurrent.atomic.AtomicInteger(0)
        MockSpotikServer { req, _ ->
            assertEquals("POST", req.method)
            assertEquals("/v1/connect/offline", req.path)
            assertEquals("Bearer $token", req.headers["authorization"])
            if (calls.incrementAndGet() == 1) {
                MockResponse(200, """{"status":"ok","server_time_ms":1700000000000}""")
            } else {
                MockResponse(500, """{"error":{"code":"boom","message":"err $token"}}""")
            }
        }.use { server ->
            HttpClient(OkHttp).use { client ->
                val connect = PonifyConnectClient(client, allowInsecureHttp = true)
                val ok = connect.goOffline(server.url, token)
                assertTrue(ok.isSuccess)

                val fail = connect.goOffline(server.url, token)
                assertTrue(fail.isFailure)
                assertFalse(token in fail.exceptionOrNull()?.message.orEmpty())
            }
        }
    }

    @Test
    fun toTransferEventOrNullSupportsNestedPayloadAndFlatFormat() {
        val nestedJson = """
            {
              "cmd_id": "cmd_nested",
              "from_device_id": "dev_src",
              "target_device_id": "dev_dst",
              "type": "transfer",
              "payload": {
                "track_id": "trk_nested",
                "position_ms": 42000,
                "is_playing": true,
                "queue_track_ids": ["trk_nested", "trk_next"],
                "queue_index": 0,
                "shuffle": true,
                "repeat_mode": "all"
              }
            }
        """.trimIndent()
        val nested = SpotikJson.decodeFromString(ConnectCommand.serializer(), nestedJson).toTransferEventOrNull()
        assertIs<ConnectTransferEvent>(nested)
        assertEquals("cmd_nested", nested.cmdId)
        assertEquals("dev_src", nested.fromDeviceId)
        assertEquals("dev_dst", nested.targetDeviceId)
        assertEquals("trk_nested", nested.trackId)
        assertEquals(42_000L, nested.positionMs)
        assertTrue(nested.isPlaying)
        assertEquals(listOf("trk_nested", "trk_next"), nested.queueTrackIds)
        assertEquals(0, nested.queueIndex)
        assertTrue(nested.shuffle)
        assertEquals("all", nested.repeatMode)

        val flatJson = """
            {
              "cmd_id": "cmd_flat",
              "from_device_id": "dev_a",
              "target_device_id": "dev_b",
              "type": "transfer",
              "track_id": "trk_flat",
              "position_ms": 7500,
              "is_playing": false,
              "queue_track_ids": ["trk_a", "trk_flat"],
              "queue_index": 1,
              "shuffle": false,
              "repeat_mode": "one"
            }
        """.trimIndent()
        val flat = SpotikJson.decodeFromString(ConnectCommand.serializer(), flatJson).toTransferEventOrNull()
        assertIs<ConnectTransferEvent>(flat)
        assertEquals("cmd_flat", flat.cmdId)
        assertEquals("trk_flat", flat.trackId)
        assertEquals(7_500L, flat.positionMs)
        assertFalse(flat.isPlaying)
        assertEquals(listOf("trk_a", "trk_flat"), flat.queueTrackIds)
        assertEquals(1, flat.queueIndex)
        assertFalse(flat.shuffle)
        assertEquals("one", flat.repeatMode)

        val priorityJson = """
            {
              "cmd_id": "cmd_prio",
              "type": "transfer",
              "track_id": "trk_flat_ignored",
              "position_ms": 1,
              "payload": {
                "track_id": "trk_payload_wins",
                "position_ms": 999
              }
            }
        """.trimIndent()
        val prio = SpotikJson.decodeFromString(ConnectCommand.serializer(), priorityJson).toTransferEventOrNull()
        assertIs<ConnectTransferEvent>(prio)
        assertEquals("trk_payload_wins", prio.trackId)
        assertEquals(999L, prio.positionMs)

        val nonTransfer = ConnectCommand(cmdId = "c1", type = "pause")
        assertNull(nonTransfer.toTransferEventOrNull())

        val missingTrack = ConnectCommand(cmdId = "c2", type = "transfer", payload = buildJsonObject { put("position_ms", 10) })
        assertNull(missingTrack.toTransferEventOrNull())
    }
}
