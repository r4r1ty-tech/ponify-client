package com.varuna.rustify.ponify

import android.content.Context
import android.util.Log
import androidx.core.content.ContextCompat
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import org.unifiedpush.android.connector.FailedReason
import org.unifiedpush.android.connector.MessagingReceiver
import org.unifiedpush.android.connector.data.PushEndpoint
import org.unifiedpush.android.connector.data.PushMessage

/** Parsed metadata from a `ponify_connect_wake` UnifiedPush message. */
data class PonifyWakeEvent(
    val type: String,
    val cmdId: String? = null,
    val fromDeviceId: String? = null,
    val eventType: String? = null,
)

/**
 * Pure, crash-safe parser for UnifiedPush wake payloads (`{"type":"ponify_connect_wake", ...}`).
 * Rejects garbage, non-object JSON, wrong types, and oversized payloads without logging contents.
 */
object PonifyWakeMessageParser {
    const val WAKE_TYPE = "ponify_connect_wake"
    const val MAX_PAYLOAD_BYTES = 16 * 1024

    private val json = Json { ignoreUnknownKeys = true }

    fun parse(content: ByteArray?): PonifyWakeEvent? {
        if (content == null || content.isEmpty() || content.size > MAX_PAYLOAD_BYTES) return null
        val text = try {
            content.toString(Charsets.UTF_8)
        } catch (_: Exception) {
            return null
        }
        return parse(text)
    }

    fun parse(rawText: String?): PonifyWakeEvent? {
        if (rawText.isNullOrBlank()) return null
        val obj = runCatching { json.parseToJsonElement(rawText) as? JsonObject }.getOrNull() ?: return null
        val type = obj.stringField("type") ?: return null
        if (type != WAKE_TYPE) return null
        return PonifyWakeEvent(
            type = type,
            cmdId = obj.stringField("cmd_id"),
            fromDeviceId = obj.stringField("from_device_id"),
            eventType = obj.stringField("event_type") ?: obj.stringField("command_type"),
        )
    }

    private fun JsonObject.stringField(key: String): String? =
        runCatching { get(key)?.jsonPrimitive?.takeIf { it.isString }?.contentOrNull?.trim() }
            .getOrNull()
            ?.takeIf { it.isNotEmpty() }
}

/**
 * UnifiedPush receiver handling endpoint lifecycle and `ponify_connect_wake` messages.
 * Never logs raw message bytes or secrets.
 */
class PonifyUnifiedPushReceiver : MessagingReceiver() {
    override fun onNewEndpoint(context: Context, endpoint: PushEndpoint, instance: String) {
        PonifyUnifiedPushManager.onNewEndpoint(context, endpoint.url)
    }

    override fun onRegistrationFailed(context: Context, reason: FailedReason, instance: String) {
        PonifyUnifiedPushManager.onRegistrationFailed(context, reason.name)
    }

    override fun onUnregistered(context: Context, instance: String) {
        PonifyUnifiedPushManager.onUnregistered(context)
    }

    override fun onMessage(context: Context, message: PushMessage, instance: String) {
        val event = PonifyWakeMessageParser.parse(message.content)
        if (event == null) {
            Log.d(TAG, "Ignored unrecognized UnifiedPush payload")
            return
        }
        runCatching {
            ContextCompat.startForegroundService(context, PonifyConnectWakeService.intent(context, event))
        }.onFailure { err ->
            Log.w(TAG, "Failed to start PonifyConnectWakeService: ${err.javaClass.simpleName}")
        }
    }

    private companion object {
        const val TAG = "PonifyPushRx"
    }
}
