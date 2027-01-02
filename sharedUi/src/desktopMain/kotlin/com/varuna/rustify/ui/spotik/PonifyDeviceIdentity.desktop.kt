package com.varuna.rustify.ui.spotik

import com.varuna.rustify.platform.KeyValueStore
import java.net.InetAddress
import java.security.SecureRandom

actual object PonifyDeviceIdentity {
    private val secureRandom = SecureRandom()

    fun generateId(): String = "${idPrefix()}_${secureHex8()}"

    private fun idPrefix(): String {
        val os = System.getProperty("os.name").orEmpty().lowercase()
        return when {
            "win" in os -> "win"
            "mac" in os || "darwin" in os -> "mac"
            else -> "lnx"
        }
    }

    private fun secureHex8(): String {
        val bytes = ByteArray(4)
        secureRandom.nextBytes(bytes)
        return bytes.joinToString("") { b -> (b.toInt() and 0xff).toString(16).padStart(2, '0') }
    }

    actual fun defaultDeviceId(prefs: KeyValueStore): String =
        resolveOrPersistDeviceId(
            prefix = idPrefix(),
            get = { prefs.getString(it) },
            put = { k, v -> prefs.putString(k, v) },
            hexGenerator = ::secureHex8,
        )

    actual fun defaultDeviceName(): String =
        runCatching {
            InetAddress.getLocalHost().hostName?.trim()
                ?.takeIf { it.isNotEmpty() && !it.equals("localhost", ignoreCase = true) }
        }.getOrNull() ?: "Linux Desktop"

    actual fun platformKey(): String {
        val os = System.getProperty("os.name").orEmpty().lowercase()
        return when {
            "win" in os -> "windows"
            "mac" in os || "darwin" in os -> "macos"
            else -> "linux"
        }
    }
}
