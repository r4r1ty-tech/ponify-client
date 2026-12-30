package com.varuna.rustify.ponify

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.ServiceInfo
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.ForegroundInfo
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.varuna.rustify.spotik.core.OutboxPusher
import com.varuna.rustify.spotik.core.PushOp
import com.varuna.rustify.spotik.core.SpotikApi
import com.varuna.rustify.spotik.core.SpotikApiException
import com.varuna.rustify.spotik.core.SpotikLog
import com.varuna.rustify.spotik.core.SpotikStore
import com.varuna.rustify.spotik.core.SpotikSyncEngine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Instant
import java.util.concurrent.TimeUnit

/** Result of one Android Ponify sync pass. */
sealed interface PonifySyncRunOutcome {
    data class Success(val syncedAtIso: String, val pulledOps: Int, val pushedOps: Int) : PonifySyncRunOutcome
    data class RateLimited(val retryAfterSeconds: Long) : PonifySyncRunOutcome
    data class AuthError(val status: Int, val message: String) : PonifySyncRunOutcome
    data class NotConfigured(val reason: String) : PonifySyncRunOutcome
    data class Failed(val message: String) : PonifySyncRunOutcome
}

/**
 * Shared sync runner invoked by both [PonifySyncWorker] and foreground `AndroidPonifyBridge.syncNow`.
 * Always serializes SQLite/MediaStore writes with [libraryMutex] and honours `429 Retry-After`.
 */
object PonifyAndroidSyncExecutor {
    private const val TAG = "PonifySync"
    const val META_RETRY_AFTER_UNTIL_MS = "retry_after_until_ms"
    const val META_LAST_SYNC_AT = "last_sync_at"
    const val META_LAST_ERROR = "last_error"
    const val MIN_RETRY_AFTER_SEC = 10L
    const val MAX_RETRY_AFTER_SEC = 3_600L

    fun clampRetryAfterSeconds(rawSeconds: Long?): Long =
        (rawSeconds ?: 30L).coerceIn(MIN_RETRY_AFTER_SEC, MAX_RETRY_AFTER_SEC)

    suspend fun runOnce(
        context: Context,
        store: SpotikStore = PonifyRuntime.store(context),
        accountStore: AndroidPonifyAccountStore = PonifyRuntime.accountStore(context),
        libraryMutex: Mutex = PonifyRuntime.libraryMutex,
        writeM3u: Boolean = true,
        scanLocal: Boolean = true,
        nowMs: () -> Long = System::currentTimeMillis,
    ): PonifySyncRunOutcome {
        val serverUrl = accountStore.serverUrl.trim()
        if (serverUrl.isEmpty()) return PonifySyncRunOutcome.NotConfigured("server URL is not configured")
        val deviceId = accountStore.deviceId.trim().ifEmpty { "android" }
        val token = accountStore.getToken() ?: return PonifySyncRunOutcome.NotConfigured("token is not saved")
        SpotikLog.registerSecret(token)

        val retryUntil = store.getMeta(META_RETRY_AFTER_UNTIL_MS)?.toLongOrNull() ?: 0L
        val currentMs = nowMs()
        if (retryUntil > currentMs) {
            val waitSec = clampRetryAfterSeconds((retryUntil - currentMs + 999L) / 1000L)
            return PonifySyncRunOutcome.RateLimited(waitSec)
        }

        if (scanLocal) {
            runCatching { PonifyLocalLibraryScanner.scanAndReconcile(context, store, libraryMutex) }
                .onFailure { Log.w(TAG, "local scan failed: ${it.javaClass.simpleName}") }
        }

        val allowInsecure = PonifyRuntime.allowInsecureHttp(serverUrl, PonifyRuntime.isDebugBuild(context))
        val client = PonifyRuntime.newHttpClient()
        try {
            val api = SpotikApi(
                client = client,
                baseUrl = serverUrl,
                tokenProvider = { token },
                maxAttempts = 2,
                allowInsecureHttp = allowInsecure,
            )
            val engine = SpotikSyncEngine(api = api, store = store, deviceId = deviceId)
            val (health, serverTime) = engine.handshake()
            engine.adoptServerTime(serverTime)
            val firstResult = libraryMutex.withLock {
                engine.ensureFirstSync(protocol = health.protocolVersion)
            }
            val pending = libraryMutex.withLock { store.pendingOutbox() }
            var pushed = 0
            if (pending.isNotEmpty()) {
                val pusher = OutboxPusher(api)
                val summary = pusher.push(
                    ops = pending.map { row ->
                        PushOp(
                            opId = row.opId,
                            trackId = row.trackId,
                            ts = row.ts,
                            set = row.payload,
                            deviceId = deviceId,
                        )
                    },
                    protocol = health.protocolVersion,
                    onAcked = { ids ->
                        libraryMutex.withLock { store.markOutboxAcked(ids, Instant.now().toString()) }
                    },
                    onQuarantined = { op, reason ->
                        libraryMutex.withLock { store.markOutboxFailure(op.opId, reason, state = "quarantined") }
                    },
                    onAttempt = { ids ->
                        libraryMutex.withLock { store.markOutboxAttempt(ids) }
                    },
                )
                pushed = summary.accepted + summary.duplicates
            }
            val pullResult = libraryMutex.withLock { engine.pull() }
            val syncedAt = Instant.ofEpochMilli(nowMs()).toString()
            libraryMutex.withLock {
                store.removeMeta(META_RETRY_AFTER_UNTIL_MS)
                store.removeMeta(META_LAST_ERROR)
                store.setMeta(META_LAST_SYNC_AT, syncedAt)
                store.setMeta("device_id", deviceId)
                store.setMeta("last_protocol", health.protocolVersion.toString())
            }
            if (writeM3u) {
                PonifyLocalLibraryScanner.writeM3uPlaylists(context, store, libraryMutex)
            }
            Log.i(TAG, "sync ok proto=${health.protocolVersion} first=${firstResult != null} pushed=$pushed pulled=${pullResult.pulledOps}")
            return PonifySyncRunOutcome.Success(syncedAt, pullResult.pulledOps, pushed)
        } catch (e: SpotikApiException) {
            val safeMsg = SpotikLog.redact(e.message ?: "http_${e.status}")
            if (e.status == 429) {
                val waitSec = clampRetryAfterSeconds(e.retryAfterSeconds)
                val until = nowMs() + waitSec * 1000L
                libraryMutex.withLock {
                    store.setMeta(META_RETRY_AFTER_UNTIL_MS, until.toString())
                    store.setMeta(META_LAST_ERROR, "rate_limited (${waitSec}s)")
                }
                Log.w(TAG, "sync rate-limited; retry after ${waitSec}s")
                return PonifySyncRunOutcome.RateLimited(waitSec)
            }
            libraryMutex.withLock { store.setMeta(META_LAST_ERROR, safeMsg) }
            return if (e.status == 401 || e.status == 403) {
                PonifySyncRunOutcome.AuthError(e.status, safeMsg)
            } else {
                PonifySyncRunOutcome.Failed(safeMsg)
            }
        } catch (e: Exception) {
            val safeMsg = SpotikLog.redact(e.message ?: e.javaClass.simpleName)
            libraryMutex.withLock { store.setMeta(META_LAST_ERROR, safeMsg) }
            Log.w(TAG, "sync failed: $safeMsg")
            return PonifySyncRunOutcome.Failed(safeMsg)
        } finally {
            runCatching { client.close() }
        }
    }
}

/**
 * WorkManager foreground (`dataSync`) worker for background Ponify sync.
 * Uses unique work name [UNIQUE_WORK_NAME] and respects server `429 Retry-After`.
 */
class PonifySyncWorker(
    appContext: Context,
    workerParams: WorkerParameters,
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        runCatching { setForeground(buildForegroundInfo()) }
        val writeM3u = inputData.getBoolean(KEY_WRITE_M3U, true)
        return when (val outcome = PonifyAndroidSyncExecutor.runOnce(applicationContext, writeM3u = writeM3u)) {
            is PonifySyncRunOutcome.Success -> Result.success(
                workDataOf(
                    OUTPUT_STATUS to "ok",
                    OUTPUT_SYNCED_AT to outcome.syncedAtIso,
                    OUTPUT_PULLED to outcome.pulledOps,
                    OUTPUT_PUSHED to outcome.pushedOps,
                )
            )
            is PonifySyncRunOutcome.RateLimited -> {
                scheduleDelayed(applicationContext, outcome.retryAfterSeconds, writeM3u)
                Result.success(
                    workDataOf(
                        OUTPUT_STATUS to "rate_limited",
                        OUTPUT_RETRY_AFTER_SEC to outcome.retryAfterSeconds,
                    )
                )
            }
            is PonifySyncRunOutcome.AuthError -> Result.failure(
                workDataOf(OUTPUT_STATUS to "auth_error", OUTPUT_ERROR to "http_${outcome.status}")
            )
            is PonifySyncRunOutcome.NotConfigured -> Result.success(
                workDataOf(OUTPUT_STATUS to "not_configured")
            )
            is PonifySyncRunOutcome.Failed -> Result.retry()
        }
    }

    override suspend fun getForegroundInfo(): ForegroundInfo = buildForegroundInfo()

    private fun buildForegroundInfo(): ForegroundInfo {
        val manager = applicationContext.getSystemService(NotificationManager::class.java)
        manager?.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, CHANNEL_NAME, NotificationManager.IMPORTANCE_LOW)
        )
        val notification = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_notify_sync)
            .setContentTitle("Ponify")
            .setContentText("Синхронизация библиотеки…")
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .build()
        return ForegroundInfo(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
    }

    companion object {
        const val UNIQUE_WORK_NAME = "ponify_sync"
        const val PERIODIC_WORK_NAME = "ponify_sync_periodic"
        private const val CHANNEL_ID = "ponify_sync"
        private const val CHANNEL_NAME = "Ponify Sync"
        private const val NOTIFICATION_ID = 0x5701
        private const val KEY_WRITE_M3U = "write_m3u"
        private const val OUTPUT_STATUS = "status"
        private const val OUTPUT_SYNCED_AT = "synced_at"
        private const val OUTPUT_PULLED = "pulled"
        private const val OUTPUT_PUSHED = "pushed"
        private const val OUTPUT_RETRY_AFTER_SEC = "retry_after_sec"
        private const val OUTPUT_ERROR = "error"

        fun scheduleOnce(context: Context, writeM3u: Boolean = true) {
            val request = OneTimeWorkRequestBuilder<PonifySyncWorker>()
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .setInputData(workDataOf(KEY_WRITE_M3U to writeM3u))
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30L, TimeUnit.SECONDS)
                .build()
            WorkManager.getInstance(context.applicationContext)
                .enqueueUniqueWork(UNIQUE_WORK_NAME, ExistingWorkPolicy.KEEP, request)
        }

        fun scheduleDelayed(context: Context, delaySeconds: Long, writeM3u: Boolean = true) {
            val safeDelay = PonifyAndroidSyncExecutor.clampRetryAfterSeconds(delaySeconds)
            val request = OneTimeWorkRequestBuilder<PonifySyncWorker>()
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .setInitialDelay(safeDelay, TimeUnit.SECONDS)
                .setInputData(workDataOf(KEY_WRITE_M3U to writeM3u))
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, safeDelay, TimeUnit.SECONDS)
                .build()
            WorkManager.getInstance(context.applicationContext)
                .enqueueUniqueWork(UNIQUE_WORK_NAME, ExistingWorkPolicy.REPLACE, request)
        }

        fun schedulePeriodic(context: Context) {
            val request = PeriodicWorkRequestBuilder<PonifySyncWorker>(6L, TimeUnit.HOURS)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build()
            WorkManager.getInstance(context.applicationContext)
                .enqueueUniquePeriodicWork(PERIODIC_WORK_NAME, ExistingPeriodicWorkPolicy.KEEP, request)
        }
    }
}
