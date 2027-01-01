package com.varuna.rustify.ponify.download

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ProxyRelayPoolTest {

    @Test
    fun normalizesValidatesDeduplicatesAndCapsAtTen() {
        val mirrors = listOf(
            "https://mirror1.example.com/",
            "http://insecure.example.com",
            "https://user:pass@secret.example.com",
            "https://mirror1.example.com",
            "http://127.0.0.1:8080/",
            "http://localhost:9090/",
        ) + (2..15).map { "https://m$it.example.com" }

        val pool = ProxyRelayPool(
            primaryUrl = "https://primary.example.com/",
            mirrorUrls = mirrors,
        )
        val urls = pool.allUrls()
        assertEquals(ProxyRelayPool.MAX_RELAYS, urls.size)
        assertEquals("https://primary.example.com", urls[0])
        assertEquals("https://mirror1.example.com", urls[1])
        assertTrue(urls.contains("http://127.0.0.1:8080"))
        assertTrue(urls.contains("http://localhost:9090"))
        assertTrue(urls.none { it.contains("insecure.example.com") })
        assertTrue(urls.none { it.contains("secret.example.com") })
    }

    @Test
    fun circuitBreakerTransitionsClosedOpenHalfOpenAndBacksOff() {
        var now = 1_000L
        val pool = ProxyRelayPool(
            primaryUrl = "https://a.example.com",
            mirrorUrls = listOf("https://b.example.com"),
            nowMs = { now },
        )
        assertEquals("https://a.example.com", pool.selectRelay())

        // Single non-502/503/504 failure keeps CLOSED but lowers health score so B wins.
        pool.recordFailure("https://a.example.com", httpCode = 500)
        assertEquals(ProxyRelayPool.CircuitState.CLOSED, pool.snapshot()[0].state)
        assertEquals("https://b.example.com", pool.selectRelay())

        // Second failure trips A to OPEN for 60s.
        pool.recordFailure("https://a.example.com", httpCode = 500)
        assertEquals(ProxyRelayPool.CircuitState.OPEN, pool.snapshot()[0].state)
        assertEquals(now + 60_000L, pool.snapshot()[0].openUntilMs)

        // Advance past cooldown -> HALF_OPEN probe.
        now += 60_001L
        assertEquals(ProxyRelayPool.CircuitState.HALF_OPEN, pool.snapshot()[0].state)

        // Failure in HALF_OPEN re-opens with doubled cooldown (120s).
        pool.recordFailure("https://a.example.com", isEofOrTimeout = true)
        assertEquals(ProxyRelayPool.CircuitState.OPEN, pool.snapshot()[0].state)
        assertEquals(120_000L, pool.snapshot()[0].cooldownMs)

        // Advance past 120s, succeed -> CLOSED again.
        now += 120_001L
        pool.recordSuccess("https://a.example.com", latencyMs = 50L)
        assertEquals(ProxyRelayPool.CircuitState.CLOSED, pool.snapshot()[0].state)
        assertEquals(0, pool.snapshot()[0].consecutiveFailures)
    }

    @Test
    fun allOpenSafetyValvePicksOldestCooldownAndEwmaFavorsHealthyRelay() {
        var now = 10_000L
        val pool = ProxyRelayPool(
            primaryUrl = "https://a.example.com",
            mirrorUrls = listOf("https://b.example.com"),
            nowMs = { now },
        )

        // Trip A at t=10_000 (openUntil=70_000), trip B at t=20_000 (openUntil=80_000).
        pool.recordFailure("https://a.example.com", httpCode = 502)
        now = 20_000L
        pool.recordFailure("https://b.example.com", httpCode = 503)
        assertEquals("https://a.example.com", pool.selectRelay())

        // Recover both; B has much lower latency/higher EWMA after A has a slow response.
        pool.recordSuccess("https://a.example.com", latencyMs = 9_000L)
        pool.recordSuccess("https://b.example.com", latencyMs = 40L)
        pool.recordSuccess("https://b.example.com", latencyMs = 40L)
        assertEquals("https://b.example.com", pool.selectRelay())
    }
}
