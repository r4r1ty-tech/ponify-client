package com.varuna.rustify.util

/**
 * App Links verified hosts — single source of truth.
 *
 * Spotik Linux P0: upstream Rustify wrapper hosts were removed together with their Android
 * manifest intent-filters. The list stays empty until Spotik has its own verified domain and
 * `assetlinks.json`.
 *
 * This object is used by [MainActivity.extractDeepLink] to unwrap incoming wrapper links
 * for all known hosts. The manifest entries are build-time (cannot be read at runtime).
 */
object AppLinksHosts {

    /** Verified App Links hosts baked into the manifest. Empty in Spotik Linux. */
    val verifiedHosts: List<String> = emptyList()

    /** Default wrapper host preselected in the UI when no preference is set yet. */
    val DEFAULT_HOST: String = verifiedHosts.firstOrNull().orEmpty()
}
