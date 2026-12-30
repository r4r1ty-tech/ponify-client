package com.varuna.rustify.spotik.core

import io.ktor.client.HttpClient
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.builtins.ListSerializer
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths
import java.nio.file.StandardOpenOption
import java.time.Instant

data class CliOutcome(val exitCode: Int, val report: SyncReport? = null)

/**
 * Headless `Ponify --ponify-sync` entry point for systemd timers and tests.
 *
 * Production usage:
 *   Ponify --ponify-sync --config ~/.config/ponify/config.json [--token-file PATH] [--once|--watch]
 *          [--dry-run] [--only TRACK_ID|ISRC] [--library PATH] [--server URL] [--device-id ID]
 *          [--fetcher PATH] [--run-fetcher] [--restore TRACK] [--delete TRACK]
 *
 * Test-only legacy spike options (`--legacy-in-memory --base-url --ops-file --state-out`) are kept
 * for the in-memory contract tests and never run without the explicit `--legacy-in-memory` flag.
 * Tokens are read only from a 0600 file, never from argv, config or SQLite.
 */
object SpotikSyncCli {
    data class Options(
        // Legacy spike options.
        val baseUrl: String? = null,
        val deviceId: String? = null,
        val tokenFile: Path? = null,
        val opsFile: Path? = null,
        val stateOut: Path? = null,
        // Production options.
        val configFile: Path? = null,
        val server: String? = null,
        val libraryRoot: Path? = null,
        val only: String? = null,
        val once: Boolean = true,
        val watch: Boolean = false,
        val dryRun: Boolean = false,
        val runFetcher: Boolean = false,
        val fetcherPath: String? = null,
        val allowInsecureHttp: Boolean = false,
        val stateDir: Path? = null,
        val databasePath: Path? = null,
        val trashDir: Path? = null,
        val playlistsDir: Path? = null,
        val restoreTrack: String? = null,
        val deleteTrack: String? = null,
        /** Explicit opt-in to the legacy in-memory spike store (tests only). */
        val legacyInMemory: Boolean = false,
    )

    data object HelpRequested : RuntimeException()

    private val usage = """
        Ponify headless sync:
          Ponify --ponify-sync --config ~/.config/ponify/config.json
            [--server URL] [--device-id ID] [--library PATH] [--token-file PATH]
            [--once | --watch] [--dry-run] [--only TRACK_ID|ISRC]
            [--fetcher PATH] [--run-fetcher] [--restore TRACK_ID|ISRC] [--delete TRACK_ID|ISRC]
        Tests only (in-memory legacy spike): --legacy-in-memory --base-url URL --device-id ID [--ops-file FILE] [--state-out FILE]
        Exit codes: 0 ok, 1 sync error, 2 config/token/args, 3 offline.
    """.trimIndent()

    fun parse(args: Array<String>): Options {
        var baseUrl: String? = null
        var deviceId: String? = null
        var tokenFile: Path? = null
        var opsFile: Path? = null
        var stateOut: Path? = null
        var configFile: Path? = null
        var server: String? = null
        var libraryRoot: Path? = null
        var only: String? = null
        var watch = false
        var dryRun = false
        var runFetcher = false
        var fetcherPath: String? = null
        var allowInsecure = false
        var stateDir: Path? = null
        var databasePath: Path? = null
        var trashDir: Path? = null
        var playlistsDir: Path? = null
        var restoreTrack: String? = null
        var deleteTrack: String? = null
        var legacyInMemory = false

        var i = 0
        while (i < args.size) {
            val raw = args[i]
            if (!raw.startsWith("--") && raw != "-h") throw IllegalArgumentException("unknown argument: $raw")
            if (raw == "--help" || raw == "-h") {
                println(usage)
                throw HelpRequested
            }
            val key = raw.substringBefore('=')
            val inline = if (raw.contains('=')) raw.substringAfter('=') else null
            fun next(): String {
                if (inline != null) {
                    if (inline.isEmpty()) throw IllegalArgumentException("empty value for $key")
                    return inline
                }
                if (i + 1 >= args.size) throw IllegalArgumentException("missing value for $key")
                i += 1
                return args[i]
            }
            when (key) {
                "--base-url" -> baseUrl = next()
                "--server" -> server = next()
                "--device-id" -> deviceId = next()
                "--token-file" -> tokenFile = Paths.get(next())
                "--ops-file" -> opsFile = Paths.get(next())
                "--state-out" -> stateOut = Paths.get(next())
                "--config" -> configFile = Paths.get(next())
                "--library", "--library-root" -> libraryRoot = Paths.get(next())
                "--only" -> only = next()
                "--fetcher" -> fetcherPath = next()
                "--restore" -> restoreTrack = next()
                "--delete" -> deleteTrack = next()
                "--once" -> { watch = false; if (inline != null) throw IllegalArgumentException("--once takes no value") }
                "--watch" -> { watch = true; if (inline != null) throw IllegalArgumentException("--watch takes no value") }
                "--dry-run" -> { dryRun = true; if (inline != null) throw IllegalArgumentException("--dry-run takes no value") }
                "--run-fetcher" -> { runFetcher = true; if (inline != null) throw IllegalArgumentException("--run-fetcher takes no value") }
                "--allow-insecure-http" -> { allowInsecure = true; if (inline != null) throw IllegalArgumentException("--allow-insecure-http takes no value") }
                "--legacy-in-memory" -> { legacyInMemory = true; if (inline != null) throw IllegalArgumentException("--legacy-in-memory takes no value") }
                else -> throw IllegalArgumentException("unknown argument: $key")
            }
            i += 1
        }
        return Options(
            baseUrl = baseUrl,
            deviceId = deviceId,
            tokenFile = tokenFile,
            opsFile = opsFile,
            stateOut = stateOut,
            configFile = configFile,
            server = server,
            libraryRoot = libraryRoot,
            only = only,
            once = !watch,
            watch = watch,
            dryRun = dryRun,
            runFetcher = runFetcher,
            fetcherPath = fetcherPath,
            allowInsecureHttp = allowInsecure,
            stateDir = stateDir,
            databasePath = databasePath,
            trashDir = trashDir,
            playlistsDir = playlistsDir,
            restoreTrack = restoreTrack,
            deleteTrack = deleteTrack,
            legacyInMemory = legacyInMemory,
        )
    }

    private fun isLegacy(options: Options): Boolean =
        options.legacyInMemory && options.baseUrl != null && options.server == null &&
            options.configFile == null && options.libraryRoot == null && !options.dryRun &&
            options.only == null && !options.runFetcher && options.restoreTrack == null &&
            options.deleteTrack == null && options.stateDir == null && options.databasePath == null &&
            options.trashDir == null && options.playlistsDir == null && !options.watch

    // --- Legacy spike path (in-memory store; used by LiveContractTest) -------------------------

    fun run(options: Options, log: (String) -> Unit = { println(it) }): SyncReport {
        if (isLegacy(options)) return runLegacy(options, log)
        val outcome = execute(options, log)
        if (outcome.exitCode != 0) {
            throw IllegalStateException("ponify-sync failed with exit code ${outcome.exitCode}")
        }
        return outcome.report ?: SyncReport(
            protocol = 1, serverTime = TimeResponse(Hlc.format(spotikNowMs()), spotikNowMs()),
            firstSync = false, snapshotTracks = 0, tombstones = 0, accepted = 0, duplicates = 0,
            pulledOps = 0, cursor = 0,
        )
    }

    private fun runLegacy(options: Options, log: (String) -> Unit): SyncReport {
        val tokenFile = options.tokenFile ?: SpotikPaths.tokenFile
        val token = TokenStore.readTokenFile(tokenFile)
        val deviceId = options.deviceId ?: throw IllegalArgumentException("--device-id is required")
        val baseUrl = options.baseUrl ?: throw IllegalArgumentException("--base-url is required")
        // Validate before logging: the URL must never be echoed if it contains userinfo.
        SpotikApi.validateBaseUrl(baseUrl, options.allowInsecureHttp)
        log(SpotikLog.line("start device=$deviceId server=$baseUrl token=${TokenStore.fingerprint(token)}"))
        val client = HttpClient(io.ktor.client.engine.okhttp.OkHttp) {
            install(io.ktor.client.plugins.HttpTimeout) {
                requestTimeoutMillis = SpotikApi.READ_TIMEOUT_MS
                connectTimeoutMillis = SpotikApi.CONNECT_TIMEOUT_MS
                socketTimeoutMillis = SpotikApi.READ_TIMEOUT_MS
            }
        }
        try {
            val api = SpotikApi(client, baseUrl, { TokenStore.readTokenFile(tokenFile) }, allowInsecureHttp = options.allowInsecureHttp)
            val store = InMemorySpotikStore()
            val engine = SpotikSyncEngine(api, store, deviceId, System::currentTimeMillis)
            val outbox = options.opsFile?.let { path ->
                val text = Files.readString(path)
                SpotikJson.decodeFromString(ListSerializer(WireOp.serializer()), text)
            } ?: emptyList()
            val report = runBlocking { engine.syncNow(outbox) }
            log(SpotikLog.line("sync_done ${SpotikLog.reportJson(report)}"))
            options.stateOut?.let { path ->
                val snapshot = SpotikStorageJson.encodeToString(
                    Snapshot.serializer(),
                    Snapshot(seq = store.cursor, tracks = store.tracks.values.toList()),
                )
                path.toAbsolutePath().parent?.let { Files.createDirectories(it) }
                Files.writeString(path, snapshot)
                log(SpotikLog.line("state_written path=$path tracks=${store.tracks.size} cursor=${store.cursor}"))
            }
            return report
        } finally {
            client.close()
        }
    }

    // --- Production path ------------------------------------------------------------------------

    fun execute(options: Options, log: (String) -> Unit = { println(it) }): CliOutcome {
        if (isLegacy(options)) {
            return try {
                CliOutcome(0, runLegacy(options, log))
            } catch (e: SpotikApiException) {
                log(SpotikLog.line("failed status=${e.status} code=${e.code}: ${e.message}"))
                CliOutcome(if (e.status == 0) 3 else 1)
            } catch (e: IllegalArgumentException) {
                log(SpotikLog.line("config_error: ${e.message}"))
                CliOutcome(2)
            } catch (e: IllegalStateException) {
                log(SpotikLog.line("config_error: ${e.message}"))
                CliOutcome(2)
            } catch (e: Exception) {
                log(SpotikLog.line("failed ${e.javaClass.simpleName}: ${e.message}"))
                CliOutcome(1)
            }
        }
        return executeProduction(options, log)
    }

    private fun executeProduction(options: Options, log: (String) -> Unit): CliOutcome {
        val configFile: Path?
        val rawConfig: SpotikConfigFile
        val config: SpotikConfig
        val token: String
        try {
            configFile = when {
                options.configFile != null -> options.configFile
                Files.isRegularFile(SpotikPaths.configFile) -> SpotikPaths.configFile
                else -> null
            }
            rawConfig = if (configFile != null) SpotikConfigLoader.readFile(configFile) else SpotikConfigFile()
            config = SpotikConfigLoader.resolve(
                file = rawConfig,
                configPath = configFile,
                serverOverride = options.server ?: options.baseUrl,
                deviceIdOverride = options.deviceId,
                libraryOverride = options.libraryRoot,
                tokenFileOverride = options.tokenFile,
                stateDirOverride = options.stateDir,
                fetcherOverride = options.fetcherPath,
                allowInsecureHttp = options.allowInsecureHttp,
            )
            token = TokenStore.readTokenFile(config.tokenFile)
        } catch (e: ConfigException) {
            val line = SpotikLog.line("config_error: ${e.message}")
            log(line)
            return CliOutcome(2)
        } catch (e: IllegalArgumentException) {
            val line = SpotikLog.line("config_error: ${e.message}")
            log(line)
            return CliOutcome(2)
        } catch (e: IllegalStateException) {
            val line = SpotikLog.line("config_error: ${e.message}")
            log(line)
            return CliOutcome(2)
        } catch (e: Exception) {
            val line = SpotikLog.line("config_error: ${e.javaClass.simpleName}: ${e.message}")
            log(line)
            return CliOutcome(2)
        }

        val runtimeOptions = RuntimeOptions(
            dryRun = options.dryRun,
            only = options.only,
            runFetcher = options.runFetcher,
            fetcherPath = options.fetcherPath,
            restoreTrack = options.restoreTrack,
            deleteTrack = options.deleteTrack,
            allowInsecureHttp = options.allowInsecureHttp,
            stateDir = options.stateDir,
            databasePath = options.databasePath,
            trashDir = options.trashDir,
            playlistsDir = options.playlistsDir,
        )
        val paths = defaultRuntimePaths(config, runtimeOptions)
        val emit: (String) -> Unit = { raw ->
            val line = SpotikLog.line(raw)
            log(line)
            appendLogFile(paths.logFile, line)
        }
        emit(
            "start device=${config.deviceId} server=${config.serverUrl} library=${config.libraryRoot} " +
                "config=${configFile ?: "-"} token=${TokenStore.fingerprint(token)}",
        )

        fun runOne(): CliOutcome {
            return try {
                val currentToken = TokenStore.readTokenFile(config.tokenFile)
                val runner = SpotikSyncRunner(
                    config = config,
                    paths = paths,
                    token = currentToken,
                    options = runtimeOptions,
                    log = emit,
                )
                val outcome = runner.run()
                CliOutcome(outcome.exitCode, outcome.report)
            } catch (e: IllegalArgumentException) {
                emit("config_error: ${e.message}")
                CliOutcome(2)
            } catch (e: IllegalStateException) {
                emit("config_error: ${e.message}")
                CliOutcome(2)
            } catch (e: SpotikApiException) {
                if (e.status == 0) {
                    emit("offline error=${e.code}: ${e.message}")
                    CliOutcome(3)
                } else {
                    emit("failed status=${e.status} code=${e.code}: ${e.message}")
                    CliOutcome(1)
                }
            } catch (e: Exception) {
                emit("failed ${e.javaClass.simpleName}: ${e.message}")
                CliOutcome(1)
            }
        }

        if (!options.watch) return runOne()
        val intervalSeconds = config.intervalSeconds
            ?: System.getenv("PONIFY_SYNC_INTERVAL_SECONDS")?.toLongOrNull()?.takeIf { it > 0 }
            ?: 300L
        var last = CliOutcome(0)
        while (true) {
            last = runOne()
            emit("watch_sleep interval_s=$intervalSeconds")
            try {
                Thread.sleep(intervalSeconds * 1000L)
            } catch (e: InterruptedException) {
                Thread.currentThread().interrupt()
                break
            }
        }
        return last
    }

    private fun appendLogFile(path: Path?, line: String) {
        if (path == null) return
        try {
            val parent = path.toAbsolutePath().parent ?: return
            Files.createDirectories(parent)
            runCatching {
                if (Files.isRegularFile(path) && Files.size(path) > 5L * 1024 * 1024) {
                    val rotated = path.resolveSibling(path.fileName.toString() + ".1")
                    Files.move(path, rotated, java.nio.file.StandardCopyOption.REPLACE_EXISTING)
                }
            }
            val timestamp = Instant.ofEpochMilli(System.currentTimeMillis()).toString()
            Files.writeString(
                path,
                "$timestamp $line\n",
                Charsets.UTF_8,
                StandardOpenOption.CREATE,
                StandardOpenOption.APPEND,
            )
        } catch (_: Exception) {
            // Logging must never break sync.
        }
    }

    fun main(args: Array<String>) {
        try {
            val options = parse(args)
            val outcome = execute(options) { line -> println(line) }
            if (outcome.exitCode != 0) kotlin.system.exitProcess(outcome.exitCode)
        } catch (_: HelpRequested) {
            // Help already printed.
        } catch (e: IllegalArgumentException) {
            System.err.println(SpotikLog.line("config_error: ${e.message}"))
            kotlin.system.exitProcess(2)
        } catch (e: ConfigException) {
            System.err.println(SpotikLog.line("config_error: ${e.message}"))
            kotlin.system.exitProcess(2)
        } catch (e: Exception) {
            System.err.println(SpotikLog.line("failed ${e.javaClass.simpleName}: ${e.message}"))
            kotlin.system.exitProcess(1)
        }
    }
}
