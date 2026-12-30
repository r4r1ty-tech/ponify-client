package com.varuna.rustify.spotik.core

import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths

/** Raw `~/.config/ponify/config.json` shape. Secrets (bearer tokens) are never stored here. */
@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class SpotikConfigFile(
    @SerialName("server_url") val serverUrl: String? = null,
    @SerialName("base_url") val baseUrl: String? = null,
    @SerialName("device_id") val deviceId: String? = null,
    @SerialName("library_root") val libraryRoot: String? = null,
    @SerialName("token_file") val tokenFile: String? = null,
    @SerialName("auto_download") val autoDownload: Boolean = false,
    @SerialName("fetcher_path") val fetcherPath: String? = null,
    val state: String? = null,
    @SerialName("interval_seconds") val intervalSeconds: Long? = null,
    /** UI scale override for the desktop window (0/absent = auto: niri IPC scale, AWT, env). */
    @SerialName("ui_scale") val uiScale: Double? = null,
)

/** Resolved runtime configuration (paths expanded, validated where possible). */
data class SpotikConfig(
    val serverUrl: String,
    val deviceId: String,
    val libraryRoot: Path,
    val tokenFile: Path,
    val autoDownload: Boolean,
    val fetcherPath: String?,
    val stateDir: Path?,
    val intervalSeconds: Long?,
    val configPath: Path?,
)

object SpotikConfigLoader {
    private val configJson = Json {
        ignoreUnknownKeys = true
        explicitNulls = false
        isLenient = false
    }
    private val deviceIdRegex = Regex("^[A-Za-z0-9_.-]{1,64}$")

    fun defaultLibraryRoot(): Path =
        Paths.get(System.getProperty("user.home").orEmpty(), "Music", "Ponify")

    /** Expand `~/` for executable paths; bare names stay bare so ProcessBuilder/PATH lookup works. */
    fun expandFetcherPath(raw: String): String {
        val trimmed = raw.trim()
        return if (trimmed == "~" || trimmed.startsWith("~/")) expandPath(trimmed).toString() else trimmed
    }

    fun expandPath(raw: String, baseDir: Path? = null): Path {
        val trimmed = raw.trim()
        val replaced = when {
            trimmed == "~" -> System.getProperty("user.home").orEmpty()
            trimmed.startsWith("~/") -> Paths.get(System.getProperty("user.home").orEmpty(), trimmed.substring(2)).toString()
            else -> trimmed
        }
        val p = Paths.get(replaced)
        return if (p.isAbsolute || baseDir == null) p.normalize() else baseDir.resolve(p).normalize()
    }

    fun parse(text: String, sourcePath: Path? = null): SpotikConfigFile =
        configJson.decodeFromString(SpotikConfigFile.serializer(), text)

    /** Parse raw config, returning partial values (CLI flags may override missing server/device). */
    fun readFile(path: Path): SpotikConfigFile {
        if (!Files.isRegularFile(path)) throw ConfigException("config file not found: $path")
        val text = try {
            Files.readString(path)
        } catch (e: Exception) {
            throw ConfigException("cannot read config $path: ${e.message}")
        }
        return try {
            parse(text, path)
        } catch (e: Exception) {
            throw ConfigException("invalid config JSON $path: ${e.message}")
        }
    }

    fun resolve(
        file: SpotikConfigFile,
        configPath: Path?,
        serverOverride: String? = null,
        deviceIdOverride: String? = null,
        libraryOverride: Path? = null,
        tokenFileOverride: Path? = null,
        stateDirOverride: Path? = null,
        fetcherOverride: String? = null,
        allowInsecureHttp: Boolean = false,
    ): SpotikConfig {
        val baseDir = configPath?.toAbsolutePath()?.parent
        val server = (serverOverride ?: file.serverUrl ?: file.baseUrl ?: "").trim()
        if (server.isEmpty()) throw ConfigException("server_url is not configured (use --server or config.json)")
        try {
            SpotikApi.validateBaseUrl(server, allowInsecureHttp)
        } catch (e: IllegalArgumentException) {
            throw ConfigException(e.message ?: "invalid server_url")
        }
        val deviceId = (deviceIdOverride ?: file.deviceId ?: "").trim()
        if (deviceId.isEmpty()) throw ConfigException("device_id is not configured (use --device-id or config.json)")
        if (!deviceIdRegex.matches(deviceId)) throw ConfigException("invalid device_id: $deviceId")
        val tokenFile = tokenFileOverride
            ?: file.tokenFile?.takeIf { it.isNotBlank() }?.let { expandPath(it, baseDir) }
            ?: SpotikPaths.tokenFile
        val libraryRoot = libraryOverride
            ?: file.libraryRoot?.takeIf { it.isNotBlank() }?.let { expandPath(it, baseDir) }
            ?: defaultLibraryRoot()
        val stateDir = stateDirOverride
            ?: file.state?.takeIf { it.isNotBlank() }?.let { expandPath(it, baseDir) }
        val fetcherPath = (fetcherOverride ?: file.fetcherPath?.takeIf { it.isNotBlank() })
            ?.let { expandFetcherPath(it) }
        val interval = file.intervalSeconds?.takeIf { it > 0 }
        return SpotikConfig(
            serverUrl = server,
            deviceId = deviceId,
            libraryRoot = libraryRoot,
            tokenFile = tokenFile,
            autoDownload = file.autoDownload,
            fetcherPath = fetcherPath,
            stateDir = stateDir,
            intervalSeconds = interval,
            configPath = configPath,
        )
    }

    /** Convenience for tests/tools: load config file and resolve without CLI overrides. */
    fun load(path: Path = SpotikPaths.configFile, allowInsecureHttp: Boolean = false): SpotikConfig =
        resolve(readFile(path), path, allowInsecureHttp = allowInsecureHttp)
}

class ConfigException(message: String) : Exception(message)
