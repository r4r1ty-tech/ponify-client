package com.varuna.rustify.ui.spotik

import com.varuna.rustify.platform.KeyValueStore

actual object PonifyDeviceIdentity {
    actual fun defaultDeviceId(prefs: KeyValueStore): String =
        resolveOrPersistDeviceId(
            prefix = "web",
            get = { prefs.getString(it) },
            put = { k, v -> prefs.putString(k, v) },
            hexGenerator = { randomDeviceHex8() },
        )

    actual fun defaultDeviceName(): String = "Web Browser"

    actual fun platformKey(): String = "web"
}
