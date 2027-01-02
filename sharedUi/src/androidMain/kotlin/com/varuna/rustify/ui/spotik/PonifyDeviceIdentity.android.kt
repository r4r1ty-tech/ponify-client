package com.varuna.rustify.ui.spotik

import android.os.Build
import com.varuna.rustify.platform.KeyValueStore
import java.security.SecureRandom

actual object PonifyDeviceIdentity {
    private val secureRandom = SecureRandom()

    fun generateId(): String = "and_${secureHex8()}"

    private fun secureHex8(): String {
        val bytes = ByteArray(4)
        secureRandom.nextBytes(bytes)
        return bytes.joinToString("") { b -> (b.toInt() and 0xff).toString(16).padStart(2, '0') }
    }

    actual fun defaultDeviceId(prefs: KeyValueStore): String =
        resolveOrPersistDeviceId(
            prefix = "and",
            get = { prefs.getString(it) },
            put = { k, v -> prefs.putString(k, v) },
            hexGenerator = ::secureHex8,
        )

    actual fun defaultDeviceName(): String = formatPonifyDeviceName(
        manufacturer = Build.MANUFACTURER.orEmpty(),
        model = Build.MODEL.orEmpty(),
        fallback = "Android",
    )

    actual fun platformKey(): String = "android"
}
