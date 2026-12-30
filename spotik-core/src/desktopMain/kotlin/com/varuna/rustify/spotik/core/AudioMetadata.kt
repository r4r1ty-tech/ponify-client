package com.varuna.rustify.spotik.core

import java.io.BufferedInputStream
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.EOFException
import java.io.FileInputStream
import java.io.InputStream
import java.io.RandomAccessFile
import java.math.BigInteger
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.Charset
import java.nio.file.Files
import java.nio.file.Path
import java.security.MessageDigest

data class AudioTags(
    val title: String?,
    val artists: List<String>,
    val album: String?,
    val albumArtist: String?,
    val isrc: String?,
    val trackNo: Long?,
    val discNo: Long?,
    val releaseDate: String?,
    val durationMs: Long?,
    val format: String,
    val label: String? = null,
    val lyrics: String? = null,
    /** LRC text from SYNCEDLYRICS or an LRC-formatted LYRICS/USLT tag (plain lyrics kept as-is). */
    val syncedLyrics: String? = null,
    val genres: List<String> = emptyList(),
)

class AudioParseException(message: String) : Exception(message)

/**
 * Dependency-free metadata reader for FLAC (STREAMINFO + Vorbis comments), Ogg Opus
 * (OpusHead/OpusTags + granule duration) and MP3 (ID3v2 + basic MPEG frame header).
 * Avoids spawning ffprobe/ffmpeg and works headless in the minimal jlink runtime.
 */
object AudioMetadataParser {
    private val crockford = "0123456789ABCDEFGHJKMNPQRSTVWXYZ"
    private val sha256Regex = Regex("^[0-9a-f]{64}$")

    fun audioFormatFor(path: Path): String? = when (path.fileName.toString().substringAfterLast('.', "").lowercase()) {
        "flac" -> "flac"
        "opus", "ogg", "oga" -> "opus"
        "mp3" -> "mp3"
        else -> null
    }

    fun isSupportedAudio(path: Path): Boolean = audioFormatFor(path) != null

    fun read(path: Path): AudioTags {
        return when (audioFormatFor(path)) {
            "flac" -> parseFlac(path)
            "opus" -> parseOggOpus(path)
            "mp3" -> parseMp3(path)
            else -> throw AudioParseException("unsupported audio extension: ${path.fileName}")
        }
    }

    fun parseFlac(path: Path): AudioTags {
        DataInputStream(BufferedInputStream(FileInputStream(path.toFile()), 128 * 1024)).use { input ->
            val magic = readExact(input, 4)
            if (String(magic, Charsets.US_ASCII) != "fLaC") throw AudioParseException("not a FLAC file: $path")
            var streamInfo: ByteArray? = null
            var comments: List<Pair<String, String>> = emptyList()
            while (true) {
                val head = input.read()
                if (head < 0) break
                val last = (head and 0x80) != 0
                val type = head and 0x7F
                val len = (input.read().also { if (it < 0) throw EOFException("truncated FLAC block") } shl 16) or
                    (input.read().also { if (it < 0) throw EOFException("truncated FLAC block") } shl 8) or
                    (input.read().also { if (it < 0) throw EOFException("truncated FLAC block") })
                when (type) {
                    0 -> {
                        if (len > 16 * 1024 * 1024) throw AudioParseException("FLAC STREAMINFO too large")
                        val block = readExact(input, len)
                        if (block.size >= 34) streamInfo = block
                    }
                    4 -> {
                        if (len > 32 * 1024 * 1024) throw AudioParseException("FLAC comments too large")
                        comments = parseVorbisComment(readExact(input, len), 0, len)
                    }
                    else -> skipFully(input, len.toLong())
                }
                if (last) break
            }
            var durationMs: Long? = null
            streamInfo?.let { b ->
                val v = ((b[10].toLong() and 0xFF) shl 56) or
                    ((b[11].toLong() and 0xFF) shl 48) or
                    ((b[12].toLong() and 0xFF) shl 40) or
                    ((b[13].toLong() and 0xFF) shl 32) or
                    ((b[14].toLong() and 0xFF) shl 24) or
                    ((b[15].toLong() and 0xFF) shl 16) or
                    ((b[16].toLong() and 0xFF) shl 8) or
                    (b[17].toLong() and 0xFF)
                val sampleRate = ((v ushr 44) and 0xFFFFF).toInt()
                val totalSamples = v and 0xFFFFFFFFFL
                if (sampleRate > 0 && totalSamples > 0) durationMs = (totalSamples * 1000L + sampleRate / 2) / sampleRate
            }
            return tagsFromComments("flac", comments, durationMs)
        }
    }

    fun parseOggOpus(path: Path): AudioTags {
        BufferedInputStream(FileInputStream(path.toFile()), 128 * 1024).use { input ->
            val header = ByteArray(27)
            val packet = ByteArrayOutputStream()
            var packetIndex = 0
            var preSkip = 0
            var maxGranule = -1L
            var sawOpusHead = false
            var sawOpusTags = false
            var comments: List<Pair<String, String>> = emptyList()
            while (readFully(input, header)) {
                if (header[0] != 'O'.code.toByte() || header[1] != 'g'.code.toByte() ||
                    header[2] != 'g'.code.toByte() || header[3] != 'S'.code.toByte()
                ) throw AudioParseException("not an Ogg stream: $path")
                val granule = leLong(header, 6)
                val nsegs = header[26].toInt() and 0xFF
                if (nsegs == 0) continue
                val segs = readExact(input, nsegs)
                var total = 0
                for (seg in segs) total += seg.toInt() and 0xFF
                val payload = readExact(input, total)
                var off = 0
                for (seg in segs) {
                    val len = seg.toInt() and 0xFF
                    if (len > 0) packet.write(payload, off, len)
                    off += len
                    if (len < 255) {
                        val bytes = packet.toByteArray()
                        packet.reset()
                        if (!sawOpusHead) {
                            val magic = String(bytes, 0, minOf(bytes.size, 8), Charsets.US_ASCII)
                            if (magic != "OpusHead") throw AudioParseException("missing OpusHead in $path")
                            sawOpusHead = true
                            if (bytes.size >= 12) preSkip = le16(bytes, 10)
                        } else if (!sawOpusTags) {
                            sawOpusTags = true
                            if (bytes.size >= 8 && String(bytes, 0, 8, Charsets.US_ASCII) == "OpusTags") {
                                comments = parseVorbisComment(bytes, 8, bytes.size - 8)
                            }
                        }
                        packetIndex += 1
                    }
                }
                if (packetIndex >= 2 && granule > maxGranule) maxGranule = granule
            }
            if (!sawOpusHead) throw AudioParseException("no OpusHead in $path")
            val durationMs = if (maxGranule > 0) {
                ((maxGranule - preSkip).coerceAtLeast(0L) * 1000L + 24000L) / 48000L
            } else null
            return tagsFromComments("opus", comments, durationMs)
        }
    }

    fun parseMp3(path: Path): AudioTags {
        RandomAccessFile(path.toFile(), "r").use { raf ->
            val length = raf.length()
            var audioStart = 0L
            val head = ByteArray(10)
            if (length >= 10) {
                raf.readFully(head)
                if (head[0] == 'I'.code.toByte() && head[1] == 'D'.code.toByte() && head[2] == '3'.code.toByte()) {
                    val ver = head[3].toInt() and 0xFF
                    val flags = head[5].toInt() and 0xFF
                    val size = syncSafe(head, 6)
                    val tagEnd = 10L + size + (if ((flags and 0x10) != 0) 10L else 0L)
                    audioStart = tagEnd.coerceAtMost(length)
                    val tags = parseId3Frames(raf, ver, 10L, tagEnd.coerceAtMost(length))
                    val comments = tags.map { (k, v) -> k to v }
                    val duration = estimateMp3Duration(raf, length, audioStart)
                    return tagsFromComments("mp3", comments, duration)
                }
            }
            val duration = estimateMp3Duration(raf, length, 0L)
            return tagsFromComments("mp3", emptyList(), duration)
        }
    }

    private fun parseId3Frames(raf: RandomAccessFile, ver: Int, start: Long, end: Long): List<Pair<String, String>> {
        val out = ArrayList<Pair<String, String>>()
        var pos = start
        val header = ByteArray(10)
        while (pos + 10 <= end) {
            raf.seek(pos)
            raf.readFully(header)
            if (header.all { it.toInt() == 0 }) break
            val idLen = if (ver == 2) 3 else 4
            val id = String(header, 0, idLen, Charsets.ISO_8859_1)
            if (!id.all { it.isLetterOrDigit() }) break
            val frameSize: Int
            val headerSize: Int
            if (ver == 2) {
                frameSize = ((header[3].toInt() and 0xFF) shl 16) or
                    ((header[4].toInt() and 0xFF) shl 8) or (header[5].toInt() and 0xFF)
                headerSize = 6
            } else {
                frameSize = if (ver == 4) syncSafe(header, 4) else beInt(header, 4)
                headerSize = 10
            }
            if (frameSize <= 0 || pos + headerSize + frameSize > end) break
            val upperId = id.uppercase()
            val textFrame = when (upperId) {
                "TIT2", "TT2" -> "title"
                "TPE1", "TP1" -> "artist"
                "TALB", "TAL" -> "album"
                "TPE2", "TP2" -> "album_artist"
                "TRCK", "TRK" -> "tracknumber"
                "TPOS", "TPA" -> "discnumber"
                "TYER", "TDRC", "TYE" -> "date"
                "TSRC", "TRC" -> "isrc"
                "TPUB", "TPB" -> "label"
                "TCON", "TCO" -> "genre"
                else -> null
            }
            val isUserText = upperId == "TXXX" || upperId == "TXX"
            val isLyricsFrame = upperId == "USLT" || upperId == "ULT"
            if ((textFrame != null || isUserText || isLyricsFrame) && frameSize <= 1024 * 1024) {
                val data = ByteArray(frameSize)
                raf.readFully(data)
                if (isUserText) {
                    val (description, value) = decodeTxxx(data)
                    if (description.equals("ISRC", ignoreCase = true) && value.isNotBlank()) {
                        out += "isrc" to value.trim()
                    }
                    if ((description.equals("LYRICS", ignoreCase = true) ||
                            description.equals("USLT", ignoreCase = true) ||
                            description.equals("UNSYNCEDLYRICS", ignoreCase = true)) && value.isNotBlank()
                    ) {
                        out += "lyrics" to value
                    }
                    if ((description.equals("SYNCEDLYRICS", ignoreCase = true) ||
                            description.equals("SYNCED_LYRICS", ignoreCase = true)) && value.isNotBlank()
                    ) {
                        out += "syncedlyrics" to value
                    }
                    if ((description.equals("LABEL", ignoreCase = true) ||
                            description.equals("ORGANIZATION", ignoreCase = true)) && value.isNotBlank()
                    ) {
                        out += "label" to value.trim()
                    }
                } else if (isLyricsFrame) {
                    val value = decodeUslt(data)
                    if (value.isNotBlank()) out += "lyrics" to value
                } else if (textFrame != null) {
                    val values = decodeId3Text(data)
                    for (v in values) if (v.isNotEmpty()) out += textFrame to v
                }
            }
            pos += headerSize + frameSize
        }
        return out
    }

    /** USLT/ULT: encoding (1), language (3), description, NUL, text — формат как TXXX без языка. */
    private fun decodeUslt(data: ByteArray): String {
        if (data.isEmpty()) return ""
        if (data.size <= 4) return ""
        val synthetic = ByteArray(1 + data.size - 4)
        synthetic[0] = data[0]
        System.arraycopy(data, 4, synthetic, 1, data.size - 4)
        val (_, value) = decodeTxxx(synthetic)
        return value
    }

    private fun decodeId3Text(data: ByteArray): List<String> =
        decodeId3Raw(data).split('\u0000').map { it.trim() }.filter { it.isNotEmpty() }

    private fun decodeId3Raw(data: ByteArray): String {
        if (data.isEmpty()) return ""
        val encoding = data[0].toInt() and 0xFF
        val body = data.copyOfRange(1, data.size)
        return when (encoding) {
            0 -> String(body, Charsets.ISO_8859_1)
            1 -> decodeUtf16(body, withBom = true)
            2 -> String(body, Charsets.UTF_16BE)
            3 -> String(body, Charsets.UTF_8)
            else -> String(body, Charsets.UTF_8)
        }
    }

    /**
     * TXXX/TXX: encoding byte, NUL-separated description and value (both in that encoding).
     * For UTF-16 each string may carry its own BOM: split the raw bytes on the 2-byte NUL
     * separator and decode description/value independently, stripping BOMs and NUL padding.
     */
    private fun decodeTxxx(data: ByteArray): Pair<String, String> {
        if (data.isEmpty()) return "" to ""
        val encoding = data[0].toInt() and 0xFF
        if (encoding == 1) {
            val body = data.copyOfRange(1, data.size)
            val sep = findUtf16Nul(body)
            val descBytes = if (sep >= 0) body.copyOfRange(0, sep) else body
            val valueBytes = if (sep >= 0) body.copyOfRange(sep + 2, body.size) else ByteArray(0)
            var fallback: Charset = Charsets.UTF_16LE
            val (desc, descCharset) = decodeUtf16TxxxPart(descBytes, fallback)
            fallback = descCharset
            val (value, _) = decodeUtf16TxxxPart(valueBytes, fallback)
            return desc.trimTxxx() to value.trimTxxx()
        }
        val raw = decodeId3Raw(data)
        val parts = raw.split('\u0000')
        val description = parts.firstOrNull().orEmpty().trimTxxx()
        val value = parts.drop(1).joinToString("\u0000").trimTxxx()
        return description to value
    }

    private fun findUtf16Nul(bytes: ByteArray): Int {
        var i = 0
        while (i + 1 < bytes.size) {
            if (bytes[i].toInt() == 0 && bytes[i + 1].toInt() == 0) return i
            i += 2
        }
        return -1
    }

    private fun decodeUtf16TxxxPart(bytes: ByteArray, fallback: Charset): Pair<String, Charset> {
        if (bytes.size >= 2) {
            val b0 = bytes[0].toInt() and 0xFF
            val b1 = bytes[1].toInt() and 0xFF
            if (b0 == 0xFF && b1 == 0xFE) {
                return String(bytes, 2, bytes.size - 2, Charsets.UTF_16LE) to Charsets.UTF_16LE
            }
            if (b0 == 0xFE && b1 == 0xFF) {
                return String(bytes, 2, bytes.size - 2, Charsets.UTF_16BE) to Charsets.UTF_16BE
            }
        }
        return String(bytes, fallback) to fallback
    }

    private fun String.trimTxxx(): String =
        trim { it == '\u0000' || it == '\uFEFF' || it.isWhitespace() }

    private fun decodeUtf16(bytes: ByteArray, withBom: Boolean): String {
        if (withBom && bytes.size >= 2) {
            val b0 = bytes[0].toInt() and 0xFF
            val b1 = bytes[1].toInt() and 0xFF
            val charset = if (b0 == 0xFF && b1 == 0xFE) Charsets.UTF_16LE
            else if (b0 == 0xFE && b1 == 0xFF) Charsets.UTF_16BE
            else Charsets.UTF_16LE
            return String(bytes, 2, bytes.size - 2, charset)
        }
        return String(bytes, Charsets.UTF_16BE)
    }

    private fun estimateMp3Duration(raf: RandomAccessFile, length: Long, audioStart: Long): Long? {
        val scanLen = minOf(4096L, length - audioStart).toInt()
        if (scanLen <= 0) return null
        val buf = ByteArray(scanLen)
        raf.seek(audioStart)
        raf.readFully(buf)
        var offset = 0
        while (offset + 4 <= buf.size) {
            val b0 = buf[offset].toInt() and 0xFF
            val b1 = buf[offset + 1].toInt() and 0xFF
            if (b0 != 0xFF || (b1 and 0xE0) != 0xE0) { offset++; continue }
            val versionBits = (b1 ushr 3) and 3
            val layerBits = (b1 ushr 1) and 3
            val b2 = buf[offset + 2].toInt() and 0xFF
            val b3 = buf[offset + 3].toInt() and 0xFF
            val bitrateIdx = (b2 ushr 4) and 0xF
            val srIdx = (b2 ushr 2) and 3
            if (versionBits == 1 || layerBits == 0 || bitrateIdx == 0 || bitrateIdx == 15 || srIdx == 3) {
                offset++
                continue
            }
            val mpeg1 = versionBits == 3
            val layer = 4 - layerBits // 1,2,3
            val bitrate = bitrateFor(mpeg1, layer, bitrateIdx) ?: run { offset++; continue }
            val sampleRate = sampleRateFor(mpeg1, versionBits == 2, srIdx)
            val samplesPerFrame = when (layer) {
                1 -> 384
                2 -> 1152
                else -> if (mpeg1) 1152 else 576
            }
            val padding = (b2 ushr 1) and 1
            val frameLen = if (layer == 1) (12 * bitrate * 1000 / sampleRate + padding) * 4
            else (if (mpeg1) 144 else 72) * bitrate * 1000 / sampleRate + padding
            val frameStart = audioStart + offset
            // Xing/Info VBR header for Layer III.
            if (layer == 3 && frameLen > 16) {
                val sideInfo = if (mpeg1) {
                    val mono = ((b3 ushr 6) and 3) == 3
                    if (mono) 17 else 32
                } else {
                    val mono = ((b3 ushr 6) and 3) == 3
                    if (mono) 9 else 17
                }
                val xingOff = frameStart + 4 + sideInfo
                if (xingOff + 12 <= length) {
                    val x = ByteArray(12)
                    raf.seek(xingOff)
                    raf.readFully(x)
                    val tag = String(x, 0, 4, Charsets.ISO_8859_1)
                    if (tag == "Xing" || tag == "Info") {
                        val flags = beInt(x, 4)
                        if ((flags and 1) != 0) {
                            val frames = beInt(x, 8).toLong() and 0xFFFFFFFFL
                            if (frames > 0) return frames * samplesPerFrame * 1000L / sampleRate
                        }
                    }
                }
            }
            if (bitrate > 0 && length > frameStart) {
                return (length - frameStart) * 8L / bitrate
            }
            return null
        }
        return null
    }

    private fun bitrateFor(mpeg1: Boolean, layer: Int, idx: Int): Int? {
        val table = if (mpeg1) {
            when (layer) {
                1 -> intArrayOf(0, 32, 64, 96, 128, 160, 192, 224, 256, 288, 320, 352, 384, 416, 448)
                2 -> intArrayOf(0, 32, 48, 56, 64, 80, 96, 112, 128, 160, 192, 224, 256, 320, 384)
                else -> intArrayOf(0, 32, 40, 48, 56, 64, 80, 96, 112, 128, 160, 192, 224, 256, 320)
            }
        } else {
            when (layer) {
                1 -> intArrayOf(0, 32, 48, 56, 64, 80, 96, 112, 128, 144, 160, 176, 192, 224, 256)
                2, 3 -> intArrayOf(0, 8, 16, 24, 32, 40, 48, 56, 64, 80, 96, 112, 128, 144, 160)
                else -> return null
            }
        }
        return table.getOrNull(idx)?.takeIf { it > 0 }
    }

    private fun sampleRateFor(mpeg1: Boolean, mpeg2: Boolean, idx: Int): Int {
        val base = when {
            mpeg1 -> intArrayOf(44100, 48000, 32000)
            mpeg2 -> intArrayOf(22050, 24000, 16000)
            else -> intArrayOf(11025, 12000, 8000)
        }
        return base[idx]
    }

    private fun tagsFromComments(format: String, rawComments: List<Pair<String, String>>, durationMs: Long?): AudioTags {
        val map = HashMap<String, MutableList<String>>()
        for ((rawKey, value) in rawComments) {
            val key = rawKey.trim().uppercase().replace("-", "").replace("_", "").replace(" ", "")
            if (key.isEmpty()) continue
            val clean = if (key == "LYRICS" || key == "UNSYNCEDLYRICS" || key == "SYNCEDLYRICS") {
                value.trim { it == '\u0000' || it == '\uFEFF' }.trim()
            } else {
                oneLine(value)
            }
            if (clean.isNotEmpty()) map.getOrPut(key) { ArrayList() } += clean
        }
        fun first(vararg keys: String): String? {
            for (k in keys) map[k]?.firstOrNull()?.let { return it }
            return null
        }
        val title = first("TITLE")?.takeIf { it.isNotEmpty() }
        val artists = (map["ARTIST"] ?: emptyList()).filter { it.isNotBlank() }.distinct()
        val album = first("ALBUM")
        val albumArtist = first("ALBUMARTIST", "ALBUMARTISTS", "ENSEMBLE")
        val isrc = first("ISRC")?.let { SpotikValidation.normalizeIsrc(it) }
        val trackNo = parseNumber(first("TRACKNUMBER", "TRACK"))
        val discNo = parseNumber(first("DISCNUMBER", "DISC"))
        val date = first("DATE", "YEAR")?.take(32)
        val label = first("LABEL", "ORGANIZATION", "PUBLISHER")
        val lyrics = first("LYRICS", "UNSYNCEDLYRICS")
        // Plain lyrics are kept untouched; LRC-formatted LYRICS/USLT is copied into syncedLyrics too.
        val syncedLyrics = first("SYNCEDLYRICS") ?: lyrics?.takeIf { looksLikeLrc(it) }
        val genres = (map["GENRE"] ?: emptyList())
            .flatMap { raw -> raw.split(';') }
            .map { raw -> raw.replace(Regex("""^\(\d+\)\s*"""), "").trim() }
            .filter { it.isNotEmpty() }
            .distinct()
        return AudioTags(
            title = title,
            artists = if (artists.isNotEmpty()) artists else listOfNotNull(albumArtist?.takeIf { it.isNotBlank() }),
            album = album,
            albumArtist = albumArtist,
            isrc = isrc,
            trackNo = trackNo,
            discNo = discNo,
            releaseDate = date,
            durationMs = durationMs,
            format = format,
            label = label,
            lyrics = lyrics,
            syncedLyrics = syncedLyrics,
            genres = genres,
        )
    }

    private val lrcStampRegex = Regex("""\[\d{1,3}:\d{2}""")
    private fun looksLikeLrc(text: String): Boolean = lrcStampRegex.containsMatchIn(text)

    private fun parseVorbisComment(bytes: ByteArray, offset: Int, length: Int): List<Pair<String, String>> {
        if (length < 8) return emptyList()
        val buf = ByteBuffer.wrap(bytes, offset, length).slice().order(ByteOrder.LITTLE_ENDIAN)
        val vendorLen = buf.int
        if (vendorLen < 0 || vendorLen > buf.remaining()) return emptyList()
        buf.position(buf.position() + vendorLen)
        if (buf.remaining() < 4) return emptyList()
        val count = buf.int
        if (count < 0 || count > 100_000) throw AudioParseException("invalid Vorbis comment count")
        val out = ArrayList<Pair<String, String>>()
        repeat(count) {
            if (buf.remaining() < 4) return out
            val len = buf.int
            if (len < 0 || len > buf.remaining() || len > 4 * 1024 * 1024) return out
            val str = String(bytes, buf.position() + offset, len, Charsets.UTF_8)
            buf.position(buf.position() + len)
            val eq = str.indexOf('=')
            if (eq > 0) out += str.substring(0, eq) to str.substring(eq + 1)
        }
        return out
    }

    private fun oneLine(s: String): String = s.replace('\r', ' ').replace('\n', ' ').trim()

    private fun parseNumber(raw: String?): Long? {
        if (raw == null) return null
        val digits = raw.trim().substringBefore('/').trim().toLongOrNull() ?: return null
        return digits.takeIf { it >= 0 }
    }

    private fun readExact(input: InputStream, count: Int): ByteArray {
        if (count < 0) throw AudioParseException("negative length")
        val out = ByteArray(count)
        var off = 0
        while (off < count) {
            val n = input.read(out, off, count - off)
            if (n < 0) throw EOFException("unexpected end of file")
            off += n
        }
        return out
    }

    private fun readFully(input: InputStream, buf: ByteArray): Boolean {
        var off = 0
        while (off < buf.size) {
            val n = input.read(buf, off, buf.size - off)
            if (n < 0) return off > 0 && off == buf.size
            off += n
        }
        return true
    }

    private fun skipFully(input: InputStream, count: Long) {
        var remaining = count
        while (remaining > 0) {
            val skipped = input.skip(remaining)
            if (skipped > 0) {
                remaining -= skipped
                continue
            }
            if (input.read() < 0) throw EOFException("unexpected end of file while skipping")
            remaining -= 1
        }
    }

    private fun leLong(b: ByteArray, off: Int): Long =
        (b[off].toLong() and 0xFF) or
            ((b[off + 1].toLong() and 0xFF) shl 8) or
            ((b[off + 2].toLong() and 0xFF) shl 16) or
            ((b[off + 3].toLong() and 0xFF) shl 24) or
            ((b[off + 4].toLong() and 0xFF) shl 32) or
            ((b[off + 5].toLong() and 0xFF) shl 40) or
            ((b[off + 6].toLong() and 0xFF) shl 48) or
            ((b[off + 7].toLong() and 0xFF) shl 56)

    private fun le16(b: ByteArray, off: Int): Int =
        (b[off].toInt() and 0xFF) or ((b[off + 1].toInt() and 0xFF) shl 8)

    private fun beInt(b: ByteArray, off: Int): Int =
        ((b[off].toInt() and 0xFF) shl 24) or ((b[off + 1].toInt() and 0xFF) shl 16) or
            ((b[off + 2].toInt() and 0xFF) shl 8) or (b[off + 3].toInt() and 0xFF)

    private fun syncSafe(b: ByteArray, off: Int): Int =
        ((b[off].toInt() and 0x7F) shl 21) or ((b[off + 1].toInt() and 0x7F) shl 14) or
            ((b[off + 2].toInt() and 0x7F) shl 7) or (b[off + 3].toInt() and 0x7F)

    /** Streaming SHA-256 with a 128 KiB buffer; returns 64 lowercase hex chars. */
    fun sha256(path: Path): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(128 * 1024)
        Files.newInputStream(path).use { input ->
            while (true) {
                val n = input.read(buffer)
                if (n < 0) break
                if (n > 0) digest.update(buffer, 0, n)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    fun isSha256Hex(value: String?): Boolean = value != null && sha256Regex.matches(value)

    /**
     * Deterministic Crockford base32 ULID-like track id derived from the content SHA-256:
     * 16 bytes (128 bits) encoded into 26 chars (`trk_` + 26 chars). Stable across rescans/devices.
     */
    fun deterministicUlid(sha256Hex: String): String {
        val material = "spotik-ulid-v1:$sha256Hex".toByteArray(Charsets.UTF_8)
        val digest = MessageDigest.getInstance("SHA-256").digest(material)
        var value = BigInteger(1, digest.copyOfRange(0, 16))
        val out = CharArray(26)
        for (i in 25 downTo 0) {
            val rem = value.mod(BigInteger.valueOf(32)).toInt()
            out[i] = crockford[rem]
            value = value.shiftRight(5)
        }
        return "trk_" + String(out)
    }

    @Suppress("unused")
    private fun hex(bytes: ByteArray): String = bytes.joinToString("") { "%02x".format(it) }
}
