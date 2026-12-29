package com.varuna.rustify.platform

/**
 * Spotik Linux fork mode (P0): external identity and switches for upstream Rustify integrations.
 *
 * The Kotlin namespace (`com.varuna.rustify.*`) stays as upstream's; only runtime identifiers,
 * directories and user-visible names change. Everything listed as `false` is disabled/hidden in
 * Spotik mode and stays compiled out of reach (MVP policy: hide, don't delete deeply).
 */
object SpotikMode {
    const val ENABLED: Boolean = true

    // External identity (PM decision, docs/linux-player-integration.md §15).
    const val APP_NAME: String = "Spotik Linux"
    const val APP_ID: String = "fun.r4r1ty.spotik"
    const val DESKTOP_ID: String = "fun.r4r1ty.spotik"
    const val DESKTOP_FILE: String = "fun.r4r1ty.spotik.desktop"
    const val MPRIS_DBUS_NAME: String = "fun.r4r1ty.spotik"
    const val MPRIS_BUS_NAME: String = "org.mpris.MediaPlayer2.fun.r4r1ty.spotik"
    const val KEYRING_SERVICE: String = "fun.r4r1ty.spotik"

    // Data/config/state locations under the user's home (AppDirs resolves them).
    const val DATA_DIR_NAME: String = "spotik"
    const val CACHE_DIR_NAME: String = "spotik"
    const val CONFIG_DIR_NAME: String = "spotik"
    const val STATE_DIR_NAME: String = "spotik"
    const val TOKEN_FILE_NAME: String = "token"
    const val CONFIG_FILE_NAME: String = "config.json"
    const val SYNC_LOCK_FILE_NAME: String = "sync.lock"
    const val APP_LOG_FILE_NAME: String = "app.log"

    // P0 integration switches: all off in Spotik mode.
    const val UPDATES: Boolean = false
    const val PROBLEM_REPORT: Boolean = false
    const val MCP: Boolean = false
    const val SERVER_LINK: Boolean = false
    const val URL_SCHEME: Boolean = false
    const val VOICE_MODEL_DOWNLOAD: Boolean = false
    const val SPOTIFY: Boolean = false
    const val YOUTUBE_MUSIC: Boolean = false
    const val DRIVE: Boolean = false
    const val DJ_AI: Boolean = false
    const val PODCASTS: Boolean = false
    const val RADIO: Boolean = false
    const val WEAR: Boolean = false
}
