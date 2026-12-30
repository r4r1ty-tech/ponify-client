package com.varuna.rustify.ponify

import com.varuna.rustify.platform.SpotikMode
import com.varuna.rustify.ui.SpotikUiPolicy
import com.varuna.rustify.ui.spotik.PonifyShellSupported
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PonifyShellSupportedTest {

    @Test
    fun `PonifyShellSupported follows SpotikMode ENABLED on Android`() {
        assertTrue(SpotikMode.ENABLED)
        assertEquals(SpotikMode.ENABLED, PonifyShellSupported())
        assertTrue(SpotikUiPolicy.usePonifyDesktopShell())
    }
}
