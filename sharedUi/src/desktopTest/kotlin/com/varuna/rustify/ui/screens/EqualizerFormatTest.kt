package com.varuna.rustify.ui.screens

import kotlin.test.Test
import kotlin.test.assertEquals

class EqualizerFormatTest {
    @Test
    fun formatFrequencyHandlesHzAndDecimalKHz() {
        assertEquals("60 Hz", formatEqFrequency(60))
        assertEquals("230 Hz", formatEqFrequency(230))
        assertEquals("910 Hz", formatEqFrequency(910))
        assertEquals("1 kHz", formatEqFrequency(1000))
        assertEquals("3.6 kHz", formatEqFrequency(3600))
        assertEquals("14 kHz", formatEqFrequency(14000))
        assertEquals("16 kHz", formatEqFrequency(16000))
        assertEquals("1.1 kHz", formatEqFrequency(1050))
        assertEquals("1 kHz", formatEqFrequency(1049))
    }

    @Test
    fun formatGainDbRoundsToWholeDbWithSign() {
        assertEquals("0 dB", formatEqGainDb(0))
        assertEquals("0 dB", formatEqGainDb(49))
        assertEquals("0 dB", formatEqGainDb(-49))
        assertEquals("+1 dB", formatEqGainDb(50))
        assertEquals("+1 dB", formatEqGainDb(99))
        assertEquals("+2 dB", formatEqGainDb(199))
        assertEquals("+2 dB", formatEqGainDb(200))
        assertEquals("-1 dB", formatEqGainDb(-99))
        assertEquals("-3 dB", formatEqGainDb(-300))
        assertEquals("-15 dB", formatEqGainDb(-1500))
        assertEquals("+15 dB", formatEqGainDb(1500))
    }
}
