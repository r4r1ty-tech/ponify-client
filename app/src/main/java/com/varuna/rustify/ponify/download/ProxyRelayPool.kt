package com.varuna.rustify.ponify.download

import java.util.Locale
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/**
 * Normalizes, health-scores, and circuit-breaks a pool of Ponify proxy/relay base URLs.
 *
 * Rules:
 * - HTTPS-only, except `http://127.0.0.1` and `http://localhost` (with optional port) for tests/local.
 * - Rejects URLs containing userinfo (`user:pass@host`).
 * - Deduplicates normalized URLs preserving order, capped at [MAX_RELAYS].
 * - Circuit breaker:
 *   - `CLOSED` -> `OPEN` for [BASE_COOLDOWN_MS] (60s) on `>= 2` consecutive failures or immediately
 *     on `502`/`503`/`504`, EOF, or timeout.
 *   - `OPEN` -> `HALF_OPEN` after cooldown elapses to allow a single probe.
 *   - `HALF_OPEN` success -> `CLOSED`; failure -> `OPEN` with doubled cooldown up to [MAX_COOLDOWN_MS] (300s).
 * - All-OPEN safety valve: when every relay is `OPEN`, selects the one with the oldest cooldown expiry.
 */
class ProxyRelayPool(
    primaryUrl: String,
    mirrorUrls: List<String> = emptyList(),
    private val nowMs: () -> Long = System::currentTimeMillis,
) {
    enum class CircuitState { CLOSED, OPEN, HALF_OPEN }

    data class RelaySnapshot(
        val url: String,
        val state: CircuitState,
        val healthScore: Double,
        val consecutiveFailures: Int,
        val openUntilMs: Long,
        val cooldownMs: Long,
    )

    private class RelayNode(val url: String) {
        var state: CircuitState = CircuitState.CLOSED
        var healthScore: Double = INITIAL_HEALTH_SCORE
        var consecutiveFailures: Int = 0
        var openUntilMs: Long = 0L
        var cooldownMs: Long = 0L
        var lastLatencyMs: Double = 0.0
    }

    private val nodes: List<RelayNode> = normalizeUrls(listOf(primaryUrl) + mirrorUrls)
        .map(::RelayNode)

    val size: Int get() = nodes.size

    fun isEmpty(): Boolean = nodes.isEmpty()

    @Synchronized
    fun allUrls(): List<String> = nodes.map { it.url }

    /**
     * Picks the healthiest available relay URL. Transitions expired `OPEN` nodes to `HALF_OPEN`.
     * When all nodes are `OPEN`, falls back to the node whose cooldown expires earliest (oldest).
     */
    @Synchronized
    fun selectRelay(exclude: Set<String> = emptySet()): String? {
        if (nodes.isEmpty()) return null
        val now = nowMs()
        nodes.forEach { node ->
            if (node.state == CircuitState.OPEN && now >= node.openUntilMs) {
                node.state = CircuitState.HALF_OPEN
            }
        }

        val candidates = nodes.filterNot { it.url in exclude }.ifEmpty { nodes }

        val closed = candidates.filter { it.state == CircuitState.CLOSED }
        if (closed.isNotEmpty()) {
            return closed.maxByOrNull { it.healthScore }?.url
        }

        val halfOpen = candidates.filter { it.state == CircuitState.HALF_OPEN }
        if (halfOpen.isNotEmpty()) {
            return halfOpen.maxByOrNull { it.healthScore }?.url
        }

        // All-OPEN safety valve: pick the node with the oldest (smallest) openUntilMs.
        return candidates.minByOrNull { it.openUntilMs }?.url
    }

    @Synchronized
    fun recordSuccess(url: String, latencyMs: Long = 0L) {
        val node = nodes.firstOrNull { it.url == normalizeUrl(url) } ?: return
        node.state = CircuitState.CLOSED
        node.consecutiveFailures = 0
        node.openUntilMs = 0L
        node.cooldownMs = 0L
        val latencyPenalty = (latencyMs.coerceAtLeast(0L).toDouble() / 10_000.0).coerceIn(0.0, 0.35)
        val sample = (1.0 - latencyPenalty).coerceIn(0.0, 1.0)
        node.healthScore = EWMA_ALPHA * sample + (1.0 - EWMA_ALPHA) * node.healthScore
        node.lastLatencyMs = latencyMs.coerceAtLeast(0L).toDouble()
    }

    @Synchronized
    fun recordFailure(
        url: String,
        httpCode: Int? = null,
        isEofOrTimeout: Boolean = false,
    ) {
        val node = nodes.firstOrNull { it.url == normalizeUrl(url) } ?: return
        val now = nowMs()
        if (node.state == CircuitState.OPEN && now >= node.openUntilMs) {
            node.state = CircuitState.HALF_OPEN
        }
        node.consecutiveFailures += 1
        node.healthScore = EWMA_ALPHA * 0.0 + (1.0 - EWMA_ALPHA) * node.healthScore

        val immediateTrip = isEofOrTimeout || httpCode == 502 || httpCode == 503 || httpCode == 504
        val shouldOpen = when (node.state) {
            CircuitState.HALF_OPEN -> true
            CircuitState.CLOSED -> immediateTrip || node.consecutiveFailures >= OPEN_FAILURE_THRESHOLD
            CircuitState.OPEN -> true
        }
        if (shouldOpen) {
            val nextCooldown = when (node.state) {
                CircuitState.HALF_OPEN -> (node.cooldownMs.coerceAtLeast(BASE_COOLDOWN_MS) * 2L)
                    .coerceAtMost(MAX_COOLDOWN_MS)
                CircuitState.OPEN -> node.cooldownMs.coerceAtLeast(BASE_COOLDOWN_MS)
                    .coerceAtMost(MAX_COOLDOWN_MS)
                CircuitState.CLOSED -> BASE_COOLDOWN_MS
            }
            node.state = CircuitState.OPEN
            node.cooldownMs = nextCooldown
            node.openUntilMs = now + nextCooldown
        }
    }

    @Synchronized
    fun snapshot(): List<RelaySnapshot> {
        val now = nowMs()
        return nodes.map { node ->
            val effectiveState = if (node.state == CircuitState.OPEN && now >= node.openUntilMs) {
                CircuitState.HALF_OPEN
            } else {
                node.state
            }
            RelaySnapshot(
                url = node.url,
                state = effectiveState,
                healthScore = node.healthScore,
                consecutiveFailures = node.consecutiveFailures,
                openUntilMs = node.openUntilMs,
                cooldownMs = node.cooldownMs,
            )
        }
    }

    companion object {
        const val MAX_RELAYS = 10
        const val OPEN_FAILURE_THRESHOLD = 2
        const val BASE_COOLDOWN_MS = 60_000L
        const val MAX_COOLDOWN_MS = 300_000L
        private const val INITIAL_HEALTH_SCORE = 1.0
        private const val EWMA_ALPHA = 0.3

        /** Splits a comma/whitespace/newline-separated string into normalized, valid mirror URLs. */
        fun parseMirrors(raw: String?): List<String> {
            if (raw.isNullOrBlank()) return emptyList()
            val parts = raw.split(',', '\n', '\r', ';', ' ', '\t')
            return normalizeUrls(parts)
        }

        fun normalizeUrls(urls: Iterable<String>): List<String> {
            val seen = LinkedHashSet<String>()
            for (raw in urls) {
                val normalized = normalizeUrl(raw) ?: continue
                seen.add(normalized)
                if (seen.size >= MAX_RELAYS) break
            }
            return seen.toList()
        }

        /**
         * Returns a normalized base URL without trailing slash, or `null` if invalid.
         * HTTPS-only except `http://127.0.0.1` and `http://localhost`; rejects userinfo.
         */
        fun normalizeUrl(raw: String): String? {
            val trimmed = raw.trim().trimEnd('/')
            if (trimmed.isEmpty()) return null
            val parsed = trimmed.toHttpUrlOrNull() ?: return null
            if (parsed.username.isNotEmpty() || parsed.password.isNotEmpty()) return null
            val scheme = parsed.scheme.lowercase(Locale.ROOT)
            val host = parsed.host.lowercase(Locale.ROOT)
            val allowed = when (scheme) {
                "https" -> true
                "http" -> host == "127.0.0.1" || host == "localhost"
                else -> false
            }
            if (!allowed) return null
            return parsed.newBuilder()
                .query(null)
                .fragment(null)
                .build()
                .toString()
                .trimEnd('/')
        }
    }
}
