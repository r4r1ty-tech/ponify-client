package com.varuna.rustify.ui.theme

import androidx.compose.ui.graphics.Color
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Platform-specific pixel loader for cover artwork (local file path, `file://`, or `http(s)://` URL).
 * Returns ARGB pixel array downsampled to at most [maxSide] x [maxSide], or `null` if unavailable.
 */
internal expect suspend fun loadCoverArgbPixels(source: String, maxSide: Int = 48): IntArray?

/**
 * Lightweight, LRU-cached extractor of an expressive non-grey dominant colour from album cover art.
 */
object CoverColorExtractor {
    private const val MAX_CACHE_ENTRIES = 64
    private const val SAMPLE_SIDE = 48
    private const val HUE_BUCKETS = 24

    private sealed interface CacheEntry {
        data class Hit(val color: Color) : CacheEntry
        data object Miss : CacheEntry
    }

    private val mutex = Mutex()
    private val cache = LinkedHashMap<String, CacheEntry>(MAX_CACHE_ENTRIES, 0.75f, true)

    /**
     * Extracts the most expressive non-grey dominant colour from [source] (file path or URL),
     * using an in-memory LRU cache and offloading I/O and math to background dispatchers.
     */
    suspend fun extractFromSource(source: String?): Color? {
        val key = source?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        mutex.withLock {
            when (val existing = cache[key]) {
                is CacheEntry.Hit -> return existing.color
                CacheEntry.Miss -> return null
                null -> Unit
            }
        }
        val pixels = loadCoverArgbPixels(key, SAMPLE_SIDE)
        val extracted = if (pixels == null || pixels.isEmpty()) {
            null
        } else {
            withContext(Dispatchers.Default) {
                extractExpressiveColor(pixels)
            }
        }
        mutex.withLock {
            if (cache.size >= MAX_CACHE_ENTRIES) {
                val eldest = cache.entries.firstOrNull()?.key
                if (eldest != null) cache.remove(eldest)
            }
            cache[key] = if (extracted != null) CacheEntry.Hit(extracted) else CacheEntry.Miss
        }
        return extracted
    }

    /** Clears the in-memory cover colour cache (primarily for tests). */
    suspend fun clearCache() {
        mutex.withLock { cache.clear() }
    }

    /**
     * Selects the richest, harmonious non-grey dominant colour from ARGB [pixels].
     * Returns `null` when the image is effectively monochrome/greyscale or empty.
     */
    fun extractExpressiveColor(pixels: IntArray): Color? {
        if (pixels.isEmpty()) return null

        val bucketScore = DoubleArray(HUE_BUCKETS)
        val bucketWeight = DoubleArray(HUE_BUCKETS)
        val bucketR = DoubleArray(HUE_BUCKETS)
        val bucketG = DoubleArray(HUE_BUCKETS)
        val bucketB = DoubleArray(HUE_BUCKETS)

        val step = (pixels.size / (SAMPLE_SIDE * SAMPLE_SIDE)).coerceAtLeast(1)
        var i = 0
        while (i < pixels.size) {
            val argb = pixels[i]
            i += step
            val alpha = (argb ushr 24) and 0xFF
            if (alpha < 128) continue

            val r = ((argb ushr 16) and 0xFF) / 255.0
            val g = ((argb ushr 8) and 0xFF) / 255.0
            val b = (argb and 0xFF) / 255.0

            val cMax = max(r, max(g, b))
            val cMin = min(r, min(g, b))
            val delta = cMax - cMin
            val l = (cMax + cMin) * 0.5
            if (l < 0.12 || l > 0.90) continue

            val s = if (delta < 1e-5) 0.0 else delta / (1.0 - abs(2.0 * l - 1.0))
            if (s < 0.16) continue

            val hDeg = when {
                delta < 1e-5 -> 0.0
                cMax == r -> 60.0 * (((g - b) / delta) % 6.0)
                cMax == g -> 60.0 * (((b - r) / delta) + 2.0)
                else -> 60.0 * (((r - g) / delta) + 4.0)
            }.let { if (it < 0.0) it + 360.0 else it }

            val bucket = ((hDeg / 360.0) * HUE_BUCKETS).toInt().coerceIn(0, HUE_BUCKETS - 1)
            // Balance population and vividness; penalize extreme near-black/near-white highlights.
            val lightnessHarmony = 1.0 - abs(l - 0.52) * 0.85
            val weight = (0.35 + 0.65 * s) * lightnessHarmony.coerceAtLeast(0.25)

            bucketScore[bucket] += weight * (0.4 + 0.6 * s)
            bucketWeight[bucket] += weight
            bucketR[bucket] += r * weight
            bucketG[bucket] += g * weight
            bucketB[bucket] += b * weight
        }

        var bestBucket = -1
        var bestScore = 0.0
        for (b in 0 until HUE_BUCKETS) {
            if (bucketScore[b] > bestScore && bucketWeight[b] > 0.0) {
                bestScore = bucketScore[b]
                bestBucket = b
            }
        }
        if (bestBucket < 0) return null

        val w = bucketWeight[bestBucket]
        val avgR = (bucketR[bestBucket] / w).coerceIn(0.0, 1.0)
        val avgG = (bucketG[bestBucket] / w).coerceIn(0.0, 1.0)
        val avgB = (bucketB[bestBucket] / w).coerceIn(0.0, 1.0)
        return Color(
            red = (avgR * 255.0).roundToInt().coerceIn(0, 255),
            green = (avgG * 255.0).roundToInt().coerceIn(0, 255),
            blue = (avgB * 255.0).roundToInt().coerceIn(0, 255),
        )
    }
}
