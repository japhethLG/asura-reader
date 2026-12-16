package app.asura.reader.data.reader

import android.graphics.Bitmap
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Visual intensity presets for Panel Ambilight edge & side-margin glow. */
enum class AmbilightIntensity(
    val label: String,
    val edgeAlpha: Float,
    val backdropAlpha: Float,
) {
    Off("Off", 0f, 0f),
    Subtle("Subtle", 0.24f, 0.16f),
    Medium("Medium", 0.38f, 0.26f),
    Vivid("Vivid", 0.54f, 0.38f),
}

/** One visible tile's overlap for ambient color evaluation. */
data class AmbilightSlice(
    val bandColors: IntArray,
    val startFrac: Float,
    val endFrac: Float,
    val overlapPx: Float,
)

/**
 * Pure-JVM dominant accent color math for Panel Ambilight.
 * Favors saturated mid-luminance scene accents (crimson energy, blue System boxes, warm sunset)
 * while ignoring pure white speech bubbles, pitch-black gutters, and flat gray tones.
 */
object PanelAmbilightMath {
    const val BANDS = 16
    const val NEUTRAL_DARK_ARGB = 0xFF0A0812.toInt()

    /** Computes a single representative accent ARGB color from a sample of ARGB pixels (0 = neutral). */
    fun extractDominantAccentArgb(pixels: IntArray): Int {
        if (pixels.isEmpty()) return 0
        var sumR = 0.0
        var sumG = 0.0
        var sumB = 0.0
        var totalWeight = 0.0

        for (px in pixels) {
            val r = (px ushr 16) and 0xFF
            val g = (px ushr 8) and 0xFF
            val b = px and 0xFF
            val maxC = maxOf(r, g, b)
            val minC = minOf(r, g, b)
            // Ignore pure black gutters and pure white speech bubbles/margins
            if (maxC < 22 || minC > 232) continue
            val delta = maxC - minC
            val sat = if (maxC > 0) delta.toFloat() / maxC.toFloat() else 0f
            val lum = (r * 0.299f + g * 0.587f + b * 0.114f) / 255f
            // Strongly prefer rich chromatic accents; allow muted color tint if panel is mostly monochrome
            val satWeight = if (sat >= 0.16f) (sat * sat * 6.0f + 0.4f) else (sat * 0.35f)
            val lumWeight = (1f - abs(lum - 0.48f) * 1.35f).coerceIn(0.15f, 1f)
            val w = (satWeight * lumWeight).toDouble()
            if (w <= 0.02) continue
            sumR += r * w
            sumG += g * w
            sumB += b * w
            totalWeight += w
        }

        if (totalWeight < 0.8) return 0
        val avgR = (sumR / totalWeight).roundToInt().coerceIn(0, 255)
        val avgG = (sumG / totalWeight).roundToInt().coerceIn(0, 255)
        val avgB = (sumB / totalWeight).roundToInt().coerceIn(0, 255)

        // Gently lift dark accents so the ambient edge glow reads as luminous color instead of a dark shadow
        val maxC = maxOf(avgR, avgG, avgB)
        val minC = minOf(avgR, avgG, avgB)
        if (maxC - minC < 14) return 0
        val scale = if (maxC < 195) (195f / maxC.coerceAtLeast(1)) else 1f
        val outR = (avgR * scale).roundToInt().coerceIn(0, 255)
        val outG = (avgG * scale).roundToInt().coerceIn(0, 255)
        val outB = (avgB * scale).roundToInt().coerceIn(0, 255)
        return (0xFF shl 24) or (outR shl 16) or (outG shl 8) or outB
    }

    /** Blends visible focus-window slices into one smooth target ARGB ambient color. */
    fun evaluateFocusColor(slices: List<AmbilightSlice>): Int {
        if (slices.isEmpty()) return NEUTRAL_DARK_ARGB
        var sumR = 0.0
        var sumG = 0.0
        var sumB = 0.0
        var totalW = 0.0

        for (slice in slices) {
            val colors = slice.bandColors
            val n = colors.size
            if (n == 0 || slice.overlapPx <= 0f) continue
            val s = slice.startFrac.coerceIn(0f, 1f)
            val e = slice.endFrac.coerceIn(s, 1f)
            if (e - s <= 1e-4f) continue
            val sBand = s * n
            val eBand = e * n
            val startBand = sBand.toInt().coerceIn(0, n - 1)
            val endBand = ceil(eBand).toInt().coerceIn(1, n) - 1
            for (b in startBand..endBand) {
                val argb = colors[b]
                if (argb == 0) continue
                val ov = (minOf(eBand, b + 1f) - maxOf(sBand, b.toFloat())).coerceAtLeast(0f)
                if (ov <= 0f) continue
                val w = ov.toDouble()
                sumR += ((argb ushr 16) and 0xFF) * w
                sumG += ((argb ushr 8) and 0xFF) * w
                sumB += (argb and 0xFF) * w
                totalW += w
            }
        }

        if (totalW <= 0.05) return NEUTRAL_DARK_ARGB
        val r = (sumR / totalW).roundToInt().coerceIn(0, 255)
        val g = (sumG / totalW).roundToInt().coerceIn(0, 255)
        val b = (sumB / totalW).roundToInt().coerceIn(0, 255)
        return (0xFF shl 24) or (r shl 16) or (g shl 8) or b
    }
}

/**
 * Wait-free cache and ~0.3ms strided bitmap sampler for Panel Ambilight.
 * Completely independent of ML Kit OCR so Ambilight works whether Auto-Scroll is on or off.
 */
object PanelAmbilightSampler {
    private const val MAX_CACHE_ENTRIES = 128

    private val cache = ConcurrentHashMap<String, IntArray>()
    private val inFlight = ConcurrentHashMap.newKeySet<String>()

    fun tileKey(file: File, tileTop: Int): String = "${file.absolutePath}:$tileTop"

    fun getCached(key: String): IntArray? = cache[key]

    fun clear() {
        cache.clear()
        inFlight.clear()
    }

    suspend fun sampleIfNeeded(
        key: String,
        bitmapProvider: suspend () -> Bitmap?,
    ): IntArray? {
        cache[key]?.let { return it }
        if (!inFlight.add(key)) return null
        return try {
            val bmp = bitmapProvider() ?: return null
            if (bmp.isRecycled || bmp.width < 16 || bmp.height < 16) return null
            val bands = withContext(Dispatchers.Default) {
                if (bmp.isRecycled) null else extractBandColors(bmp, PanelAmbilightMath.BANDS)
            } ?: return null
            if (cache.size >= MAX_CACHE_ENTRIES) cache.clear()
            cache[key] = bands
            bands
        } finally {
            inFlight.remove(key)
        }
    }

    private fun extractBandColors(bitmap: Bitmap, bands: Int): IntArray {
        val w = bitmap.width
        val h = bitmap.height
        val out = IntArray(bands)
        if (w <= 0 || h <= 0) return out
        val rowBuf = IntArray(w)
        val xStart = (w * 0.05f).toInt().coerceIn(0, w - 1)
        val xEnd = (w * 0.95f).toInt().coerceIn(xStart + 1, w)
        val xStep = ((xEnd - xStart) / 24).coerceAtLeast(1)
        val sampleBuf = IntArray(96)

        for (b in 0 until bands) {
            val y0 = (b * h) / bands
            val y1 = ((b + 1) * h) / bands
            val bandH = y1 - y0
            if (bandH <= 0) continue
            val rowCount = minOf(3, bandH)
            var count = 0
            for (r in 0 until rowCount) {
                val y = (y0 + ((r + 0.5f) * bandH / rowCount).toInt()).coerceIn(y0, y1 - 1)
                bitmap.getPixels(rowBuf, 0, w, 0, y, w, 1)
                var x = xStart
                while (x < xEnd && count < sampleBuf.size) {
                    sampleBuf[count++] = rowBuf[x]
                    x += xStep
                }
            }
            if (count > 0) {
                out[b] = PanelAmbilightMath.extractDominantAccentArgb(sampleBuf.copyOf(count))
            }
        }
        return out
    }
}
