package com.varuna.rustify.ponify.download

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SpotikUrlSafetyTest {

    @Test
    fun localHostRecognizesLoopbackLanTailscaleAndRejectsPublic() {
        assertTrue(SpotikUrlSafety.isLocalHost("http://localhost:8080/a.flac"))
        assertTrue(SpotikUrlSafety.isLocalHost("http://127.0.0.1:9000/a.flac"))
        assertTrue(SpotikUrlSafety.isLocalHost("http://10.0.2.2:8080/a.flac"))
        assertTrue(SpotikUrlSafety.isLocalHost("http://[::1]:8080/a.flac"))
        assertTrue(SpotikUrlSafety.isLocalHost("http://192.168.1.10/a.flac"))
        assertTrue(SpotikUrlSafety.isLocalHost("http://10.20.30.40/a.flac"))
        assertTrue(SpotikUrlSafety.isLocalHost("http://172.16.0.5/a.flac"))
        assertTrue(SpotikUrlSafety.isLocalHost("http://100.64.0.1/a.flac"))
        assertTrue(SpotikUrlSafety.isLocalHost("http://nas.local/a.flac"))
        assertTrue(SpotikUrlSafety.isLocalHost("http://box.ts.net/a.flac"))
        assertTrue(SpotikUrlSafety.isLocalHost("http://[fd7a:115c:a1e0::1]/a.flac"))

        assertFalse(SpotikUrlSafety.isLocalHost("https://example.com/a.flac"))
        assertFalse(SpotikUrlSafety.isLocalHost("https://169.254.169.254/latest/meta-data"))
        assertFalse(SpotikUrlSafety.isLocalHost("not-a-url"))
    }

    @Test
    fun sanitizedForLogStripsQueryFragmentUserInfoAndMagnets() {
        assertEquals("", SpotikUrlSafety.sanitizedForLog(null))
        assertEquals("", SpotikUrlSafety.sanitizedForLog("   "))
        assertEquals(
            "magnet:<hidden>",
            SpotikUrlSafety.sanitizedForLog("magnet:?xt=urn:btih:0123456789abcdef0123456789abcdef01234567&tr=http://x"),
        )
        assertEquals(
            "https://cdn.example.com/path/track.flac",
            SpotikUrlSafety.sanitizedForLog("https://user:secret@cdn.example.com/path/track.flac?token=abc#frag"),
        )
    }
}
