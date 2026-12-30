package com.varuna.rustify.ui.spotik

import com.varuna.rustify.bridge.LyricsResult

/** One timed LRC line. [timeMs] is the effective (offset-applied) start time. */
data class PonifyLrcLine(val timeMs: Long, val text: String)

/** What the lyrics sheet renders: synced lines (preferred) and/or plain text fallback. */
data class PonifyLyricsDisplay(
    val synced: List<PonifyLrcLine> = emptyList(),
    val plain: String? = null,
) {
    val isEmpty: Boolean get() = synced.isEmpty() && plain.isNullOrBlank()
}

private val lrcOffsetTag = Regex("""\[offset:\s*([+-]?\d+)\s*]""", RegexOption.IGNORE_CASE)
private val lrcLineTag = Regex("""^\[(\d{1,3}):(\d{1,2})(?:[.:](\d{1,3}))?]""")

/**
 * Pure LRC parser: `[mm:ss]`, `[mm:ss.xx]`, `[mm:ss.xxx]`, several timestamps on one line,
 * `[offset:ms]` (positive advances lyrics, i.e. effective time = stamp - offset, matching the
 * app's LyricsOffsetStore convention), empty lines skipped, metadata/untimed lines ignored.
 */
fun parsePonifyLrc(raw: String?): List<PonifyLrcLine> {
    if (raw.isNullOrBlank()) return emptyList()
    val lines = raw.replace("\r\n", "\n").replace('\r', '\n').lines()
    val offset = lines.asSequence().mapNotNull { lrcOffsetTag.find(it) }
        .firstOrNull()?.groupValues?.getOrNull(1)?.toLongOrNull() ?: 0L
    val out = ArrayList<PonifyLrcLine>()
    for (rawLine in lines) {
        var rest = rawLine.trim()
        if (rest.isEmpty()) continue
        val times = ArrayList<Long>()
        while (true) {
            val m = lrcLineTag.find(rest) ?: break
            if (m.range.first != 0) break
            val minute = m.groupValues[1].toLongOrNull() ?: break
            val second = m.groupValues[2].toLongOrNull() ?: break
            if (second >= 60) break
            val frac = m.groupValues[3]
            val millis = if (frac.isEmpty()) 0L else frac.padEnd(3, '0').take(3).toLong()
            times += minute * 60_000L + second * 1_000L + millis
            rest = rest.substring(m.range.last + 1).trimStart()
        }
        if (times.isEmpty()) continue
        val text = rest.trim()
        if (text.isEmpty()) continue
        for (t in times) out += PonifyLrcLine((t - offset).coerceAtLeast(0L), text)
    }
    return out.sortedBy { it.timeMs }
}

/** Index of the line active at [positionMs] (largest time <= position), or -1 before the first line. */
fun ponifyCurrentLrcLine(lines: List<PonifyLrcLine>, positionMs: Long): Int {
    if (lines.isEmpty()) return -1
    var lo = 0
    var hi = lines.size - 1
    var answer = -1
    while (lo <= hi) {
        val mid = (lo + hi) ushr 1
        if (lines[mid].timeMs <= positionMs) {
            answer = mid
            lo = mid + 1
        } else {
            hi = mid - 1
        }
    }
    return answer
}

/**
 * Combine embedded/local lyrics with SQLite manifest lyrics. Local synced lines win over
 * manifest synced LRC; plain text falls back from local to manifest.
 */
fun ponifyLyricsFor(local: LyricsResult?, manifest: PonifyLyrics?): PonifyLyricsDisplay {
    val localSynced = local?.synced.orEmpty()
        .map { PonifyLrcLine(it.timeMs, it.text) }
        .filter { it.text.isNotBlank() }
        .sortedBy { it.timeMs }
    val manifestSynced = parsePonifyLrc(manifest?.synced)
    val synced = localSynced.ifEmpty { manifestSynced }
    val plain = local?.plain?.takeIf { it.isNotBlank() }
        ?: manifest?.plain?.takeIf { it.isNotBlank() }
    return PonifyLyricsDisplay(synced = synced, plain = plain)
}
