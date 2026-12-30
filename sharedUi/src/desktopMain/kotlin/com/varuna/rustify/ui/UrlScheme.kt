package com.varuna.rustify.ui

/**
 * Ponify P0: the upstream `rustify://` URL scheme is disabled — it is neither registered nor
 * handled. A Ponify-specific scheme is not needed for MVP.
 */
object UrlScheme {
    const val ENABLED: Boolean = false

    /** No-op in Ponify mode: never touches registry, `xdg-mime` or desktop entries. */
    fun registerIfNeeded() {
        // Intentionally empty (P0).
    }
}
