package com.varuna.rustify.spotik.core

/**
 * Stateful HLC with server offset, observation of remote timestamps and 5-minute future-skew guard
 * (`docs/protocol.md` §2). `nowMs` defaults to wall clock provided by the platform caller.
 */
class HlcClock(private val wallMs: () -> Long = ::spotikNowMs) {
    var lastTs: String? = null
        private set
    var offsetMs: Long = 0L
        private set

    fun restore(last: String?, offset: Long) {
        lastTs = last?.takeIf { Hlc.isValid(it) }
        offsetMs = offset
    }

    fun observe(ts: String?) {
        if (ts == null || !Hlc.isValid(ts)) return
        val cur = lastTs
        if (cur == null || ts > cur) lastTs = ts
    }

    fun observe(stamp: Long) {
        val ts = Hlc.format(stamp)
        val cur = lastTs
        if (cur == null || ts > cur) lastTs = ts
    }

    fun adoptServerTime(serverUnixMs: Long, rttMs: Long, localNowMs: Long = wallMs()) {
        // Estimate server time at the moment of the response: server was sampled about half an RTT ago.
        val estimated = serverUnixMs + rttMs / 2
        offsetMs = estimated - localNowMs
        val localNowServer = localNowMs + offsetMs
        if (lastTs == null || Hlc.parseMs(lastTs!!)!! < localNowServer) lastTs = Hlc.format(localNowServer)
    }

    fun next(): String {
        val ts = Hlc.next(lastTs, wallMs() + offsetMs)
        lastTs = ts
        return ts
    }

    fun serverNowMs(): Long = wallMs() + offsetMs

    fun withinFutureSkew(ts: String, serverNowMs: Long = serverNowMs()): Boolean =
        Hlc.isWithinFutureSkew(ts, serverNowMs, Hlc.MAX_FUTURE_SKEW_MS)
}
