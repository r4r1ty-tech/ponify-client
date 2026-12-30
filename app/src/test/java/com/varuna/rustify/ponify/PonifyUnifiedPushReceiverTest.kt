package com.varuna.rustify.ponify

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class PonifyUnifiedPushReceiverTest {

    @Test
    fun `parses valid ponify_connect_wake payload`() {
        val raw = """{"type":"ponify_connect_wake","cmd_id":"cmd-42","from_device_id":"linux-1","event_type":"transfer","extra":123}"""
        val event = PonifyWakeMessageParser.parse(raw.toByteArray(Charsets.UTF_8))
        assertNotNull(event)
        assertEquals(PonifyWakeMessageParser.WAKE_TYPE, event!!.type)
        assertEquals("cmd-42", event.cmdId)
        assertEquals("linux-1", event.fromDeviceId)
        assertEquals("transfer", event.eventType)
    }

    @Test
    fun `returns null for wrong type, garbage, empty, and oversized payloads`() {
        assertNull(PonifyWakeMessageParser.parse(null as ByteArray?))
        assertNull(PonifyWakeMessageParser.parse(ByteArray(0)))
        assertNull(PonifyWakeMessageParser.parse("not json".toByteArray(Charsets.UTF_8)))
        assertNull(PonifyWakeMessageParser.parse("[1,2,3]".toByteArray(Charsets.UTF_8)))
        assertNull(PonifyWakeMessageParser.parse("""{"type":"other_event"}""".toByteArray(Charsets.UTF_8)))
        assertNull(PonifyWakeMessageParser.parse("""{"cmd_id":"missing-type"}""".toByteArray(Charsets.UTF_8)))
        val oversized = ByteArray(PonifyWakeMessageParser.MAX_PAYLOAD_BYTES + 1) { 'a'.code.toByte() }
        assertNull(PonifyWakeMessageParser.parse(oversized))
    }

    @Test
    fun `selectDistributor prefers io heckel ntfy`() {
        val chosen = PonifyUnifiedPushManager.selectDistributor(
            listOf("org.example.push", "io.heckel.ntfy", "com.other.dist")
        )
        assertEquals(PonifyUnifiedPushManager.PREFERRED_DISTRIBUTOR_NTFY, chosen)
    }

    @Test
    fun `selectDistributor falls back to first non-blank or null`() {
        assertEquals("org.example.push", PonifyUnifiedPushManager.selectDistributor(listOf(" ", "org.example.push")))
        assertNull(PonifyUnifiedPushManager.selectDistributor(emptyList()))
        assertNull(PonifyUnifiedPushManager.selectDistributor(listOf("   ")))
    }
}
