package com.varuna.rustify.spotik.core

/**
 * Hybrid logical clock helpers for Spotik (`docs/protocol.md` §2).
 *
 * Timestamps are canonical 24-character UTC strings (`YYYY-MM-DDTHH:MM:SS.mmmZ`); lexicographic
 * comparison equals chronological order. Kept dependency-free so the same code runs on the JVM
 * desktop and Android targets of the planned KMP module.
 */
object Hlc {
    /** Maximum accepted clock skew ahead of the server (`protocol.MaxFutureSkew`). */
    const val MAX_FUTURE_SKEW_MS: Long = 5 * 60 * 1000L

    private val tsRegex = Regex("""^\d{4}-\d{2}-\d{2}T\d{2}:\d{2}:\d{2}\.\d{3}Z$""")

    /** `next = max(nowUtc, last + 1ms)`, millisecond precision. */
    fun next(lastTs: String?, nowMs: Long): String {
        val lastMs = lastTs?.let(::parseMs)
        val candidate = if (lastMs != null && lastMs >= nowMs) lastMs + 1 else nowMs
        return format(candidate)
    }

    fun isValid(ts: String): Boolean = parseMs(ts) != null

    fun parseMs(ts: String): Long? {
        if (!tsRegex.matches(ts)) return null
        val year = ts.substring(0, 4).toIntOrNull() ?: return null
        val month = ts.substring(5, 7).toIntOrNull() ?: return null
        val day = ts.substring(8, 10).toIntOrNull() ?: return null
        val hour = ts.substring(11, 13).toIntOrNull() ?: return null
        val minute = ts.substring(14, 16).toIntOrNull() ?: return null
        val second = ts.substring(17, 19).toIntOrNull() ?: return null
        val milli = ts.substring(20, 23).toIntOrNull() ?: return null
        if (month !in 1..12 || day !in 1..31 || hour !in 0..23 || minute !in 0..59 || second !in 0..59) {
            return null
        }
        val days = daysFromCivil(year.toLong(), month, day)
        // Reject non-existent dates such as 2026-02-30 by round-tripping the civil date.
        val (cy, cm, cd) = civilFromDays(days)
        if (cy != year.toLong() || cm != month || cd != day) return null
        return days * 86_400_000L + hour * 3_600_000L + minute * 60_000L + second * 1_000L + milli
    }

    fun format(epochMs: Long): String {
        val days = floorDiv(epochMs, 86_400_000L)
        val msOfDay = epochMs - days * 86_400_000L
        val (year, month, day) = civilFromDays(days)
        val hour = (msOfDay / 3_600_000L).toInt()
        val minute = ((msOfDay % 3_600_000L) / 60_000L).toInt()
        val second = ((msOfDay % 60_000L) / 1_000L).toInt()
        val milli = (msOfDay % 1_000L).toInt()
        return buildString(24) {
            append(year.toString().padStart(4, '0'))
            append('-')
            append(month.toString().padStart(2, '0'))
            append('-')
            append(day.toString().padStart(2, '0'))
            append('T')
            append(hour.toString().padStart(2, '0'))
            append(':')
            append(minute.toString().padStart(2, '0'))
            append(':')
            append(second.toString().padStart(2, '0'))
            append('.')
            append(milli.toString().padStart(3, '0'))
            append('Z')
        }
    }

    /** True when [ts] is no more than [maxSkewMs] ahead of [serverNowMs]. */
    fun isWithinFutureSkew(ts: String, serverNowMs: Long, maxSkewMs: Long = MAX_FUTURE_SKEW_MS): Boolean {
        val ms = parseMs(ts) ?: return false
        return ms - serverNowMs <= maxSkewMs
    }

    private fun floorDiv(a: Long, b: Long): Long {
        val q = a / b
        return if ((a % b != 0L) && ((a < 0) != (b < 0))) q - 1 else q
    }

    // Howard Hinnant's civil calendar algorithms (public domain), valid for all proleptic Gregorian dates.
    private fun daysFromCivil(year: Long, month: Int, day: Int): Long {
        val y = if (month <= 2) year - 1 else year
        val era = (if (y >= 0) y else y - 399) / 400
        val yoe = y - era * 400
        val m = month.toLong()
        val doy = (153 * (m + (if (m > 2) -3 else 9)) + 2) / 5 + day - 1
        val doe = yoe * 365 + yoe / 4 - yoe / 100 + doy
        return era * 146_097 + doe - 719_468
    }

    private fun civilFromDays(days: Long): Triple<Long, Int, Int> {
        val z = days + 719_468
        val era = (if (z >= 0) z else z - 146_096) / 146_097
        val doe = z - era * 146_097
        val yoe = (doe - doe / 1_460 + doe / 36_524 - doe / 146_096) / 365
        val y = yoe + era * 400
        val doy = doe - (365 * yoe + yoe / 4 - yoe / 100)
        val mp = (5 * doy + 2) / 153
        val d = doy - (153 * mp + 2) / 5 + 1
        val m = mp + if (mp < 10) 3 else -9
        return Triple(if (m <= 2) y + 1 else y, m.toInt(), d.toInt())
    }
}
