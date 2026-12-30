package com.varuna.rustify.ui.spotik

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/** Pure-Kotlin QR matrix (square [size] x [size], row-major [modules]). */
data class PonifyQrMatrix(
    val size: Int,
    val modules: BooleanArray,
) {
    fun get(x: Int, y: Int): Boolean = modules[y * size + x]

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is PonifyQrMatrix) return false
        return size == other.size && modules.contentEquals(other.modules)
    }

    override fun hashCode(): Int = 31 * size + modules.contentHashCode()
}

/**
 * Compact pure-Kotlin QR Code encoder (Byte mode, EC Level L, Versions 1..10).
 * Zero external dependencies; works on Android, JVM, iOS, and WasmJS.
 */
object PonifyQrCode {
    // (totalCodewords, ecPerBlock, numBlocksGroup1, dataPerBlockGroup1, numBlocksGroup2, dataPerBlockGroup2, alignCenters)
    private class VersionSpec(
        val version: Int,
        val dataCodewords: Int,
        val ecCodewordsPerBlock: Int,
        val blocks: Int,
        val alignCenters: IntArray,
    ) {
        val size: Int get() = 17 + version * 4
    }

    private val VERSIONS = arrayOf(
        VersionSpec(1, 19, 7, 1, intArrayOf()),
        VersionSpec(2, 34, 10, 1, intArrayOf(6, 18)),
        VersionSpec(3, 55, 15, 1, intArrayOf(6, 22)),
        VersionSpec(4, 80, 20, 1, intArrayOf(6, 26)),
        VersionSpec(5, 108, 26, 1, intArrayOf(6, 30)),
        VersionSpec(6, 136, 18, 2, intArrayOf(6, 34)),
        VersionSpec(7, 156, 20, 2, intArrayOf(6, 22, 38)),
        VersionSpec(8, 194, 24, 2, intArrayOf(6, 24, 42)),
        VersionSpec(9, 232, 30, 2, intArrayOf(6, 26, 46)),
        VersionSpec(10, 274, 18, 4, intArrayOf(6, 28, 50)),
    )

    // Wait: exact EC Level L data codeword / block specs for v1..v10 (ISO/IEC 18004 Table 9):
    // v1:  19 data,  7 ec, 1 block (19)
    // v2:  34 data, 10 ec, 1 block (34)
    // v3:  55 data, 15 ec, 1 block (55)
    // v4:  80 data, 20 ec, 1 block (80)
    // v5: 108 data, 26 ec, 1 block (108)
    // v6: 136 data, 18 ec, 2 blocks (68,68)
    // v7: 156 data, 20 ec, 2 blocks (78,78)
    // v8: 194 data, 24 ec, 2 blocks (97,97)
    // v9: 232 data, 30 ec, 2 blocks (116,116)
    // v10: 274 data, 18 ec, 2x68 + 2x69 (handled cleanly via group split below)
    private val GF_EXP = IntArray(512)
    private val GF_LOG = IntArray(256)

    init {
        var x = 1
        for (i in 0 until 255) {
            GF_EXP[i] = x
            GF_LOG[x] = i
            x = x shl 1
            if (x and 0x100 != 0) x = x xor 0x11d
        }
        for (i in 255 until 512) GF_EXP[i] = GF_EXP[i - 255]
    }

    /** Encodes [content] as a UTF-8 byte-mode QR code (EC level L). */
    fun encode(content: String): PonifyQrMatrix {
        val data = content.encodeToByteArray()
        val spec = VERSIONS.firstOrNull { spec ->
            val countBits = if (spec.version <= 9) 8 else 16
            val neededBits = 4 + countBits + data.size * 8
            neededBits <= spec.dataCodewords * 8
        } ?: error("QR payload too long (${data.size} bytes, max 271)")

        val codewords = buildDataCodewords(data, spec)
        val interleaved = appendEcAndInterleave(codewords, spec)
        val size = spec.size
        val base = BooleanArray(size * size)
        val reserved = BooleanArray(size * size)

        placeFinderPatterns(base, reserved, size)
        placeAlignmentPatterns(base, reserved, spec)
        placeTimingPatterns(base, reserved, size)
        // Dark module
        val dmX = 8
        val dmY = 4 * spec.version + 9
        base[dmY * size + dmX] = true
        reserved[dmY * size + dmX] = true
        reserveFormatInfo(reserved, size)
        if (spec.version >= 7) placeVersionInfo(base, reserved, spec.version, size)
        placeDataBits(base, reserved, interleaved, size)

        var bestScore = Int.MAX_VALUE
        var bestMatrix = base
        for (mask in 0..7) {
            val candidate = base.copyOf()
            applyMask(candidate, reserved, size, mask)
            placeFormatInfo(candidate, size, mask)
            val score = penaltyScore(candidate, size)
            if (score < bestScore) {
                bestScore = score
                bestMatrix = candidate
            }
        }
        return PonifyQrMatrix(size = size, modules = bestMatrix)
    }

    private fun buildDataCodewords(data: ByteArray, spec: VersionSpec): IntArray {
        val bits = ArrayList<Int>(spec.dataCodewords * 8)
        fun pushBits(value: Int, count: Int) {
            for (i in count - 1 downTo 0) bits.add((value ushr i) and 1)
        }
        pushBits(0b0100, 4) // Byte mode
        pushBits(data.size, if (spec.version <= 9) 8 else 16)
        for (b in data) pushBits(b.toInt() and 0xFF, 8)
        val maxBits = spec.dataCodewords * 8
        val term = minOf(4, maxBits - bits.size)
        repeat(term) { bits.add(0) }
        while (bits.size % 8 != 0) bits.add(0)
        val out = IntArray(spec.dataCodewords)
        val byteCount = bits.size / 8
        for (i in 0 until byteCount) {
            var v = 0
            for (b in 0 until 8) v = (v shl 1) or bits[i * 8 + b]
            out[i] = v
        }
        var pad = 0xEC
        for (i in byteCount until spec.dataCodewords) {
            out[i] = pad
            pad = if (pad == 0xEC) 0x11 else 0xEC
        }
        return out
    }

    private fun appendEcAndInterleave(data: IntArray, spec: VersionSpec): IntArray {
        val numBlocks = spec.blocks
        val baseLen = spec.dataCodewords / numBlocks
        val extra = spec.dataCodewords % numBlocks
        val dataBlocks = ArrayList<IntArray>(numBlocks)
        val ecBlocks = ArrayList<IntArray>(numBlocks)
        val gen = rsGenerator(spec.ecCodewordsPerBlock)
        var offset = 0
        for (i in 0 until numBlocks) {
            val len = baseLen + if (i >= numBlocks - extra) 1 else 0
            val block = data.copyOfRange(offset, offset + len)
            offset += len
            dataBlocks.add(block)
            ecBlocks.add(rsRemainder(block, gen))
        }
        val maxDataLen = dataBlocks.maxOf { it.size }
        val result = ArrayList<Int>(spec.dataCodewords + numBlocks * spec.ecCodewordsPerBlock)
        for (i in 0 until maxDataLen) {
            for (b in dataBlocks) if (i < b.size) result.add(b[i])
        }
        for (i in 0 until spec.ecCodewordsPerBlock) {
            for (b in ecBlocks) result.add(b[i])
        }
        return result.toIntArray()
    }

    private fun gfMul(a: Int, b: Int): Int =
        if (a == 0 || b == 0) 0 else GF_EXP[GF_LOG[a] + GF_LOG[b]]

    private fun rsGenerator(degree: Int): IntArray {
        var poly = intArrayOf(1)
        for (i in 0 until degree) {
            val next = IntArray(poly.size + 1)
            val root = GF_EXP[i]
            for (j in poly.indices) {
                next[j] = next[j] xor poly[j]
                next[j + 1] = next[j + 1] xor gfMul(poly[j], root)
            }
            poly = next
        }
        return poly
    }

    private fun rsRemainder(data: IntArray, generator: IntArray): IntArray {
        val rem = IntArray(generator.size - 1)
        for (b in data) {
            val factor = b xor rem[0]
            for (i in 0 until rem.size - 1) rem[i] = rem[i + 1]
            rem[rem.size - 1] = 0
            if (factor != 0) {
                for (i in rem.indices) rem[i] = rem[i] xor gfMul(generator[i + 1], factor)
            }
        }
        return rem
    }

    private fun placeFinderPatterns(m: BooleanArray, r: BooleanArray, size: Int) {
        fun draw(ox: Int, oy: Int) {
            for (dy in -1..7) {
                for (dx in -1..7) {
                    val x = ox + dx
                    val y = oy + dy
                    if (x !in 0 until size || y !in 0 until size) continue
                    val dark = (dx in 0..6 && (dy == 0 || dy == 6)) ||
                        (dy in 0..6 && (dx == 0 || dx == 6)) ||
                        (dx in 2..4 && dy in 2..4)
                    m[y * size + x] = dark
                    r[y * size + x] = true
                }
            }
        }
        draw(0, 0)
        draw(size - 7, 0)
        draw(0, size - 7)
    }

    private fun placeAlignmentPatterns(m: BooleanArray, r: BooleanArray, spec: VersionSpec) {
        val size = spec.size
        val centers = spec.alignCenters
        for (cy in centers) {
            for (cx in centers) {
                if (r[cy * size + cx]) continue
                for (dy in -2..2) {
                    for (dx in -2..2) {
                        val dark = maxOf(kotlin.math.abs(dx), kotlin.math.abs(dy)) != 1
                        val idx = (cy + dy) * size + (cx + dx)
                        m[idx] = dark
                        r[idx] = true
                    }
                }
            }
        }
    }

    private fun placeTimingPatterns(m: BooleanArray, r: BooleanArray, size: Int) {
        for (i in 8 until size - 8) {
            val dark = i % 2 == 0
            if (!r[6 * size + i]) { m[6 * size + i] = dark; r[6 * size + i] = true }
            if (!r[i * size + 6]) { m[i * size + 6] = dark; r[i * size + 6] = true }
        }
    }

    private fun reserveFormatInfo(r: BooleanArray, size: Int) {
        for (i in 0..8) {
            r[8 * size + i] = true
            r[i * size + 8] = true
        }
        for (i in 0..7) {
            r[8 * size + (size - 1 - i)] = true
            r[(size - 1 - i) * size + 8] = true
        }
    }

    private fun placeVersionInfo(m: BooleanArray, r: BooleanArray, version: Int, size: Int) {
        var rem = version shl 12
        for (i in 0 until 6) {
            if ((rem and (1 shl (17 - i))) != 0) rem = rem xor (0x1F25 shl (5 - i))
        }
        val bits = (version shl 12) or rem
        for (i in 0 until 18) {
            val dark = ((bits ushr i) and 1) != 0
            val a = size - 11 + (i % 3)
            val b = i / 3
            m[b * size + a] = dark; r[b * size + a] = true
            m[a * size + b] = dark; r[a * size + b] = true
        }
    }

    private fun placeDataBits(m: BooleanArray, r: BooleanArray, codewords: IntArray, size: Int) {
        var bitIdx = 0
        val totalBits = codewords.size * 8
        var up = true
        var right = size - 1
        while (right >= 1) {
            if (right == 6) right -= 1
            for (step in 0 until size) {
                val y = if (up) size - 1 - step else step
                for (j in 0..1) {
                    val x = right - j
                    val idx = y * size + x
                    if (r[idx]) continue
                    val dark = if (bitIdx < totalBits) {
                        ((codewords[bitIdx ushr 3] ushr (7 - (bitIdx and 7))) and 1) != 0
                    } else false
                    m[idx] = dark
                    bitIdx++
                }
            }
            up = !up
            right -= 2
        }
    }

    private fun applyMask(m: BooleanArray, r: BooleanArray, size: Int, mask: Int) {
        for (y in 0 until size) {
            for (x in 0 until size) {
                val idx = y * size + x
                if (r[idx]) continue
                val invert = when (mask) {
                    0 -> (x + y) % 2 == 0
                    1 -> y % 2 == 0
                    2 -> x % 3 == 0
                    3 -> (x + y) % 3 == 0
                    4 -> ((y / 2) + (x / 3)) % 2 == 0
                    5 -> ((x * y) % 2 + (x * y) % 3) == 0
                    6 -> (((x * y) % 2 + (x * y) % 3) % 2) == 0
                    else -> (((x + y) % 2 + (x * y) % 3) % 2) == 0
                }
                if (invert) m[idx] = !m[idx]
            }
        }
    }

    private fun placeFormatInfo(m: BooleanArray, size: Int, mask: Int) {
        // EC Level L = 01
        val data = (0b01 shl 3) or mask
        var rem = data shl 10
        for (i in 0 until 5) {
            if ((rem and (1 shl (14 - i))) != 0) rem = rem xor (0x537 shl (4 - i))
        }
        val bits = ((data shl 10) or rem) xor 0x5412
        for (i in 0..5) m[i * size + 8] = ((bits ushr i) and 1) != 0
        m[7 * size + 8] = ((bits ushr 6) and 1) != 0
        m[8 * size + 8] = ((bits ushr 7) and 1) != 0
        m[8 * size + 7] = ((bits ushr 8) and 1) != 0
        for (i in 9..14) m[8 * size + (14 - i)] = ((bits ushr i) and 1) != 0
        for (i in 0..7) m[8 * size + (size - 1 - i)] = ((bits ushr i) and 1) != 0
        for (i in 8..14) m[(size - 15 + i) * size + 8] = ((bits ushr i) and 1) != 0
    }

    private fun penaltyScore(m: BooleanArray, size: Int): Int {
        var score = 0
        for (y in 0 until size) {
            var run = 1
            for (x in 1 until size) {
                if (m[y * size + x] == m[y * size + x - 1]) run++
                else {
                    if (run >= 5) score += 3 + (run - 5)
                    run = 1
                }
            }
            if (run >= 5) score += 3 + (run - 5)
        }
        for (x in 0 until size) {
            var run = 1
            for (y in 1 until size) {
                if (m[y * size + x] == m[(y - 1) * size + x]) run++
                else {
                    if (run >= 5) score += 3 + (run - 5)
                    run = 1
                }
            }
            if (run >= 5) score += 3 + (run - 5)
        }
        for (y in 0 until size - 1) {
            for (x in 0 until size - 1) {
                val c = m[y * size + x]
                if (c == m[y * size + x + 1] && c == m[(y + 1) * size + x] && c == m[(y + 1) * size + x + 1]) {
                    score += 3
                }
            }
        }
        var darkCount = 0
        for (b in m) if (b) darkCount++
        val pct = (darkCount * 100) / (size * size)
        score += (kotlin.math.abs(pct - 50) / 5) * 10
        return score
    }
}

/** Draws a crisp QR code on a Compose [Canvas] with a quiet zone. */
@Composable
fun PonifyQrCodeCanvas(
    content: String,
    modifier: Modifier = Modifier,
    darkColor: Color = Color(0xFF121212),
    lightColor: Color = Color.White,
) {
    val matrix = remember(content) {
        runCatching { PonifyQrCode.encode(content) }.getOrNull()
    } ?: return
    Box(
        modifier = modifier
            .aspectRatio(1f)
            .clip(RoundedCornerShape(20.dp))
            .background(lightColor)
            .padding(14.dp),
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val moduleSize = size.width / matrix.size.toFloat()
            val radius = CornerRadius(moduleSize * 0.18f, moduleSize * 0.18f)
            for (y in 0 until matrix.size) {
                for (x in 0 until matrix.size) {
                    if (matrix.get(x, y)) {
                        drawRoundRect(
                            color = darkColor,
                            topLeft = Offset(x * moduleSize, y * moduleSize),
                            size = Size(moduleSize + 0.3f, moduleSize + 0.3f),
                            cornerRadius = radius,
                        )
                    }
                }
            }
        }
    }
}
