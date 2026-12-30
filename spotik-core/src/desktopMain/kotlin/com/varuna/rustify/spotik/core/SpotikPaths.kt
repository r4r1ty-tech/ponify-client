package com.varuna.rustify.spotik.core

import java.nio.file.Path
import java.nio.file.Paths

/**
 * Ponify paths and secret constants (P0 contract; shared with the future GUI sync screen):
 *
 * - data: `~/.local/share/ponify`; SQLite at `~/.local/share/ponify/ponify/ponify.sqlite`,
 *   trash/wanted/playlists under the same `ponify/` subfolder
 * - config/secrets: `~/.config/ponify` (`config.json` 0644, fallback `token` 0600)
 * - state: `~/.local/state/ponify` (`sync.lock`, `app.log`)
 * - Secret Service: `service=fun.r4r1ty.ponify`, `username=<device_id>`; when unavailable the only
 *   fallback is the token file 0600. The token is never stored in plain preferences, SQLite or logs.
 *
 * Internal class/module names (`spotik-core`, `SpotikPaths`) are kept for compatibility; the
 * user-visible product name is Ponify.
 */
object SpotikPaths {
    const val DATA_DIR_NAME: String = "ponify"
    const val CONFIG_DIR_NAME: String = "ponify"
    const val STATE_DIR_NAME: String = "ponify"
    const val TOKEN_FILE_NAME: String = "token"
    const val CONFIG_FILE_NAME: String = "config.json"
    const val SYNC_LOCK_FILE_NAME: String = "sync.lock"
    const val LOG_FILE_NAME: String = "app.log"
    const val DB_FILE_NAME: String = "ponify.sqlite"
    const val KEYRING_SERVICE: String = "fun.r4r1ty.ponify"

    private val home: Path get() = Paths.get(System.getProperty("user.home").orEmpty())

    private fun xdg(env: String, fallback: String): Path {
        val base = System.getenv(env)?.takeIf { it.isNotBlank() } ?: home.resolve(fallback).toString()
        return Paths.get(base, CONFIG_DIR_NAME)
    }

    val configDir: Path get() = xdg("XDG_CONFIG_HOME", ".config")
    val dataDir: Path get() = xdg("XDG_DATA_HOME", ".local/share").let { dir ->
        val base = System.getenv("XDG_DATA_HOME")?.takeIf { it.isNotBlank() } ?: home.resolve(".local/share").toString()
        Paths.get(base, DATA_DIR_NAME)
    }
    val stateDir: Path get() = xdg("XDG_STATE_HOME", ".local/state").let { dir ->
        val base = System.getenv("XDG_STATE_HOME")?.takeIf { it.isNotBlank() } ?: home.resolve(".local/state").toString()
        Paths.get(base, STATE_DIR_NAME)
    }
    val tokenFile: Path get() = configDir.resolve(TOKEN_FILE_NAME)
    val configFile: Path get() = configDir.resolve(CONFIG_FILE_NAME)
    val syncLock: Path get() = stateDir.resolve(SYNC_LOCK_FILE_NAME)
    val logFile: Path get() = stateDir.resolve(LOG_FILE_NAME)
    /** Shared data subfolder for the SQLite DB, trash and wanted playlists (`AppDirs.data/ponify`). */
    val ponifyDataDir: Path get() = dataDir.resolve("ponify")
    val database: Path get() = ponifyDataDir.resolve(DB_FILE_NAME)
    val trashDir: Path get() = ponifyDataDir.resolve("trash")
    val playlistsDir: Path get() = ponifyDataDir.resolve("playlists")

    const val MISSING_TOKEN_HINT: String =
        "Secret Service keyring (service=$KEYRING_SERVICE, username=<device_id>) is unavailable; " +
            "fallback token file must be created with mode 0600 (rw-------)."
}
