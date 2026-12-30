package com.varuna.rustify.spotik.core

import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpTimeout
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.encodeToString
import java.io.BufferedReader
import java.io.InputStreamReader
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong

data class RuntimePaths(
    val database: Path,
    val trashDir: Path,
    val playlistsDir: Path,
    val stateDir: Path,
    val lockFile: Path,
    val logFile: Path?,
)

data class RunOutcome(
    val exitCode: Int,
    val report: SyncReport? = null,
    val offline: Boolean = false,
    val scan: ScanApplySummary? = null,
    val playlistStats: PlaylistStats? = null,
    val push: PushSummary? = null,
)

/** Production runtime options for one CLI invocation (maps config + CLI flags to concrete paths). */
data class RuntimeOptions(
    val dryRun: Boolean = false,
    val only: String? = null,
    val runFetcher: Boolean = false,
    /** GUI switch "Писать M3U-плейлисты"; false skips writing .m3u8 files (wanted still maintained). */
    val writeM3u: Boolean = true,
    val fetcherPath: String? = null,
    val restoreTrack: String? = null,
    val deleteTrack: String? = null,
    val allowInsecureHttp: Boolean = false,
    val quality: String? = null,
    val force: Boolean = false,
    val waitForLockMs: Long = 0L,
    val fetcherIdleTimeoutMs: Long = 120_000L,
    val fetcherMaxTimeoutMs: Long = 30 * 60_000L,
    val stateDir: Path? = null,
    val databasePath: Path? = null,
    val trashDir: Path? = null,
    val playlistsDir: Path? = null,
    /** Optional listener for each raw stdout line from the fetcher process (progress UI). */
    val onFetcherLine: ((String) -> Unit)? = null,
    /** Optional listener for the started fetcher process (null when it ends); used by Cancel. */
    val onFetcherProcess: ((Process?) -> Unit)? = null,
    /** Checked before/just after starting fetcher and while waiting; true aborts the fetcher phase. */
    val cancelRequested: () -> Boolean = { false },
)

fun defaultRuntimePaths(config: SpotikConfig, options: RuntimeOptions = RuntimeOptions()): RuntimePaths {
    val dataDir = SpotikPaths.ponifyDataDir
    val stateDir = options.stateDir ?: config.stateDir ?: SpotikPaths.stateDir
    val database = options.databasePath ?: SpotikPaths.database
    val trash = options.trashDir ?: SpotikPaths.trashDir
    val playlists = options.playlistsDir ?: SpotikPaths.playlistsDir
    return RuntimePaths(
        database = database,
        trashDir = trash,
        playlistsDir = playlists,
        stateDir = stateDir,
        lockFile = stateDir.resolve(SpotikPaths.SYNC_LOCK_FILE_NAME),
        logFile = stateDir.resolve(SpotikPaths.LOG_FILE_NAME),
    )
}

fun newSpotikHttpClient(): HttpClient = HttpClient(OkHttp) {
    install(HttpTimeout) {
        connectTimeoutMillis = SpotikApi.CONNECT_TIMEOUT_MS
        requestTimeoutMillis = SpotikApi.READ_TIMEOUT_MS
        socketTimeoutMillis = SpotikApi.READ_TIMEOUT_MS
    }
    engine {
        config {
            connectTimeout(SpotikApi.CONNECT_TIMEOUT_MS, TimeUnit.MILLISECONDS)
            readTimeout(SpotikApi.READ_TIMEOUT_MS, TimeUnit.MILLISECONDS)
            writeTimeout(SpotikApi.WRITE_TIMEOUT_MS, TimeUnit.MILLISECONDS)
            retryOnConnectionFailure(true)
        }
    }
}

/**
 * Full Linux sync cycle: lock → SQLite → token → health/time → strict snapshot(+exact clock replay)
 * → scanner/outbox → push → pull → trash/restore → wanted+M3U → cleanup → optional fetcher.
 */
class SpotikSyncRunner(
    private val config: SpotikConfig,
    private val paths: RuntimePaths,
    private val token: String,
    private val options: RuntimeOptions = RuntimeOptions(),
    private val nowMs: () -> Long = System::currentTimeMillis,
    private val log: (String) -> Unit = {},
    private val httpClientFactory: () -> HttpClient = ::newSpotikHttpClient,
) {
    private val nowIso get() = Hlc.format(nowMs())

    fun run(): RunOutcome {
        if (options.dryRun) {
            return SqliteSpotikStore(paths.database).use { store ->
                val hlc = restoreClock(store)
                val scanner = SpotikScanner(config.libraryRoot, paths.trashDir, nowMs, log = { msg -> log(msg) })
                val summary = scanner.scanAndApply(store, config.deviceId, hlc, dryRun = true, only = options.only)
                log(
                    "dry_run files=${summary.stats.filesScanned} cache=${summary.stats.cacheHits} " +
                        "adds=${summary.stats.adds} updates=${summary.stats.updates} deletes=${summary.stats.deletes} " +
                        "missing=${summary.stats.missingMarked} tombstones=${summary.stats.tombstoneFiles}",
                )
                RunOutcome(0, scan = summary)
            }
        }
        val lock = acquireSyncLockWithWait() ?: return RunOutcome(1)
        return lock.use {
            SqliteSpotikStore(paths.database).use { store ->
                val hlc = restoreClock(store)
                val client = httpClientFactory()
                try {
                    runBlocking { execute(store, hlc, client) }
                } finally {
                    runCatching { client.close() }
                }
            }
        }
    }

    private fun acquireSyncLockWithWait(): SyncLock? {
        val deadline = nowMs() + options.waitForLockMs.coerceAtLeast(0L)
        while (true) {
            if (options.cancelRequested()) {
                log("fetcher_cancelled while waiting for sync lock")
                return null
            }
            try {
                return SyncLock.acquire(paths.lockFile)
            } catch (e: SyncLockBusyException) {
                if (nowMs() >= deadline) {
                    log("locked ${e.message}")
                    return null
                }
                runCatching { Thread.sleep(250) }
            }
        }
    }

    private fun restoreClock(store: SqliteSpotikStore): HlcClock {
        val hlc = HlcClock(nowMs)
        hlc.restore(store.getMeta("hlc_last"), store.getMeta("hlc_offset_ms")?.toLongOrNull() ?: 0L)
        return hlc
    }

    private fun saveClock(store: SqliteSpotikStore, hlc: HlcClock) {
        val (last, offset) = hlc.lastTs to hlc.offsetMs
        val meta = LinkedHashMap<String, String>()
        if (last != null) meta["hlc_last"] = last
        meta["hlc_offset_ms"] = offset.toString()
        meta["device_id"] = config.deviceId
        meta["library_root"] = config.libraryRoot.toAbsolutePath().normalize().toString()
        runCatching { store.setMetaBatch(meta) }
    }

    private suspend fun execute(store: SqliteSpotikStore, hlc: HlcClock, client: HttpClient): RunOutcome {
        val started = nowMs()
        val api = SpotikApi(
            client = client,
            baseUrl = config.serverUrl,
            tokenProvider = { token },
            maxAttempts = 4,
            onRetry = { attempt, retryAfter -> log("retry attempt=$attempt retry_after_s=$retryAfter") },
            allowInsecureHttp = options.allowInsecureHttp,
        )
        val engine = SpotikSyncEngine(
            api = api,
            store = store,
            deviceId = config.deviceId,
            clockMs = nowMs,
            hlc = hlc,
            onWarn = { msg -> log("warn $msg") },
        )

        val health: HealthResponse
        val handshakeTime: TimeResponse
        try {
            val (h, time) = engine.handshake()
            health = h
            handshakeTime = time
            saveClock(store, hlc)
            log("handshake protocol=${h.protocolVersion} version=${h.version} server_time=${time.time}")
        } catch (e: SpotikApiException) {
            return onHandshakeFailure(store, hlc, e)
        } catch (e: Exception) {
            log("handshake_failed ${e.javaClass.simpleName}: ${e.message}")
            recordError(store, "handshake_failed: ${e.message}")
            return RunOutcome(1)
        }

        // Strict first sync before any local scan/outbox add.
        var firstInfo: FirstSyncResult? = null
        if (!store.initialized) {
            try {
                firstInfo = engine.ensureFirstSync(health.protocolVersion)
                saveClock(store, hlc)
                if (firstInfo != null) {
                    log(
                        "first_sync snapshot_tracks=${firstInfo.snapshotTracks} tombstones=${firstInfo.tombstones} " +
                            "clocks=${firstInfo.clockSource} replay_ops=${firstInfo.replayOps}",
                    )
                    firstInfo.warnings.forEach { log("warn $it") }
                }
            } catch (e: SpotikApiException) {
                if (isOffline(e)) {
                    recordError(store, "offline: ${e.message}")
                    log("offline_first_sync_deferred error=${e.code}")
                    return RunOutcome(3, offline = true)
                }
                recordError(store, "first_sync_failed: HTTP ${e.status} ${e.code}")
                log("first_sync_failed status=${e.status} code=${e.code}")
                return RunOutcome(1)
            } catch (e: Exception) {
                recordError(store, "first_sync_failed: ${e.message}")
                log("first_sync_failed ${e.javaClass.simpleName}: ${e.message}")
                return RunOutcome(1)
            }
        }

        // Explicit restore/delete mutations (public API/CLI convenience).
        options.restoreTrack?.let { key ->
            enqueueExplicitMutation(store, hlc, key, restore = true)
        }
        options.deleteTrack?.let { key ->
            enqueueExplicitMutation(store, hlc, key, restore = false)
        }

        var lastScan: ScanApplySummary? = null
        var lastPush: PushSummary? = null
        var lastPlaylist: PlaylistStats? = null
        var pulledOpsTotal = 0

        // Scan phase (all diff/outbox/local_tracks in one transaction).
        val scanOutcome = scanPhase(store, hlc, "scan")
        if (scanOutcome.first != null) return scanOutcome.first!!
        lastScan = scanOutcome.second

        // Push outbox.
        val pushOutcome = pushPhase(store, api, engine, health.protocolVersion)
        if (pushOutcome.outcome != null) return pushOutcome.outcome!!
        lastPush = pushOutcome.summary

        // Pull incremental ops and reconcile trash/restore.
        val pullOutcome = pullReconcilePhase(store, engine, hlc)
        pulledOpsTotal += pullOutcome.second
        if (pullOutcome.first != null) return pullOutcome.first!!

        // Wanted + M3U after scan/pull/trash.
        val playlistOutcome = playlistsPhase(store)
        lastPlaylist = playlistOutcome
        saveClock(store, hlc)

        // Optional fetcher followed by a second scan/push/pull pass.
        val wantFetcher = config.autoDownload || options.runFetcher
        if (wantFetcher) {
            val fetchExit = runFetcherPhase(store)
            if (fetchExit != 0) {
                if (options.runFetcher) {
                    recordError(store, "fetcher_failed: exit=$fetchExit")
                    return RunOutcome(1, scan = lastScan, playlistStats = lastPlaylist, push = lastPush)
                }
                log("warn fetcher_failed exit=$fetchExit")
            } else {
                val scan2 = scanPhase(store, hlc, "scan_after_fetch")
                if (scan2.first != null) return scan2.first!!
                lastScan = scan2.second
                val push2 = pushPhase(store, api, engine, health.protocolVersion)
                if (push2.outcome != null) return push2.outcome!!
                if (push2.summary != null) {
                    lastPush = PushSummary(
                        accepted = (lastPush?.accepted ?: 0) + push2.summary.accepted,
                        duplicates = (lastPush?.duplicates ?: 0) + push2.summary.duplicates,
                        quarantined = (lastPush?.quarantined ?: emptyList()) + push2.summary.quarantined,
                        batches = (lastPush?.batches ?: 0) + push2.summary.batches,
                    )
                }
                val pull2 = pullReconcilePhase(store, engine, hlc)
                pulledOpsTotal += pull2.second
                if (pull2.first != null) return pull2.first!!
                lastPlaylist = playlistsPhase(store)
            }
        }

        val report = SyncReport(
            protocol = health.protocolVersion,
            serverTime = handshakeTime,
            firstSync = firstInfo != null,
            snapshotTracks = firstInfo?.snapshotTracks ?: 0,
            tombstones = firstInfo?.tombstones ?: 0,
            accepted = lastPush?.accepted ?: 0,
            duplicates = lastPush?.duplicates ?: 0,
            pulledOps = pulledOpsTotal,
            cursor = store.cursor,
            warnings = firstInfo?.warnings ?: emptyList(),
            clockSource = firstInfo?.clockSource ?: "existing",
        )
        val finished = nowMs()
        store.setMetaBatch(
            mapOf(
                "last_sync_at" to Hlc.format(finished),
                "last_sync_duration_ms" to (finished - started).toString(),
                "cursor" to store.cursor.toString(),
                "pending_ops" to store.pendingOutboxCount().toString(),
                "last_error" to "",
            ),
        )
        log(
            "sync_done cursor=${store.cursor} tracks=${store.loadTracks().size} " +
                "local=${store.loadLocalTracks().size} outbox=${store.pendingOutboxCount()} " +
                "accepted=${lastPush?.accepted ?: 0} duplicates=${lastPush?.duplicates ?: 0} " +
                "quarantined=${lastPush?.quarantined?.size ?: 0} " +
                "playlists=${lastPlaylist?.let { "liked=${it.likedNewest} top=${it.top2026} wanted=${it.wanted}" } ?: "-"} " +
                "duration_ms=${finished - started}",
        )
        return RunOutcome(0, report = report, scan = lastScan, playlistStats = lastPlaylist, push = lastPush)
    }

    private fun isOffline(e: SpotikApiException): Boolean = e.status == 0 && e.code == "network"

    internal fun safeStoreError(message: String): String = SpotikLog.redact(message).take(500)

    internal fun recordError(store: SqliteSpotikStore, message: String) {
        runCatching { store.setMeta("last_error", safeStoreError(message)) }
        runCatching { store.setMeta("last_sync_at", nowIso) }
    }

    private suspend fun onHandshakeFailure(store: SqliteSpotikStore, hlc: HlcClock, e: SpotikApiException): RunOutcome {
        return if (isOffline(e)) {
            recordError(store, "offline: ${e.message}")
            log("offline error=${e.code}")
            if (store.initialized) {
                val scanner = SpotikScanner(config.libraryRoot, paths.trashDir, nowMs, log = { msg -> log(msg) })
                val scan = runCatching { scanner.scanAndApply(store, config.deviceId, hlc, false, options.only) }
                    .onFailure { log("warn offline_scan_failed ${it.message}") }.getOrNull()
                saveClock(store, hlc)
                runCatching { TrashManager(config.libraryRoot, paths.trashDir) { msg -> log(msg) }.cleanupExpired(store, nowMs()) }
                runCatching { playlistsPhase(store) }
                store.setMetaBatch(
                    mapOf(
                        "pending_ops" to store.pendingOutboxCount().toString(),
                        "last_sync_at" to nowIso,
                        "last_error" to safeStoreError("offline: ${e.message}"),
                    ),
                )
                log("sync_offline pending_ops=${store.pendingOutboxCount()}")
                return RunOutcome(3, scan = scan, offline = true)
            }
            store.setMeta("last_sync_at", nowIso)
            log("sync_offline first_sync_deferred")
            RunOutcome(3, offline = true)
        } else {
            recordError(store, "handshake_failed: HTTP ${e.status} ${e.code ?: "error"}")
            log("auth_or_http_error phase=handshake status=${e.status} code=${e.code}")
            RunOutcome(1)
        }
    }

    private fun enqueueExplicitMutation(store: SqliteSpotikStore, hlc: HlcClock, key: String, restore: Boolean) {
        val tracks = store.loadTracks()
        val track = tracks.firstOrNull { TrashManager.matchesTrackKey(it, key) }
        if (track == null) {
            log("warn mutation_track_not_found key=$key")
            return
        }
        val ts = hlc.next()
        val set = if (restore) Sets.restore() else Sets.delete()
        val op = WireOp(SpotikScanner.opId(config.deviceId, ts), config.deviceId, track.id, ts, set)
        store.enqueueOutbox(op, nowIso)
        saveClock(store, hlc)
        log("mutation_queued action=${if (restore) "restore" else "delete"} track=${track.id}")
    }

    private fun scanPhase(store: SqliteSpotikStore, hlc: HlcClock, label: String): Pair<RunOutcome?, ScanApplySummary?> {
        val scanner = SpotikScanner(config.libraryRoot, paths.trashDir, nowMs, log = { msg -> log(msg) })
        return try {
            val summary = scanner.scanAndApply(store, config.deviceId, hlc, false, options.only)
            saveClock(store, hlc)
            summary.warnings.forEach { log("warn $it") }
            log(
                "$label files=${summary.stats.filesScanned}/${summary.stats.filesFound} cache=${summary.stats.cacheHits} " +
                    "adds=${summary.stats.adds} updates=${summary.stats.updates} deletes=${summary.stats.deletes} " +
                    "missing=${summary.stats.missingMarked} tombstones=${summary.stats.tombstoneFiles} enqueued=${summary.outboxEnqueued}",
            )
            null to summary
        } catch (e: Exception) {
            recordError(store, "scan_failed: ${e.message}")
            log("scan_failed ${e.javaClass.simpleName}: ${e.message}")
            RunOutcome(1) to null
        }
    }

    private data class PushPhaseResult(val outcome: RunOutcome?, val summary: PushSummary?)

    private suspend fun pushPhase(
        store: SqliteSpotikStore,
        api: SpotikApi,
        engine: SpotikSyncEngine,
        protocol: Int,
    ): PushPhaseResult {
        val pending = store.pendingOutbox()
        if (pending.isEmpty()) return PushPhaseResult(null, PushSummary(0, 0, emptyList(), 0))
        val serverNow = engine.hlc.serverNowMs()
        val sendable = ArrayList<OutboxRow>()
        for (row in pending) {
            if (!Hlc.isWithinFutureSkew(row.ts, serverNow)) {
                log("outbox_future_skew_deferred op=${row.opId} ts=${row.ts}")
            } else {
                sendable += row
            }
        }
        if (sendable.isEmpty()) return PushPhaseResult(null, PushSummary(0, 0, emptyList(), 0))
        val pusher = OutboxPusher(api)
        return try {
            val summary = pusher.push(
                ops = sendable.map { PushOp(it.opId, it.trackId, it.ts, it.payload, null) },
                protocol = protocol,
                onAcked = { ids -> store.markOutboxAcked(ids, nowIso) },
                onQuarantined = { op, reason ->
                    store.markOutboxFailure(op.opId, reason, "failed")
                    log("op_quarantined op=${op.opId} track=${op.trackId} reason=${reason.take(180)}")
                },
                onAttempt = { ids -> store.markOutboxAttempt(ids) },
            )
            log(
                "push_done accepted=${summary.accepted} duplicates=${summary.duplicates} " +
                    "quarantined=${summary.quarantined.size} batches=${summary.batches}",
            )
            PushPhaseResult(null, summary)
        } catch (e: SpotikApiException) {
            val outcome = if (isOffline(e)) {
                recordError(store, "offline: ${e.message}")
                log("outbox_preserved pending=${store.pendingOutboxCount()} error=${e.code}")
                runCatching { playlistsPhase(store) }
                RunOutcome(3, offline = true)
            } else {
                recordError(store, "push_failed: HTTP ${e.status} ${e.code}")
                log("push_failed status=${e.status} code=${e.code}")
                RunOutcome(1)
            }
            PushPhaseResult(outcome, null)
        } catch (e: Exception) {
            recordError(store, "push_failed: ${e.message}")
            log("push_failed ${e.javaClass.simpleName}: ${e.message}")
            PushPhaseResult(RunOutcome(1), null)
        }
    }

    private suspend fun pullReconcilePhase(
        store: SqliteSpotikStore,
        engine: SpotikSyncEngine,
        hlc: HlcClock,
    ): Pair<RunOutcome?, Int> {
        return try {
            val pulled = engine.pull()
            saveClock(store, hlc)
            val now = nowMs()
            val trash = TrashManager(config.libraryRoot, paths.trashDir) { msg -> log(msg) }
            val restored = trash.applyRestores(store, now)
            val cleaned = trash.cleanupExpired(store, now)
            val trashed = trash.applyTombstones(store, now, options.only)
            log("pull_done ops=${pulled.pulledOps} pages=${pulled.pages} cursor=${pulled.cursor} trashed=$trashed restored=$restored cleaned=$cleaned")
            null to pulled.pulledOps
        } catch (e: SpotikApiException) {
            val outcome = if (isOffline(e)) {
                recordError(store, "offline: ${e.message}")
                log("pull_offline error=${e.code}")
                runCatching { playlistsPhase(store) }
                RunOutcome(3, offline = true)
            } else {
                recordError(store, "pull_failed: HTTP ${e.status} ${e.code}")
                log("pull_failed status=${e.status} code=${e.code}")
                RunOutcome(1)
            }
            outcome to 0
        } catch (e: Exception) {
            recordError(store, "pull_failed: ${e.message}")
            log("pull_failed ${e.javaClass.simpleName}: ${e.message}")
            RunOutcome(1) to 0
        }
    }

    private fun playlistsPhase(store: SqliteSpotikStore): PlaylistStats? {
        return try {
            val tracks = store.loadTracks()
            val prev = store.loadWanted().associateBy { it.trackId }
            val playlistDir = config.libraryRoot.resolve(".ponify").resolve("playlists")
            val wantedJson = paths.playlistsDir.resolve("wanted.json")
            val result = SpotikPlaylistWriter.generate(tracks, config.libraryRoot, playlistDir, wantedJson, prev, writePlaylists = options.writeM3u)
            store.replaceWanted(result.wantedRows)
            log(
                "playlists_written liked_newest=${result.stats.likedNewest} liked_oldest=${result.stats.likedOldest} " +
                    "top_2026=${result.stats.top2026} wanted=${result.stats.wanted} local_active=${result.stats.localActive}",
            )
            result.stats
        } catch (e: Exception) {
            log("warn playlists_failed ${e.javaClass.simpleName}: ${e.message}")
            null
        }
    }

    private fun runFetcherPhase(store: SqliteSpotikStore): Int {
        val rawExe = options.fetcherPath ?: config.fetcherPath ?: "ponify-fetcher"
        val exe = SpotikConfigLoader.expandFetcherPath(rawExe)
        if (options.cancelRequested()) {
            log("fetcher_cancelled before start")
            return 130
        }
        val snapshotPath = paths.stateDir.resolve("fetcher-snapshot.json")
        return try {
            Files.createDirectories(paths.stateDir)
            val snapshot = Snapshot(store.cursor, store.loadTracks())
            SpotikPlaylistWriter.atomicWrite(
                snapshotPath,
                SpotikStorageJson.encodeToString(Snapshot.serializer(), snapshot) + "\n",
            )
            val command = ArrayList<String>()
            command += exe
            command += listOf(
                "sync",
                "--snapshot", snapshotPath.toString(),
                "--library", config.libraryRoot.toAbsolutePath().normalize().toString(),
                "--state", paths.stateDir.resolve("fetcher-state.json").toString(),
            )
            options.only?.let { command += listOf("--only", it) }
            options.quality?.takeIf { it.isNotBlank() }?.let { command += listOf("--quality", it) }
            if (options.force) command += "--force"
            log("fetcher_run only=${options.only ?: "-"} quality=${options.quality ?: "-"} force=${options.force}")
            if (options.cancelRequested()) {
                log("fetcher_cancelled before start")
                return 130
            }
            val pb = ProcessBuilder(command)
            pb.directory(config.libraryRoot.toFile().takeIf { it.isDirectory } ?: paths.stateDir.toFile())
            pb.environment().remove("PONIFY_TOKEN")
            pb.redirectErrorStream(true)
            val process = try {
                pb.start()
            } catch (e: Exception) {
                log("warn fetcher_start_failed ${e.javaClass.simpleName}: ${e.message}")
                return 1
            }
            options.onFetcherProcess?.invoke(process)
            if (options.cancelRequested()) {
                killProcessTree(process)
            }
            try {
                process.outputStream.close()
                val startedAt = nowMs()
                val lastOutputAt = AtomicLong(startedAt)
                val readerThread = Thread {
                    runCatching {
                        BufferedReader(InputStreamReader(process.inputStream, Charsets.UTF_8)).use { reader ->
                            while (true) {
                                val line = reader.readLine() ?: break
                                lastOutputAt.set(nowMs())
                                runCatching { options.onFetcherLine?.invoke(line) }
                                log("fetcher ${line.take(1000)}")
                            }
                        }
                    }
                }.apply { isDaemon = true; start() }

                val idleLimitMs = options.fetcherIdleTimeoutMs.coerceAtLeast(100L)
                val maxLimitMs = options.fetcherMaxTimeoutMs.coerceAtLeast(idleLimitMs)
                while (process.isAlive) {
                    if (options.cancelRequested()) {
                        killProcessTree(process)
                        readerThread.join(2000)
                        log("fetcher_cancelled")
                        return 130
                    }
                    val now = nowMs()
                    val idleMs = now - lastOutputAt.get()
                    if (idleMs > idleLimitMs) {
                        killProcessTree(process)
                        readerThread.join(2000)
                        log("warn fetcher_timeout idle_ms=$idleMs")
                        return 1
                    }
                    if (now - startedAt > maxLimitMs) {
                        killProcessTree(process)
                        readerThread.join(2000)
                        log("warn fetcher_timeout max_ms=${now - startedAt}")
                        return 1
                    }
                    process.waitFor(250, TimeUnit.MILLISECONDS)
                }
                readerThread.join(2000)
                if (options.cancelRequested()) {
                    log("fetcher_cancelled")
                    return 130
                }
                val code = process.exitValue()
                log("fetcher_exit code=$code")
                runCatching { options.onFetcherLine?.invoke("fetcher_exit code=$code") }
                code
            } finally {
                options.onFetcherProcess?.invoke(null)
            }
        } catch (e: Exception) {
            log("warn fetcher_failed ${e.javaClass.simpleName}: ${e.message}")
            1
        }
    }

    private fun killProcessTree(process: Process) {
        val descendants = runCatching { process.toHandle().descendants().toList() }.getOrDefault(emptyList())
        descendants.forEach { runCatching { it.destroyForcibly() } }
        runCatching { process.destroyForcibly() }
    }
}
