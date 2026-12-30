package com.varuna.rustify.ui.spotik

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class PonifyQrCodeTest {
    private fun assertFinderPattern(matrix: PonifyQrMatrix, ox: Int, oy: Int) {
        for (dy in 0..6) {
            for (dx in 0..6) {
                val expected = (dy == 0 || dy == 6 || dx == 0 || dx == 6) || (dx in 2..4 && dy in 2..4)
                assertEquals(
                    expected,
                    matrix.get(ox + dx, oy + dy),
                    "Finder mismatch at ($ox+$dx, $oy+$dy) size=${matrix.size}",
                )
            }
        }
    }

    @Test
    fun encodesShortAndPairingUriWithValidFindersAndDeterminism() {
        val m1 = PonifyQrCode.encode("hello")
        assertEquals(21, m1.size) // Version 1
        assertFinderPattern(m1, 0, 0)
        assertFinderPattern(m1, m1.size - 7, 0)
        assertFinderPattern(m1, 0, m1.size - 7)
        // Dark module for version 1: (8, 4*1+9) = (8, 13)
        assertTrue(m1.get(8, 13))

        val pairUri = "ponify://pair?server=https%3A%2F%2Fplayer.r4r1ty.fun&challenge=chl_123456&code=ABCD1234"
        val m2 = PonifyQrCode.encode(pairUri)
        val m3 = PonifyQrCode.encode(pairUri)
        assertEquals(m2, m3)
        assertTrue(m2.size >= 29)
        assertFinderPattern(m2, 0, 0)
        assertFinderPattern(m2, m2.size - 7, 0)
        assertFinderPattern(m2, 0, m2.size - 7)
    }

    @Test
    fun rejectsPayloadExceedingMaxCapacity() {
        assertFailsWith<IllegalStateException> {
            PonifyQrCode.encode("x".repeat(300))
        }
    }
}
