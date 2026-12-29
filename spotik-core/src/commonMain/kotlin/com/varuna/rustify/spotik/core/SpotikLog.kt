package com.varuna.rustify.spotik.core

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * Spotik log lines carry the `Spotik` tag and never contain secrets: every known secret value is
 * replaced with `<скрыто>` before the line leaves the process.
 */
object SpotikLog {
    private val secrets = LinkedHashSet<String>()

    fun registerSecret(value: String?) {
        if (!value.isNullOrEmpty()) secrets += value
    }

    fun redact(message: String): String {
        var result = message
        for (secret in secrets) {
            if (secret.isNotEmpty() && secret in result) result = result.replace(secret, "<скрыто>")
        }
        // Defensive: drop anything that looks like an Authorization header value.
        result = result.replace(Regex("""(?i)(Bearer\s+)[A-Za-z0-9._~+/-]+=*"""), "${'$'}1<скрыто>")
        return result
    }

    fun line(message: String): String = "[Spotik] ${redact(message)}"

    fun reportJson(report: SyncReport): JsonObject = buildJsonObject {
        put("protocol", report.protocol)
        put("server_time", report.serverTime.time)
        put("first_sync", report.firstSync)
        put("snapshot_tracks", report.snapshotTracks)
        put("tombstones", report.tombstones)
        put("accepted", report.accepted)
        put("duplicates", report.duplicates)
        put("pulled_ops", report.pulledOps)
        put("cursor", report.cursor)
        put("clock_source", report.clockSource)
        put("warnings", kotlinx.serialization.json.JsonArray(report.warnings.map { JsonPrimitive(it) }))
    }
}
