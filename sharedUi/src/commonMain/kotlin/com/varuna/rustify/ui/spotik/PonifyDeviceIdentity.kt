package com.varuna.rustify.ui.spotik

import com.varuna.rustify.platform.KeyValueStore
import kotlin.random.Random

const val PONIFY_GENERATED_DEVICE_ID_KEY: String = "ponify_generated_device_id"

internal fun formatPonifyDeviceName(
    manufacturer: String,
    model: String,
    fallback: String,
): String {
    val mfg = manufacturer.trim()
    val mdl = model.trim()
    return when {
        mdl.isEmpty() -> mfg.ifEmpty { fallback }
        mfg.isEmpty() -> mdl
        mdl.startsWith(mfg, ignoreCase = true) -> mdl
        else -> "$mfg $mdl"
    }
}

internal fun randomDeviceHex8(random: Random = Random.Default): String =
    ByteArray(4).also { random.nextBytes(it) }
        .joinToString("") { b -> (b.toInt() and 0xff).toString(16).padStart(2, '0') }

internal fun resolveOrPersistDeviceId(
    prefix: String,
    get: (String) -> String?,
    put: (String, String) -> Unit,
    hexGenerator: () -> String,
): String {
    val existing = get(PONIFY_GENERATED_DEVICE_ID_KEY)?.trim()
    if (!existing.isNullOrEmpty() && existing.matches(Regex("^[A-Za-z0-9_.-]{1,64}$"))) {
        return existing
    }
    val generated = "${prefix}_${hexGenerator()}"
    put(PONIFY_GENERATED_DEVICE_ID_KEY, generated)
    return generated
}

/**
 * Generates and persists a unique `device_id` (`and_<8hex>`, `lnx_<8hex>`, etc.)
 * and provides a human-readable `device_name` per platform.
 */
expect object PonifyDeviceIdentity {
    fun defaultDeviceId(prefs: KeyValueStore): String
    fun defaultDeviceName(): String
    fun platformKey(): String
}
