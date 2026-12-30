package com.varuna.rustify.platform

import java.io.File

/**
 * Where Ponify keeps its files, by each system's convention:
 *
 * - Linux: data `$XDG_DATA_HOME/ponify` (`~/.local/share/ponify`), cache
 *   `$XDG_CACHE_HOME/ponify` (`~/.cache/ponify`), config `$XDG_CONFIG_HOME/ponify`
 *   (`~/.config/ponify`), state `$XDG_STATE_HOME/ponify` (`~/.local/state/ponify`).
 * - Windows/macOS: folders named after [SpotikMode.APP_NAME].
 *
 * Upstream Rustify's `~/.local/share/rustify`, `~/.cache/rustify` and `~/.java/.userPrefs` are
 * never read or migrated; Ponify starts from its own directories.
 *
 * **Portable** (release archive): a file named `portable` beside the launcher — or
 * `PONIFY_PORTABLE_DIR` — puts everything under the app's own folder (`data/`, `config/`, `state/`).
 */
object AppDirs {
    private val os = System.getProperty("os.name").orEmpty().lowercase()
    private val home = File(System.getProperty("user.home").orEmpty())
    private val appFolder = SpotikMode.APP_NAME

    /** The portable root, when this is a portable copy; `null` for an installed one. */
    val portableRoot: File? by lazy {
        System.getenv("PONIFY_PORTABLE_DIR")?.takeIf { it.isNotBlank() }?.let { return@lazy File(it) }
        val launcher = System.getProperty("jpackage.app-path")?.let(::File) ?: return@lazy null
        generateSequence(launcher.parentFile) { it.parentFile }
            .take(3)
            .firstOrNull { File(it, "portable").isFile }
    }

    val portable: Boolean get() = portableRoot != null

    val data: File by lazy {
        portableRoot?.let { return@lazy File(it, "data").also { dir -> dir.mkdirs() } }
        when {
            os.contains("win") -> File(System.getenv("APPDATA") ?: "$home/AppData/Roaming", appFolder)
            os.contains("mac") -> File(home, "Library/Application Support/$appFolder")
            else -> File(System.getenv("XDG_DATA_HOME") ?: "$home/.local/share", SpotikMode.DATA_DIR_NAME)
        }.also { it.mkdirs() }
    }

    val cache: File by lazy {
        portableRoot?.let { return@lazy File(it, "cache").also { dir -> dir.mkdirs() } }
        when {
            os.contains("win") -> File(System.getenv("LOCALAPPDATA") ?: "$home/AppData/Local", "$appFolder/cache")
            os.contains("mac") -> File(home, "Library/Caches/$appFolder")
            else -> File(System.getenv("XDG_CACHE_HOME") ?: "$home/.cache", SpotikMode.CACHE_DIR_NAME)
        }.also { it.mkdirs() }
    }

    val config: File by lazy {
        portableRoot?.let { return@lazy File(it, "config").also { dir -> dir.mkdirs() } }
        when {
            os.contains("win") -> File(System.getenv("APPDATA") ?: "$home/AppData/Roaming", appFolder)
            os.contains("mac") -> File(home, "Library/Application Support/$appFolder/config")
            else -> File(System.getenv("XDG_CONFIG_HOME") ?: "$home/.config", SpotikMode.CONFIG_DIR_NAME)
        }.also { it.mkdirs() }
    }

    val state: File by lazy {
        portableRoot?.let { return@lazy File(it, "state").also { dir -> dir.mkdirs() } }
        when {
            os.contains("win") -> File(System.getenv("LOCALAPPDATA") ?: "$home/AppData/Local", "$appFolder/state")
            os.contains("mac") -> File(home, "Library/Application Support/$appFolder/state")
            else -> File(System.getenv("XDG_STATE_HOME") ?: "$home/.local/state", SpotikMode.STATE_DIR_NAME)
        }.also { it.mkdirs() }
    }

    /** Fallback bearer token file for the headless/CLI path (0600, never plain preferences). */
    val tokenFile: File get() = File(config, SpotikMode.TOKEN_FILE_NAME)
    val configFile: File get() = File(config, SpotikMode.CONFIG_FILE_NAME)
    val syncLock: File get() = File(state, SpotikMode.SYNC_LOCK_FILE_NAME)
    val appLog: File get() = File(state, SpotikMode.APP_LOG_FILE_NAME)
    val database: File get() = File(File(data, "ponify"), "ponify.sqlite")
}
