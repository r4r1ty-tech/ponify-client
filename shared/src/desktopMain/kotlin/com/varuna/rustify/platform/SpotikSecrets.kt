package com.varuna.rustify.platform

import com.varuna.rustify.spotik.core.TokenStore
import java.io.File

/**
 * Spotik token storage contract (P0 + next UI stage):
 *
 * - Secret Service entry attributes are `service = "fun.r4r1ty.spotik"` and
 *   `username = <device_id>` (the Rust core's keyring `Entry::new(SERVICE, username)`).
 * - When Secret Service is unavailable (no `org.freedesktop.secrets` on the session bus), the
 *   explicit fallback is `~/.config/spotik/token` with mode 0600; a missing/unreadable store must
 *   surface a clear error to the user.
 * - The Spotik token is never written to plain preferences, the database or logs.
 *
 * The file-format/permission implementation is shared with the headless CLI via
 * `com.varuna.rustify.spotik.core.TokenStore` (this object only owns the keyring naming contract
 * and the user-facing fallback error).
 */
object SpotikSecrets {
    const val SERVICE: String = SpotikMode.KEYRING_SERVICE
    const val SERVICE_ATTRIBUTE: String = "service"
    const val USERNAME_ATTRIBUTE: String = "username"

    fun tokenFile(): File = AppDirs.tokenFile

    /** Writes the fallback token file atomically with 0600 and new directories with 0700. */
    fun writeTokenFallback(token: String, file: File = tokenFile()): File {
        require(token.isNotBlank()) { "Spotik token must not be empty" }
        return TokenStore.writeTokenFile(file.toPath(), token).toFile()
    }

    /**
     * Reads the fallback token file. Missing file or wrong permissions produces a clear error
     * naming both the Secret Service fallback and the expected mode.
     */
    fun readTokenFallback(file: File = tokenFile()): String {
        if (!file.exists()) {
            throw IllegalStateException(
                "Spotik token not found: Secret Service keyring (service=$SERVICE, username=<device_id>) is unavailable; " +
                    "fallback ${file.path} is missing. Create it with mode 0600 (rw-------).",
            )
        }
        return TokenStore.readTokenFile(file.toPath())
    }
}
