package com.varuna.rustify.ponify

import android.content.Context
import android.util.Log
import com.varuna.rustify.spotik.core.PonifyConnectClient
import com.varuna.rustify.spotik.core.SpotikLog
import com.varuna.rustify.ui.spotik.PonifyPushStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.unifiedpush.android.connector.UnifiedPush

/**
 * Manages UnifiedPush registration for Ponify Connect wake-up, preferring `io.heckel.ntfy`.
 * Publishes live state via [unifiedPushStatus] and syncs endpoints with `PUT`/`DELETE /v1/connect/push`.
 */
object PonifyUnifiedPushManager {
    private const val TAG = "PonifyPush"
    const val PREFERRED_DISTRIBUTOR_NTFY = "io.heckel.ntfy"
    const val DEFAULT_INSTANCE = "ponify-connect"
    private const val REGISTRATION_MESSAGE = "Ponify Connect"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _unifiedPushStatus = MutableStateFlow(PonifyPushStatus.UNAVAILABLE)
    val unifiedPushStatus: StateFlow<PonifyPushStatus> = _unifiedPushStatus.asStateFlow()

    /** Pure distributor selection: prefers `io.heckel.ntfy`, otherwise picks the first valid entry. */
    fun selectDistributor(
        distributors: List<String>,
        preferred: String = PREFERRED_DISTRIBUTOR_NTFY,
    ): String? {
        val cleaned = distributors.map { it.trim() }.filter { it.isNotEmpty() }
        if (cleaned.isEmpty()) return null
        return cleaned.firstOrNull { it == preferred } ?: cleaned.first()
    }

    /** Discovers UnifiedPush distributors and registers Ponify if one is installed. */
    fun registerIfAvailable(context: Context): String? {
        val app = context.applicationContext
        val distributors = runCatching { UnifiedPush.getDistributors(app) }.getOrDefault(emptyList())
        val chosen = selectDistributor(distributors)
        if (chosen == null) {
            _unifiedPushStatus.value = PonifyPushStatus.UNAVAILABLE
            return null
        }
        return runCatching {
            UnifiedPush.saveDistributor(app, chosen)
            PonifyRuntime.accountStore(app).pushDistributor = chosen
            UnifiedPush.register(
                context = app,
                instance = DEFAULT_INSTANCE,
                messageForDistributor = REGISTRATION_MESSAGE,
            )
            val account = PonifyRuntime.accountStore(app)
            val savedEndpoint = account.pushEndpoint
            if (savedEndpoint != null) {
                _unifiedPushStatus.value = PonifyPushStatus.REGISTERED
                if (account.serverUrl.isNotBlank() && account.hasToken()) {
                    scope.launch { syncSavedEndpointToServer(app, savedEndpoint) }
                }
            } else {
                _unifiedPushStatus.value = PonifyPushStatus.IDLE
            }
            Log.i(TAG, "UnifiedPush registration requested distributor=$chosen")
            chosen
        }.getOrElse { err ->
            Log.w(TAG, "UnifiedPush registration failed: ${err.javaClass.simpleName}")
            _unifiedPushStatus.value = PonifyPushStatus.ERROR
            null
        }
    }

    fun unregister(context: Context) {
        val app = context.applicationContext
        runCatching { UnifiedPush.unregister(app, DEFAULT_INSTANCE) }
            .onFailure { Log.w(TAG, "UnifiedPush unregister failed: ${it.javaClass.simpleName}") }
        onUnregistered(app)
    }

    fun onNewEndpoint(context: Context, endpointUrl: String) {
        val app = context.applicationContext
        val clean = endpointUrl.trim()
        if (clean.isEmpty()) {
            _unifiedPushStatus.value = PonifyPushStatus.ERROR
            return
        }
        val allowInsecure = PonifyRuntime.allowInsecureHttp(clean, PonifyRuntime.isDebugBuild(app))
        if (!clean.startsWith("https://", ignoreCase = true) && !allowInsecure) {
            Log.w(TAG, "Rejected insecure UnifiedPush endpoint scheme")
            _unifiedPushStatus.value = PonifyPushStatus.ERROR
            return
        }
        PonifyRuntime.accountStore(app).pushEndpoint = clean
        _unifiedPushStatus.value = PonifyPushStatus.IDLE
        scope.launch {
            syncSavedEndpointToServer(app, clean)
        }
    }

    fun onRegistrationFailed(context: Context, reason: String) {
        val app = context.applicationContext
        Log.w(TAG, "UnifiedPush registration failed reason=$reason")
        _unifiedPushStatus.value = PonifyPushStatus.ERROR
        PonifyRuntime.accountStore(app).pushEndpoint = null
        scope.launch { deleteEndpointFromServer(app) }
    }

    fun onUnregistered(context: Context) {
        val app = context.applicationContext
        PonifyRuntime.accountStore(app).pushEndpoint = null
        val hasDistributor = runCatching { UnifiedPush.getDistributors(app).isNotEmpty() }.getOrDefault(false)
        _unifiedPushStatus.value = if (hasDistributor) PonifyPushStatus.IDLE else PonifyPushStatus.UNAVAILABLE
        scope.launch { deleteEndpointFromServer(app) }
    }

    suspend fun syncSavedEndpointToServer(context: Context, explicitEndpoint: String? = null): Boolean {
        val app = context.applicationContext
        val account = PonifyRuntime.accountStore(app)
        val endpoint = explicitEndpoint?.trim()?.takeIf { it.isNotEmpty() } ?: account.pushEndpoint ?: return false
        val serverUrl = account.serverUrl.takeIf { it.isNotBlank() } ?: return false
        val token = account.getToken() ?: return false
        SpotikLog.registerSecret(token)
        val client = PonifyRuntime.newHttpClient()
        return try {
            val connectClient = PonifyConnectClient(
                client = client,
                allowInsecureHttp = PonifyRuntime.allowInsecureHttp(serverUrl, PonifyRuntime.isDebugBuild(app)),
            )
            connectClient.registerPushEndpoint(serverUrl, token, endpoint)
            _unifiedPushStatus.value = PonifyPushStatus.REGISTERED
            Log.i(TAG, "UnifiedPush endpoint synced to server")
            true
        } catch (e: Exception) {
            Log.w(TAG, "PUT /v1/connect/push failed: ${SpotikLog.redact(e.message ?: e.javaClass.simpleName)}")
            _unifiedPushStatus.value = PonifyPushStatus.ERROR
            false
        } finally {
            runCatching { client.close() }
        }
    }

    suspend fun deleteEndpointFromServer(context: Context): Boolean {
        val app = context.applicationContext
        val account = PonifyRuntime.accountStore(app)
        val serverUrl = account.serverUrl.takeIf { it.isNotBlank() } ?: return false
        val token = account.getToken() ?: return false
        SpotikLog.registerSecret(token)
        val client = PonifyRuntime.newHttpClient()
        return try {
            val connectClient = PonifyConnectClient(
                client = client,
                allowInsecureHttp = PonifyRuntime.allowInsecureHttp(serverUrl, PonifyRuntime.isDebugBuild(app)),
            )
            connectClient.unregisterPushEndpoint(serverUrl, token)
            Log.i(TAG, "UnifiedPush endpoint removed from server")
            true
        } catch (e: Exception) {
            Log.w(TAG, "DELETE /v1/connect/push failed: ${SpotikLog.redact(e.message ?: e.javaClass.simpleName)}")
            false
        } finally {
            runCatching { client.close() }
        }
    }

    internal fun setStatusForTest(status: PonifyPushStatus) {
        _unifiedPushStatus.value = status
    }
}
