package com.varuna.rustify.platform

import java.io.File

/**
 * The desktop's settings stores: one file store per named store under `AppDirs.data/settings`
 * (`~/.local/share/spotik/settings` on Linux). No `java.util.prefs` node from upstream Rustify and
 * no shared `~/.local/share/rustify` directory is read or written.
 */
object DesktopStores {
    /** The store called [name] (`rustify_settings`, …), or the root store when `null`. */
    fun named(name: String?): KeyValueStore =
        FileStore(File(AppDirs.data, "settings/${name ?: "root"}"))
}
