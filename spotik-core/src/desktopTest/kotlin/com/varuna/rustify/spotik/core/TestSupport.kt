package com.varuna.rustify.spotik.core

import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.OutputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.file.Files
import java.nio.file.Path
import java.util.Collections
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread

object TestAudio {
    private fun le32(v: Int): ByteArray = ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(v).array()
    private fun le16(v: Int): ByteArray = ByteBuffer.allocate(2).order(ByteOrder.LITTLE_ENDIAN).putShort(v.toShort()).array()

    private fun vorbisComments(comments: List<Pair<String, String>>, vendor: String = "ponify-test"): ByteArray {
        val out = ByteArrayOutputStream()
        val vendorBytes = vendor.toByteArray()
        out.write(le32(vendorBytes.size)); out.write(vendorBytes)
        out.write(le32(comments.size))
        for ((k, v) in comments) {
            val bytes = "$k=$v".toByteArray()
            out.write(le32(bytes.size)); out.write(bytes)
        }
        return out.toByteArray()
    }

    fun flac(
        path: Path,
        isrc: String? = null,
        title: String? = "Test Title",
        artist: String? = "Test Artist",
        album: String? = "Test Album",
        durationMs: Long = 2000,
        sampleRate: Int = 44100,
        label: String? = null,
        lyrics: String? = null,
        syncedLyrics: String? = null,
    ): Path {
        path.toAbsolutePath().parent?.let { Files.createDirectories(it) }
        val comments = ArrayList<Pair<String, String>>()
        if (isrc != null) comments += "ISRC" to isrc
        if (title != null) comments += "TITLE" to title
        if (artist != null) comments += "ARTIST" to artist
        if (album != null) comments += "ALBUM" to album
        if (label != null) comments += "LABEL" to label
        if (lyrics != null) comments += "LYRICS" to lyrics
        if (syncedLyrics != null) comments += "SYNCEDLYRICS" to syncedLyrics
        comments += "TRACKNUMBER" to "3"
        val totalSamples = durationMs * sampleRate / 1000
        val streamInfo = ByteArray(34)
        val v = ((sampleRate.toLong() and 0xFFFFF) shl 44) or
            (1L shl 41) or // channels - 1 = 1 (stereo)
            (15L shl 36) or // bits per sample - 1 = 15
            (totalSamples and 0xFFFFFFFFFL)
        for (i in 0 until 8) {
            streamInfo[10 + i] = ((v ushr (56 - i * 8)) and 0xFF).toByte()
        }
        val commentsBytes = vorbisComments(comments)
        val out = ByteArrayOutputStream()
        out.write("fLaC".toByteArray(Charsets.US_ASCII))
        // STREAMINFO block (not last, type 0, length 34)
        out.write(0x00); out.write(byteArrayOf(0, 0, 34)); out.write(streamInfo)
        // VORBIS_COMMENT (last, type 4)
        out.write(0x84)
        val len = commentsBytes.size
        out.write(byteArrayOf(((len ushr 16) and 0xFF).toByte(), ((len ushr 8) and 0xFF).toByte(), (len and 0xFF).toByte()))
        out.write(commentsBytes)
        // A little payload so size/hash differ deterministically.
        Files.write(path, out.toByteArray())
        return path
    }

    private fun oggPage(serial: Int, seq: Int, headerType: Int, granule: Long, payload: ByteArray): ByteArray {
        val segments = ArrayList<Int>()
        var remaining = payload.size
        while (remaining >= 255) { segments += 255; remaining -= 255 }
        segments += remaining
        val out = ByteArrayOutputStream()
        out.write("OggS".toByteArray(Charsets.US_ASCII))
        out.write(0)
        out.write(headerType)
        val g = ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN).putLong(granule).array()
        out.write(g)
        out.write(le32(serial)); out.write(le32(seq)); out.write(le32(0))
        out.write(segments.size)
        for (s in segments) out.write(s)
        out.write(payload)
        return out.toByteArray()
    }

    fun opus(
        path: Path,
        isrc: String? = null,
        title: String? = "Opus Title",
        artist: String? = "Opus Artist",
        album: String? = "Opus Album",
        durationMs: Long = 1500,
        preSkip: Int = 312,
        label: String? = null,
        lyrics: String? = null,
        syncedLyrics: String? = null,
    ): Path {
        path.toAbsolutePath().parent?.let { Files.createDirectories(it) }
        val serial = 0x1234
        val head = ByteArrayOutputStream().apply {
            write("OpusHead".toByteArray(Charsets.US_ASCII))
            write(1) // version
            write(2) // channels
            write(le16(preSkip))
            write(le32(48000))
            write(le16(0))
            write(0)
        }.toByteArray()
        val comments = ArrayList<Pair<String, String>>()
        if (isrc != null) comments += "ISRC" to isrc
        if (title != null) comments += "TITLE" to title
        if (artist != null) comments += "ARTIST" to artist
        if (album != null) comments += "ALBUM" to album
        if (label != null) comments += "LABEL" to label
        if (lyrics != null) comments += "LYRICS" to lyrics
        if (syncedLyrics != null) comments += "SYNCEDLYRICS" to syncedLyrics
        val tagsPayload = ByteArrayOutputStream().apply {
            write("OpusTags".toByteArray(Charsets.US_ASCII))
            write(vorbisComments(comments))
        }.toByteArray()
        val samples = durationMs * 48000 / 1000
        val pages = ByteArrayOutputStream()
        pages.write(oggPage(serial, 0, 0x02, 0, head))
        pages.write(oggPage(serial, 1, 0x00, 0, tagsPayload))
        pages.write(oggPage(serial, 2, 0x04, preSkip + samples, byteArrayOf(0x01)))
        Files.write(path, pages.toByteArray())
        return path
    }

    fun mp3(
        path: Path,
        isrc: String? = "TSTMP3000001",
        title: String = "MP3 Title",
        artist: String = "MP3 Artist",
        album: String = "MP3 Album",
        audioBytes: Int = 4000,
        txxxIsrc: String? = null,
        txxxDescription: String = "ISRC",
        txxxEncoding: Int = 3,
        txxxUtf16BigEndian: Boolean = false,
        label: String? = null,
        lyrics: String? = null,
        lyricsAsTxxx: Boolean = false,
        lyricsTxxxDescription: String = "USLT",
        syncedLyrics: String? = null,
        syncedLyricsAsTxxx: Boolean = true,
        syncedTxxxDescription: String = "SYNCEDLYRICS",
    ): Path {
        path.toAbsolutePath().parent?.let { Files.createDirectories(it) }
        fun frame(id: String, text: String): ByteArray {
            val body = byteArrayOf(3) + text.toByteArray(Charsets.UTF_8) // UTF-8 encoding byte
            val out = ByteArrayOutputStream()
            out.write(id.toByteArray(Charsets.ISO_8859_1))
            val size = body.size
            out.write(byteArrayOf(((size ushr 24) and 0xFF).toByte(), ((size ushr 16) and 0xFF).toByte(), ((size ushr 8) and 0xFF).toByte(), (size and 0xFF).toByte()))
            out.write(0); out.write(0)
            out.write(body)
            return out.toByteArray()
        }
        fun txxx(description: String, value: String): ByteArray {
            val body = when (txxxEncoding) {
                1 -> {
                    val charset = if (txxxUtf16BigEndian) Charsets.UTF_16BE else Charsets.UTF_16LE
                    val bom = if (txxxUtf16BigEndian) byteArrayOf(0xFE.toByte(), 0xFF.toByte())
                    else byteArrayOf(0xFF.toByte(), 0xFE.toByte())
                    byteArrayOf(1) + bom + description.toByteArray(charset) + byteArrayOf(0, 0) + bom + value.toByteArray(charset)
                }
                0 -> byteArrayOf(0) + description.toByteArray(Charsets.ISO_8859_1) + byteArrayOf(0) +
                    value.toByteArray(Charsets.ISO_8859_1)
                else -> byteArrayOf(3) + description.toByteArray(Charsets.UTF_8) + byteArrayOf(0) +
                    value.toByteArray(Charsets.UTF_8)
            }
            val out = ByteArrayOutputStream()
            out.write("TXXX".toByteArray(Charsets.ISO_8859_1))
            val sz = body.size
            out.write(byteArrayOf(((sz ushr 24) and 0xFF).toByte(), ((sz ushr 16) and 0xFF).toByte(), ((sz ushr 8) and 0xFF).toByte(), (sz and 0xFF).toByte()))
            out.write(0); out.write(0)
            out.write(body)
            return out.toByteArray()
        }
        val frames = ByteArrayOutputStream().apply {
            write(frame("TIT2", title))
            write(frame("TPE1", artist))
            write(frame("TALB", album))
            if (isrc != null) write(frame("TSRC", isrc))
            if (txxxIsrc != null) write(txxx(txxxDescription, txxxIsrc))
            if (label != null) write(frame("TPUB", label))
            if (syncedLyrics != null) {
                if (syncedLyricsAsTxxx) write(txxx(syncedTxxxDescription, syncedLyrics))
                else {
                    val body = ByteArrayOutputStream().apply {
                        write(3)
                        write("eng".toByteArray(Charsets.ISO_8859_1))
                        write(0)
                        write(syncedLyrics.toByteArray(Charsets.UTF_8))
                    }.toByteArray()
                    val out = ByteArrayOutputStream()
                    out.write("USLT".toByteArray(Charsets.ISO_8859_1))
                    val sz = body.size
                    out.write(byteArrayOf(((sz ushr 24) and 0xFF).toByte(), ((sz ushr 16) and 0xFF).toByte(), ((sz ushr 8) and 0xFF).toByte(), (sz and 0xFF).toByte()))
                    out.write(0); out.write(0)
                    out.write(body)
                    write(out.toByteArray())
                }
            }
            if (lyrics != null) {
                if (lyricsAsTxxx) write(txxx(lyricsTxxxDescription, lyrics))
                else {
                    val body = ByteArrayOutputStream().apply {
                        write(3) // UTF-8
                        write("eng".toByteArray(Charsets.ISO_8859_1))
                        write(0) // пустое описание
                        write(lyrics.toByteArray(Charsets.UTF_8))
                    }.toByteArray()
                    val out = ByteArrayOutputStream()
                    out.write("USLT".toByteArray(Charsets.ISO_8859_1))
                    val sz = body.size
                    out.write(byteArrayOf(((sz ushr 24) and 0xFF).toByte(), ((sz ushr 16) and 0xFF).toByte(), ((sz ushr 8) and 0xFF).toByte(), (sz and 0xFF).toByte()))
                    out.write(0); out.write(0)
                    out.write(body)
                    write(out.toByteArray())
                }
            }
            write(frame("TRCK", "4/10"))
        }.toByteArray()
        val size = frames.size
        val header = byteArrayOf(
            'I'.code.toByte(), 'D'.code.toByte(), '3'.code.toByte(), 3, 0, 0,
            ((size ushr 21) and 0x7F).toByte(), ((size ushr 14) and 0x7F).toByte(),
            ((size ushr 7) and 0x7F).toByte(), (size and 0x7F).toByte(),
        )
        // MPEG1 Layer III, 128 kbps, 44100 Hz, stereo frame sync + zeros.
        val frameHeader = byteArrayOf(0xFF.toByte(), 0xFB.toByte(), 0x90.toByte(), 0x00)
        val audio = ByteArray(audioBytes)
        System.arraycopy(frameHeader, 0, audio, 0, 4)
        Files.write(path, header + frames + audio)
        return path
    }
}

data class MockRequest(
    val method: String,
    val target: String,
    val path: String,
    val query: Map<String, String>,
    val headers: Map<String, String>,
    val body: ByteArray,
) {
    val bodyText: String get() = body.toString(Charsets.UTF_8)
}

data class MockResponse(
    val status: Int = 200,
    val body: String = "",
    val headers: Map<String, String> = emptyMap(),
    /** Simulates a response lost after the server processed the request (closes without writing). */
    val dropConnection: Boolean = false,
)

class MockSpotikServer(
    private val handler: (MockRequest, Int) -> MockResponse,
) : AutoCloseable {
    private val socket = ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"))
    val port: Int = socket.localPort
    val url: String = "http://127.0.0.1:$port"
    val requests: MutableList<MockRequest> = Collections.synchronizedList(ArrayList())
    private val running = AtomicBoolean(true)
    private val thread = thread(isDaemon = true, name = "ponify-mock-server") {
        while (running.get()) {
            val client = try { socket.accept() } catch (e: Exception) { if (running.get()) null else null } ?: continue
            try {
                client.soTimeout = 5000
                handle(client)
            } catch (_: Exception) {
            } finally {
                runCatching { client.close() }
            }
        }
    }

    private fun handle(client: Socket) {
        val input = BufferedInputStream(client.getInputStream())
        val head = ByteArrayOutputStream()
        while (true) {
            val b = input.read()
            if (b < 0) return
            head.write(b)
            val arr = head.toByteArray()
            if (arr.size >= 4 && arr[arr.size - 4] == 13.toByte() && arr[arr.size - 3] == 10.toByte() &&
                arr[arr.size - 2] == 13.toByte() && arr[arr.size - 1] == 10.toByte()) break
        }
        val lines = head.toString(Charsets.ISO_8859_1.name()).split("\r\n")
        val requestLine = lines.first().split(" ")
        val method = requestLine[0]
        val target = requestLine[1]
        val headers = LinkedHashMap<String, String>()
        for (line in lines.drop(1)) {
            val idx = line.indexOf(':')
            if (idx > 0) headers[line.substring(0, idx).trim().lowercase()] = line.substring(idx + 1).trim()
        }
        val length = headers["content-length"]?.toIntOrNull() ?: 0
        val body = ByteArray(length)
        var off = 0
        while (off < length) {
            val n = input.read(body, off, length - off)
            if (n < 0) break
            off += n
        }
        val path = target.substringBefore('?')
        val query = LinkedHashMap<String, String>()
        target.substringAfter('?', "").split('&').filter { it.isNotEmpty() }.forEach { part ->
            val k = part.substringBefore('=')
            val v = part.substringAfter('=', "")
            query[URLDecoder.decode(k, "UTF-8")] = URLDecoder.decode(v, "UTF-8")
        }
        val req = MockRequest(method, target, path, query, headers, body.copyOf(off))
        requests += req
        val resp = try {
            handler(req, requests.size)
        } catch (e: Exception) {
            MockResponse(500, """{"error":{"code":"internal_error","message":"${e.message}"}}""")
        }
        if (resp.dropConnection) return
        val bytes = resp.body.toByteArray(Charsets.UTF_8)
        val out = client.getOutputStream()
        val sb = StringBuilder()
        sb.append("HTTP/1.1 ${resp.status} ${reason(resp.status)}\r\n")
        sb.append("Content-Type: application/json; charset=utf-8\r\n")
        sb.append("Content-Length: ${bytes.size}\r\n")
        sb.append("Connection: close\r\n")
        for ((k, v) in resp.headers) sb.append("$k: $v\r\n")
        sb.append("\r\n")
        out.write(sb.toString().toByteArray(Charsets.US_ASCII))
        out.write(bytes)
        out.flush()
    }

    private fun reason(status: Int): String = when (status) {
        200 -> "OK"; 400 -> "Bad Request"; 401 -> "Unauthorized"; 403 -> "Forbidden"
        404 -> "Not Found"; 413 -> "Payload Too Large"; 429 -> "Too Many Requests"
        500 -> "Internal Server Error"; 502 -> "Bad Gateway"; 503 -> "Service Unavailable"
        else -> "Status"
    }

    override fun close() {
        running.set(false)
        runCatching { socket.close() }
        runCatching { thread.join(1500) }
    }
}
