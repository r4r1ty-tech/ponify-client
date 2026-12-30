package com.varuna.rustify.ui.theme

import android.graphics.BitmapFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URI

internal actual suspend fun loadCoverArgbPixels(source: String, maxSide: Int): IntArray? = withContext(Dispatchers.IO) {
    runCatching {
        val raw = when {
            source.startsWith("http://", ignoreCase = true) || source.startsWith("https://", ignoreCase = true) -> {
                val conn = URI(source).toURL().openConnection() as? HttpURLConnection ?: return@runCatching null
                conn.connectTimeout = 5000
                conn.readTimeout = 5000
                try {
                    conn.inputStream.use { BitmapFactory.decodeStream(it) }
                } finally {
                    conn.disconnect()
                }
            }
            source.startsWith("file://", ignoreCase = true) -> {
                val file = File(URI(source))
                if (file.isFile) BitmapFactory.decodeFile(file.absolutePath) else null
            }
            else -> {
                val file = File(source)
                if (file.isFile) BitmapFactory.decodeFile(file.absolutePath) else null
            }
        } ?: return@runCatching null
        val w = raw.width
        val h = raw.height
        if (w <= 0 || h <= 0) return@runCatching null
        val scale = minOf(1.0, maxSide.toDouble() / maxOf(w, h))
        val targetW = (w * scale).toInt().coerceAtLeast(1)
        val targetH = (h * scale).toInt().coerceAtLeast(1)
        val scaled = if (targetW == w && targetH == h) raw else android.graphics.Bitmap.createScaledBitmap(raw, targetW, targetH, true)
        val pixels = IntArray(targetW * targetH)
        scaled.getPixels(pixels, 0, targetW, 0, 0, targetW, targetH)
        if (scaled !== raw) scaled.recycle()
        raw.recycle()
        pixels
    }.getOrNull()
}
