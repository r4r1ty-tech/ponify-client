package com.varuna.rustify.ponify

import com.varuna.rustify.spotik.core.SpotikLog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AndroidPonifyAccountStoreTest {

    private class FakeMetaPrefs : PonifyMetaPrefs {
        val map = LinkedHashMap<String, String>()
        override fun getString(key: String): String? = map[key]
        override fun putString(key: String, value: String?) {
            if (value == null) map.remove(key) else map[key] = value
        }
    }

    private class FakeVault(override val isAvailable: Boolean) : PonifyTokenVault {
        var stored: String? = null
        var setCalls = 0
        override fun getToken(): String? = if (isAvailable) stored else null
        override fun setToken(token: String) {
            setCalls++
            if (!isAvailable) throw PonifyKeystoreUnavailableException("unavailable")
            stored = token
        }
        override fun clearToken() {
            stored = null
        }
    }

    @Test
    fun `refuses plain text storage when keystore is unavailable`() {
        val meta = FakeMetaPrefs()
        val vault = FakeVault(isAvailable = false)
        val store = AndroidPonifyAccountStore(vault, meta)

        assertFalse(store.isSecureStorageAvailable)
        val result = store.saveToken("secret-token-value")
        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull() is PonifyKeystoreUnavailableException)
        assertEquals(0, vault.setCalls)
        assertTrue("Token must never leak into plain meta prefs", meta.map.values.none { it.contains("secret-token-value") })
        assertNull(store.getToken())
        assertFalse(store.hasToken())
    }

    @Test
    fun `stores and clears token exclusively in secure vault`() {
        val meta = FakeMetaPrefs()
        val vault = FakeVault(isAvailable = true)
        val store = AndroidPonifyAccountStore(vault, meta)

        store.serverUrl = "https://player.r4r1ty.fun"
        store.deviceId = "android-test-1"
        val saveRes = store.saveToken("tok_abc_12345")

        assertTrue(saveRes.isSuccess)
        assertTrue(store.hasToken())
        assertEquals("tok_abc_12345", store.getToken())
        assertEquals("https://player.r4r1ty.fun", store.serverUrl)
        assertEquals("android-test-1", store.deviceId)
        assertTrue("Token must not be placed in meta prefs", meta.map.values.none { it.contains("tok_abc_12345") })
        assertFalse(SpotikLog.redact("header Bearer tok_abc_12345").contains("tok_abc_12345"))

        store.clearToken()
        assertFalse(store.hasToken())
        assertNull(store.getToken())
    }

    @Test
    fun `rejects empty token`() {
        val store = AndroidPonifyAccountStore(FakeVault(isAvailable = true), FakeMetaPrefs())
        assertTrue(store.saveToken("   ").isFailure)
    }
}
