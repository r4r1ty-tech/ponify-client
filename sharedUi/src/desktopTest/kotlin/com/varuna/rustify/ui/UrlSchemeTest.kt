package com.varuna.rustify.ui

import com.varuna.rustify.platform.SpotikMode
import kotlin.test.Test
import kotlin.test.assertFalse

/** Spotik Linux P0 disables URL-scheme registration entirely (no `rustify://`, no `xdg-mime`). */
class UrlSchemeTest {
    @Test
    fun urlSchemeRegistrationIsDisabledInSpotikMode() {
        assertFalse(UrlScheme.ENABLED)
        assertFalse(SpotikMode.URL_SCHEME)
        // Must be a harmless no-op even when called.
        UrlScheme.registerIfNeeded()
    }
}
