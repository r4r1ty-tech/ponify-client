package com.varuna.rustify.ponify

import android.content.Context
import android.content.pm.ApplicationInfo
import com.varuna.rustify.platform.httpClient
import com.varuna.rustify.ponify.download.PonifyDownloadRuntime
import com.varuna.rustify.spotik.core.AndroidSqliteSpotikStore
import com.varuna.rustify.spotik.core.SpotikStore
import io.ktor.client.HttpClient
import kotlinx.coroutines.sync.Mutex
import java.io.File
import java.net.URI

/**
 * Shared process-wide singletons for the Android Ponify stack:
 * one SQLite v4 database (`filesDir/ponify/ponify.sqlite`), one [libraryMutex] (single writer),
 * one Keystore-backed [AndroidPonifyAccountStore], and explicit wiring into [PonifyDownloadRuntime].
 */
object PonifyRuntime {
    const val PONIFY_DIR_NAME = "ponify"
    const val DB_FILE_NAME = "ponify.sqlite"
    const val TRASH_DIR_NAME = "trash"
    const val PLAYLISTS_DIR_NAME = "playlists"
    const val DEFAULT_SERVER_URL = "https://player.r4r1ty.fun"

    /** Process-wide single-writer mutex guarding SQLite + MediaStore mutations. */
    val libraryMutex: Mutex = Mutex()

    private val initLock = Any()

    @Volatile
    private var accountStoreInstance: AndroidPonifyAccountStore? = null

    @Volatile
    private var storeInstance: AndroidSqliteSpotikStore? = null

    @Volatile
    private var downloadRuntimeInstalled: Boolean = false

    @Volatile
    private var bridgeInstance: AndroidPonifyBridge? = null

    fun ponifyDir(context: Context): File =
        File(context.applicationContext.filesDir, PONIFY_DIR_NAME)

    fun dbFile(context: Context): File =
        File(ponifyDir(context), DB_FILE_NAME)

    fun trashDir(context: Context): File =
        File(ponifyDir(context), TRASH_DIR_NAME)

    fun playlistsDir(context: Context): File =
        File(ponifyDir(context), PLAYLISTS_DIR_NAME)

    fun accountStore(context: Context): AndroidPonifyAccountStore {
        accountStoreInstance?.let { return it }
        return synchronized(initLock) {
            accountStoreInstance ?: AndroidPonifyAccountStore(context.applicationContext)
                .also { accountStoreInstance = it }
        }
    }

    /**
     * Opens (lazily) the single `filesDir/ponify/ponify.sqlite` v4 store and registers it with
     * [PonifyDownloadRuntime] so WorkManager downloads and UI share the exact same database.
     */
    fun store(context: Context): SpotikStore {
        val app = context.applicationContext
        storeInstance?.let { existing ->
            ensureDownloadRuntimeLocked(app, existing)
            return existing
        }
        return synchronized(initLock) {
            storeInstance ?: run {
                val file = dbFile(app)
                file.parentFile?.mkdirs()
                AndroidSqliteSpotikStore(app, file.absolutePath).also { created ->
                    storeInstance = created
                    ensureDownloadRuntimeLocked(app, created)
                }
            }
        }
    }

    fun ensureDownloadRuntime(context: Context): PonifyDownloadRuntime {
        val app = context.applicationContext
        val s = store(app)
        return PonifyDownloadRuntime.get(
            context = app,
            storeOverride = s,
            deviceIdProvider = { resolveDeviceId(app, s) },
        )
    }

    /** Process-wide singleton [AndroidPonifyBridge] shared by UI and [PonifyConnectWakeService]. */
    fun bridge(context: Context): AndroidPonifyBridge {
        bridgeInstance?.let { return it }
        return synchronized(initLock) {
            bridgeInstance ?: AndroidPonifyBridge(context.applicationContext)
                .also { bridgeInstance = it }
        }
    }

    private fun ensureDownloadRuntimeLocked(app: Context, store: SpotikStore) {
        if (!downloadRuntimeInstalled) {
            PonifyDownloadRuntime.install(
                context = app,
                store = store,
                deviceIdProvider = { resolveDeviceId(app, store) },
            )
            downloadRuntimeInstalled = true
        }
    }

    fun resolveDeviceId(context: Context, store: SpotikStore? = storeInstance): String? {
        val fromPrefs = accountStore(context).deviceId.takeIf { it.isNotBlank() }
        if (fromPrefs != null) return fromPrefs
        return runCatching { store?.getMeta("device_id") }.getOrNull()?.takeIf { it.isNotBlank() }
    }

    fun isDebugBuild(context: Context): Boolean =
        (context.applicationContext.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0

    /**
     * Allows cleartext HTTP strictly in debug builds for loopback/emulator hosts
     * (`localhost`, `127.0.0.1`, `::1`, `10.0.2.2`). Production hosts always require HTTPS.
     */
    fun allowInsecureHttp(url: String, debugBuild: Boolean = false): Boolean {
        if (!debugBuild) return false
        val trimmed = url.trim()
        if (!trimmed.startsWith("http://", ignoreCase = true)) return false
        val host = runCatching { URI(trimmed).host?.lowercase()?.removePrefix("[")?.removeSuffix("]") }
            .getOrNull() ?: return false
        return host == "localhost" || host == "127.0.0.1" || host == "::1" || host == "10.0.2.2"
    }

    fun newHttpClient(): HttpClient = httpClient {
        expectSuccess = false
    }
}
