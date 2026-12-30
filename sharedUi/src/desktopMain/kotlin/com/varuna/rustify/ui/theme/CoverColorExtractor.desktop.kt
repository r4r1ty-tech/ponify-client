package com.varuna.rustify.ui.theme

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.awt.Image
import java.awt.image.BufferedImage
import java.io.File
import java.net.HttpURLConnection
import java.net.URI
import javax.imageio.ImageIO

internal actual suspend fun loadCoverArgbPixels(source: String, maxSide: Int): IntArray? = withContext(Dispatchers.IO) {
    runCatching {
        val image: BufferedImage? = when {
            source.startsWith("http://", ignoreCase = true) || source.startsWith("https://", ignoreCase = true) -> {
                val conn = URI(source).toURL().openConnection() as? HttpURLConnection ?: return@runCatching null
                conn.connectTimeout = 5000
                conn.readTimeout = 5000
                conn.setRequestProperty("User-Agent", "Ponify/1.0")
                try {
                    conn.inputStream.use { stream -> ImageIO.read(stream) }
                } finally {
                    conn.disconnect()
                }
            }
            source.startsWith("file://", ignoreCase = true) -> {
                val file = File(URI(source))
                if (file.isFile) ImageIO.read(file) else null
            }
            else -> {
                val file = File(source)
                if (file.isFile) ImageIO.read(file) else null
            }
        }
        val src = image ?: return@runCatching null
        val w = src.width
        val h = src.height
        if (w <= 0 || h <= 0) return@runCatching null

        val scale = minOf(1.0, maxSide.toDouble() / maxOf(w, h))
        val targetW = (w * scale).toInt().coerceAtLeast(1)
        val targetH = (h * scale).toInt().coerceAtLeast(1)
        val scaled = if (targetW == w && targetH == h && src.type == BufferedImage.TYPE_INT_ARGB) {
            src
        } else {
            val out = BufferedImage(targetW, targetH, BufferedImage.TYPE_INT_ARGB)
            val g = out.createGraphics()
            try {
                g.drawImage(src.getScaledInstance(targetW, targetH, Image.SCALE_AREA_AVERAGING), 0, 0, null)
            } finally {
                g.dispose()
            }
            out
        }
        scaled.getRGB(0, 0, targetW, targetH, null, 0, targetW)
    }.getOrNull()
}
