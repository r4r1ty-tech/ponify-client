package com.varuna.rustify.ui.spotik

import com.varuna.rustify.platform.KeyValueStore
import platform.UIKit.UIDevice

actual object PonifyDeviceIdentity {
    actual fun defaultDeviceId(prefs: KeyValueStore): String =
        resolveOrPersistDeviceId(
            prefix = "ios",
            get = { prefs.getString(it) },
            put = { k, v -> prefs.putString(k, v) },
            hexGenerator = { randomDeviceHex8() },
        )

    actual fun defaultDeviceName(): String =
        runCatching { UIDevice.currentDevice.name.trim().takeIf { it.isNotEmpty() } }.getOrNull() ?: "iPhone"

    actual fun platformKey(): String = "ios"
}
