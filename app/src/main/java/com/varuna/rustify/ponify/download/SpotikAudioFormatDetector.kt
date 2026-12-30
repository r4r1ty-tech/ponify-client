package com.varuna.rustify.ponify.download

import java.io.File
import java.util.Locale
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/** Actual container/codec detection by file bytes (never by file extension). */
object SpotikAudioFormatDetector {
    private const val HEADER_BYTES = 512

    fun detectMagic(file: File): String? {
        if (!file.isFile) return null
        val header = file.inputStream().use { input ->
            val buffer = ByteArray(HEADER_BYTES)
            val read = input.read(buffer)
            if (read <= 0) ByteArray(0) else buffer.copyOf(read)
        }
        return detectMagic(header)
    }

    fun detectMagic(header: ByteArray): String? {
        if (header.size >= 4 &&
            header[0] == 'f'.code.toByte() && header[1] == 'L'.code.toByte() &&
            header[2] == 'a'.code.toByte() && header[3] == 'C'.code.toByte()
        ) return "flac"

        if (header.size >= 12 &&
            header.ascii(0, 4) == "RIFF" && header.ascii(8, 4) == "WAVE"
        ) return "wav"

        if (header.size >= 12 && header.ascii(0, 4) == "FORM") {
            val kind = header.ascii(8, 4)
            if (kind == "AIFF" || kind == "AIFC") return "aiff"
        }

        if (header.size >= 12 && header.ascii(4, 4) == "ftyp") {
            return "m4a"
        }

        if (header.size >= 4 && header.ascii(0, 4) == "OggS") {
            val text = String(header, Charsets.ISO_8859_1)
            return when {
                text.contains("OpusHead") -> "opus"
                text.contains("vorbis") -> "ogg"
                else -> "ogg"
            }
        }

        if (header.size >= 3 && header.ascii(0, 3) == "ID3") return "mp3"
        if (header.size >= 2 && (header[0].toInt() and 0xff) == 0xff &&
            (header[1].toInt() and 0xe0) == 0xe0
        ) {
            val layer = (header[1].toInt() shr 1) and 0x03
            return if (layer == 0) "aac" else "mp3"
        }

        if (header.size >= 4 && header.ascii(0, 4) == "MAC ") return "ape"
        if (header.size >= 4 && header.ascii(0, 4) == "wvpk") return "wavpack"
        return null
    }

    fun declaredFormatFromUrl(url: String?): String? {
        if (url.isNullOrBlank()) return null
        val path = url.trim().toHttpUrlOrNull()?.encodedPath
            ?: url.substringBefore('?').substringBefore('#')
        val ext = path.substringAfterLast('/', path).substringAfterLast('.', "")
            .lowercase(Locale.ROOT)
            .let { if (it == "wave") "wav" else if (it == "oga") "ogg" else it }
        return ext.takeIf { it in KNOWN_FORMATS }
    }

    fun declaredFormatFromMime(contentType: String?): String? {
        if (contentType.isNullOrBlank()) return null
        return when (contentType.substringBefore(';').trim().lowercase(Locale.ROOT)) {
            "audio/flac", "audio/x-flac" -> "flac"
            "audio/mpeg", "audio/mp3" -> "mp3"
            "audio/opus" -> "opus"
            "audio/ogg", "application/ogg" -> "ogg"
            "audio/mp4", "audio/x-m4a", "audio/m4a" -> "m4a"
            "audio/aac" -> "aac"
            "audio/wav", "audio/x-wav" -> "wav"
            "audio/aiff", "audio/x-aiff" -> "aiff"
            else -> null
        }
    }

    /** True when a declared extension/MIME agrees with the actual detected format. */
    fun matchesDeclared(declared: String?, actual: String, actualCodec: String? = null): Boolean {
        if (declared.isNullOrBlank()) return true
        return SpotikDownloadPolicy.formatMatches(declared, actual, actualCodec)
    }

    private fun ByteArray.ascii(offset: Int, length: Int): String {
        if (offset + length > size) return ""
        return String(this, offset, length, Charsets.ISO_8859_1)
    }

    val KNOWN_FORMATS = setOf(
        "flac", "mp3", "opus", "ogg", "m4a", "mp4", "aac", "wav",
        "aiff", "aif", "alac", "ape", "wv", "wavpack",
    )
}
