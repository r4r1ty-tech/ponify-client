package com.varuna.rustify.ponify

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import com.varuna.rustify.player.AudioPlayerService
import com.varuna.rustify.spotik.core.PonifyConnectClient
import com.varuna.rustify.spotik.core.SpotikLog
import com.varuna.rustify.ui.spotik.PonifyConnectCommandPayload
import com.varuna.rustify.ui.spotik.PonifyConnectController
import com.varuna.rustify.ui.spotik.PonifyConnectTransferPayload
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull

/**
 * Short-lived foreground service (`mediaPlayback|dataSync`) started by [PonifyUnifiedPushReceiver]
 * when a `ponify_connect_wake` push arrives. Fetches `GET /v1/connect/pending`, opens the Connect
 * SSE session, applies commands to [AudioPlayerService], and stops itself after [IDLE_TIMEOUT_MS]
 * when no playback is active.
 */
class PonifyConnectWakeService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var timeoutJob: Job? = null
    private var wakeJob: Job? = null
    @Volatile
    private var startedTemporaryConnectSession: Boolean = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        startForeground(
            NOTIFICATION_ID,
            buildNotification(),
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK or ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
        )
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        scheduleIdleTimeout()
        wakeJob?.cancel()
        wakeJob = scope.launch {
            handleWake()
        }
        return START_NOT_STICKY
    }

    private suspend fun handleWake() {
        val account = PonifyRuntime.accountStore(this)
        val serverUrl = account.serverUrl.takeIf { it.isNotBlank() } ?: return
        val token = account.getToken() ?: return
        SpotikLog.registerSecret(token)

        val player = AudioPlayerService.getInstance(this)
        val bridge = PonifyRuntime.bridge(applicationContext)
        runCatching { bridge.load() }
        if (!bridge.isConnectSessionActive()) {
            bridge.startConnectSession(player)
            startedTemporaryConnectSession = true
        }

        val client = PonifyRuntime.newHttpClient()
        try {
            val connectClient = PonifyConnectClient(
                client = client,
                allowInsecureHttp = PonifyRuntime.allowInsecureHttp(serverUrl, PonifyRuntime.isDebugBuild(this)),
            )
            val pending = connectClient.fetchPendingCommands(serverUrl, token)
            if (pending.isNotEmpty()) {
                val controller = makeWakeConnectController(serverUrl, token, bridge)
                for (cmd in pending) {
                    val payloadObj = cmd.payload as? JsonObject
                    if (cmd.type.equals("transfer", ignoreCase = true) && payloadObj != null) {
                        val transfer = parseTransferPayload(payloadObj)
                        if (transfer != null) {
                            withContext(Dispatchers.Main.immediate) {
                                controller.handleTransfer(transfer, player)
                            }
                            continue
                        }
                    }
                    withContext(Dispatchers.Main.immediate) {
                        controller.handleCommand(
                            PonifyConnectCommandPayload(
                                type = cmd.type,
                                fromDeviceId = cmd.fromDeviceId,
                                payloadJson = cmd.payload?.toString(),
                            ),
                            player,
                        )
                    }
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "pending command fetch failed: ${SpotikLog.redact(e.message ?: e.javaClass.simpleName)}")
        } finally {
            runCatching { client.close() }
        }
    }

    private fun makeWakeConnectController(
        serverUrl: String,
        token: String,
        bridge: AndroidPonifyBridge,
    ): PonifyConnectController {
        val deviceId = PonifyRuntime.accountStore(this).deviceId.ifBlank { "android" }
        return PonifyConnectController(
            localDeviceName = { deviceId },
            localDeviceId = { deviceId },
            manifestTracksProvider = { bridge.cachedManifestTracks() },
            localTracksProvider = { bridge.cachedLocalFullTracks() },
            onReportTrackMissing = { trackId, title, skippedToTrackId ->
                withContext(Dispatchers.IO) {
                    val client = PonifyRuntime.newHttpClient()
                    try {
                        PonifyConnectClient(
                            client = client,
                            allowInsecureHttp = PonifyRuntime.allowInsecureHttp(serverUrl, PonifyRuntime.isDebugBuild(this@PonifyConnectWakeService)),
                        ).reportTrackMissing(serverUrl, token, trackId, title, skippedToTrackId)
                    } catch (e: Exception) {
                        Log.w(TAG, "track_missing report failed: ${SpotikLog.redact(e.message ?: e.javaClass.simpleName)}")
                    } finally {
                        runCatching { client.close() }
                    }
                }
            },
            onMissingPrompt = { prompt ->
                PonifyConnectSharedState.missingTrackPrompt.value = prompt
            },
        )
    }

    private fun parseTransferPayload(obj: JsonObject): PonifyConnectTransferPayload? {
        val trackId = obj["track_id"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
        if (trackId.isEmpty()) return null
        val queueIds = (obj["queue_track_ids"] as? JsonArray)
            ?.mapNotNull { runCatching { it.jsonPrimitive.contentOrNull?.trim() }.getOrNull()?.takeIf(String::isNotEmpty) }
            .orEmpty()
        return PonifyConnectTransferPayload(
            trackId = trackId,
            positionMs = obj["position_ms"]?.jsonPrimitive?.longOrNull ?: 0L,
            isPlaying = obj["is_playing"]?.jsonPrimitive?.booleanOrNull ?: true,
            queueTrackIds = queueIds,
            queueIndex = obj["queue_index"]?.jsonPrimitive?.intOrNull ?: 0,
            shuffle = obj["shuffle"]?.jsonPrimitive?.booleanOrNull ?: false,
            repeatMode = obj["repeat_mode"]?.jsonPrimitive?.contentOrNull,
        )
    }

    private fun scheduleIdleTimeout() {
        timeoutJob?.cancel()
        timeoutJob = scope.launch {
            delay(IDLE_TIMEOUT_MS)
            val isPlaying = runCatching { AudioPlayerService.getInstance(this@PonifyConnectWakeService).state.value.isPlaying }
                .getOrDefault(false)
            if (!isPlaying) {
                Log.i(TAG, "Connect wake idle timeout reached; stopping service")
                stopSelf()
            } else {
                // Active playback is owned by RustifyForegroundService; wake service can exit now.
                stopSelf()
            }
        }
    }

    private fun buildNotification(): Notification {
        val manager = getSystemService(NotificationManager::class.java)
        manager?.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, CHANNEL_NAME, NotificationManager.IMPORTANCE_LOW)
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setContentTitle("Ponify Connect")
            .setContentText("Ponify Connect — подключение…")
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .build()
    }

    override fun onDestroy() {
        timeoutJob?.cancel()
        wakeJob?.cancel()
        scope.cancel()
        if (startedTemporaryConnectSession) {
            startedTemporaryConnectSession = false
            val isPlaying = runCatching { AudioPlayerService.getInstance(applicationContext).state.value.isPlaying }
                .getOrDefault(false)
            if (!isPlaying) {
                runCatching { PonifyRuntime.bridge(applicationContext).stopConnectSession() }
            }
        }
        super.onDestroy()
    }

    companion object {
        private const val TAG = "PonifyConnectWake"
        private const val CHANNEL_ID = "ponify_connect_wake"
        private const val CHANNEL_NAME = "Ponify Connect"
        private const val NOTIFICATION_ID = 0x5703
        const val IDLE_TIMEOUT_MS = 30_000L

        const val EXTRA_CMD_ID = "cmd_id"
        const val EXTRA_FROM_DEVICE_ID = "from_device_id"
        const val EXTRA_EVENT_TYPE = "event_type"

        fun intent(context: Context, event: PonifyWakeEvent? = null): Intent =
            Intent(context.applicationContext, PonifyConnectWakeService::class.java).apply {
                event?.cmdId?.let { putExtra(EXTRA_CMD_ID, it) }
                event?.fromDeviceId?.let { putExtra(EXTRA_FROM_DEVICE_ID, it) }
                event?.eventType?.let { putExtra(EXTRA_EVENT_TYPE, it) }
            }
    }
}
