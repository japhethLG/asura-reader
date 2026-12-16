package app.asura.reader.data.reader

import android.graphics.Bitmap
import android.util.Log
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.TextRecognizer
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.math.ceil
import kotlin.math.exp
import kotlin.math.sqrt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext

/** Current pacing zone shown in the floating Smart Auto-Scroll pill. */
enum class ScrollPaceZone(val label: String) {
    Skip("Skip"),
    Art("Art"),
    Light("Light"),
    Read("Read"),
    Hold("Hold"),
    Fixed("Fixed"),
}

/** Pure JVM representation of a recognized OCR text line inside a tile. */
data class OcrLine(
    val top: Int,
    val bottom: Int,
    val width: Int,
    val height: Int,
    val wordCount: Int,
    val alnumChars: Int,
)

/** Per-tile vertical reading density profile across [SmartScrollMath.BANDS] horizontal bands. */
data class TileReadingProfile(
    val bandWords: FloatArray,
    val bandEmpty: BooleanArray,
) {
    val totalWords: Float get() = bandWords.sum()
}

/** One visible tile's overlap with the reader's vertical focus window. */
data class FocusSlice(
    val profile: TileReadingProfile,
    val startFrac: Float,
    val endFrac: Float,
    val overlapPx: Float,
)

/** Target auto-scroll speed multiplier and human-readable pace zone for the current viewport. */
data class PaceTarget(
    val multiplier: Float,
    val zone: ScrollPaceZone,
)

/**
 * Pure Kotlin/JVM math for Smart Auto-Scroll: word counting, giant-SFX discounting,
 * vertical band projection, viewport reading-density speed curve, asymmetric cruise-control
 * easing, and paged-mode dwell timing.
 */
object SmartScrollMath {
    const val BANDS = 16
    const val MIN_MULTIPLIER = 0.32f
    const val ART_MULTIPLIER = 1.35f
    const val SKIP_MULTIPLIER = 2.75f

    private val whitespaceRegex = Regex("\\s+")

    /** Counts readable ASCII-letter/digit tokens and total alphanumeric characters; ignores punctuation-only tokens. */
    fun countReadableStats(text: String): Pair<Int, Int> {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return 0 to 0
        var words = 0
        var alnumChars = 0
        for (token in trimmed.split(whitespaceRegex)) {
            var tokenAlnum = 0
            for (ch in token) {
                if (ch in 'a'..'z' || ch in 'A'..'Z' || ch in '0'..'9') {
                    tokenAlnum++
                }
            }
            if (tokenAlnum >= 1) {
                words++
                alnumChars += tokenAlnum
            }
        }
        return words to alnumChars
    }

    /** Computes effective reading weight for a recognized line, discounting giant/vertical SFX and smudges. */
    fun effectiveWordWeight(line: OcrLine, bitmapWidthPx: Int): Float {
        if (line.wordCount <= 0 || line.height <= 0 || line.width <= 0) return 0f
        if (line.wordCount == 1 && line.alnumChars == 1 && line.height < 8) return 0f
        val base = (line.wordCount + line.alnumChars / 5f) * 0.5f
        val isGiantSfx = line.wordCount <= 2 &&
            bitmapWidthPx > 0 &&
            (line.height.toFloat() / bitmapWidthPx) >= 0.085f
        val isVerticalSfx = line.wordCount == 1 && line.height > line.width * 2
        return if (isGiantSfx || isVerticalSfx) base * 0.25f else base
    }

    /** Projects OCR lines and empty-gutter flags onto [bands] normalized horizontal slices. */
    fun buildProfile(
        bitmapWidth: Int,
        bitmapHeight: Int,
        lines: List<OcrLine>,
        rawEmptyBands: BooleanArray,
        bands: Int = BANDS,
    ): TileReadingProfile {
        val wordSums = FloatArray(bands)
        val empty = BooleanArray(bands) { i -> rawEmptyBands.getOrElse(i) { false } }
        if (bitmapHeight > 0 && bands > 0) {
            for (line in lines) {
                val weight = effectiveWordWeight(line, bitmapWidth)
                if (weight <= 0f) continue
                val topF = (line.top.toFloat() / bitmapHeight * bands).coerceIn(0f, bands.toFloat())
                val botF = (line.bottom.toFloat() / bitmapHeight * bands).coerceIn(topF, bands.toFloat())
                val span = botF - topF
                if (span < 1e-3f) {
                    val b = topF.toInt().coerceIn(0, bands - 1)
                    wordSums[b] += weight
                } else {
                    val startBand = topF.toInt().coerceIn(0, bands - 1)
                    val endBand = ceil(botF).toInt().coerceIn(1, bands) - 1
                    for (b in startBand..endBand) {
                        val ov = (minOf(botF, b + 1f) - maxOf(topF, b.toFloat())).coerceAtLeast(0f)
                        wordSums[b] += weight * (ov / span)
                    }
                }
            }
        }
        for (b in 0 until bands) {
            if (wordSums[b] >= 0.5f) empty[b] = false
        }
        return TileReadingProfile(wordSums, empty)
    }

    /**
     * Evaluates visible tile slices overlapping the vertical reading focus window and returns
     * a continuous speed multiplier + pace zone, or `null` if less than 25% of the window has been analyzed.
     */
    fun evaluateFocusWindow(slices: List<FocusSlice>, focusHeightPx: Float): PaceTarget? {
        if (focusHeightPx <= 0f || slices.isEmpty()) return null
        var visibleWords = 0f
        var emptyPx = 0f
        var analyzedPx = 0f

        for (slice in slices) {
            val n = slice.profile.bandWords.size
            if (n == 0 || slice.overlapPx <= 0f) continue
            val s = slice.startFrac.coerceIn(0f, 1f)
            val e = slice.endFrac.coerceIn(s, 1f)
            val fracSpan = e - s
            if (fracSpan <= 1e-4f) continue
            val sBand = s * n
            val eBand = e * n
            val startBand = sBand.toInt().coerceIn(0, n - 1)
            val endBand = ceil(eBand).toInt().coerceIn(1, n) - 1
            for (b in startBand..endBand) {
                val bandOv = (minOf(eBand, b + 1f) - maxOf(sBand, b.toFloat())).coerceAtLeast(0f)
                visibleWords += slice.profile.bandWords[b] * bandOv
                if (slice.profile.bandEmpty[b]) {
                    emptyPx += slice.overlapPx * (bandOv / (fracSpan * n))
                }
            }
            analyzedPx += slice.overlapPx
        }

        if (analyzedPx < focusHeightPx * 0.25f) return null
        val emptyFraction = (emptyPx / analyzedPx).coerceIn(0f, 1f)

        val multiplier = when {
            visibleWords >= 3f -> (0.96f / (1f + (visibleWords - 3f) * 0.036f)).coerceIn(MIN_MULTIPLIER, 0.96f)
            visibleWords > 0.5f -> {
                val t = (visibleWords - 0.5f) / 2.5f
                ART_MULTIPLIER + (0.96f - ART_MULTIPLIER) * t
            }
            emptyFraction >= 0.82f -> SKIP_MULTIPLIER
            emptyFraction >= 0.50f -> {
                val t = (emptyFraction - 0.50f) / 0.32f
                ART_MULTIPLIER + (SKIP_MULTIPLIER - ART_MULTIPLIER) * t
            }
            else -> ART_MULTIPLIER
        }

        val zone = when {
            visibleWords >= 10f -> ScrollPaceZone.Read
            visibleWords >= 1.5f -> ScrollPaceZone.Light
            emptyFraction >= 0.65f -> ScrollPaceZone.Skip
            else -> ScrollPaceZone.Art
        }
        return PaceTarget(multiplier, zone)
    }

    /** Asymmetric frame-rate-independent EMA: brakes quickly into dialogue, accelerates gently into art/gaps. */
    fun smoothMultiplier(current: Float, target: Float, dtSec: Float): Float {
        if (dtSec <= 0f) return current
        val tau = if (target < current) 0.22f else 0.45f
        val alpha = (1f - exp((-dtSec / tau).toDouble()).toFloat()).coerceIn(0f, 1f)
        return current + (target - current) * alpha
    }

    /** Smart dwell time for Paged LTR/RTL auto-scroll based on detected words and user speed multiplier. */
    fun pagedDwellMs(totalWords: Float, speed: Float): Long {
        val safeSpeed = speed.coerceAtLeast(0.4f)
        val baseMs = 2_800f + totalWords.coerceAtLeast(0f) * 260f
        return (baseMs / safeSpeed).toLong().coerceIn(1_200L, 18_000L)
    }
}

/**
 * On-device ML Kit Text Recognition v2 (Latin) + fast pixel-variance empty-gutter analyzer.
 * Lazy-initialized only when Smart Auto-Scroll is actually active, with wait-free profile lookups.
 */
object SmartScrollAnalyzer {

    private const val MAX_CACHE_ENTRIES = 128

    private val recognizer: TextRecognizer by lazy {
        TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    }

    private val cache = ConcurrentHashMap<String, TileReadingProfile>()
    private val inFlight = ConcurrentHashMap.newKeySet<String>()

    fun tileKey(file: File, tileTop: Int): String = "${file.absolutePath}:$tileTop"

    fun getCached(key: String): TileReadingProfile? = cache[key]

    fun clear() {
        cache.clear()
        inFlight.clear()
    }

    suspend fun analyzeIfNeeded(
        key: String,
        bitmapProvider: suspend () -> Bitmap?,
    ): TileReadingProfile? {
        cache[key]?.let { return it }
        if (!inFlight.add(key)) return null
        var ownedCopy: Bitmap? = null
        return try {
            val src = bitmapProvider() ?: return null
            if (src.isRecycled || src.width < 32 || src.height < 32) return null

            val work: Bitmap = if (src.width > 960 || src.config != Bitmap.Config.ARGB_8888) {
                val targetW = src.width.coerceAtMost(960)
                val targetH = ((src.height.toLong() * targetW) / src.width).toInt().coerceAtLeast(32)
                val prepared = withContext(Dispatchers.Default) {
                    val base = if (src.config != Bitmap.Config.ARGB_8888) {
                        src.copy(Bitmap.Config.ARGB_8888, false)
                    } else {
                        src
                    }
                    if (base.width > 960) {
                        val scaled = Bitmap.createScaledBitmap(base, targetW, targetH, true)
                        if (base !== src && base !== scaled) base.recycle()
                        scaled
                    } else {
                        base
                    }
                }
                if (prepared !== src) ownedCopy = prepared
                prepared
            } else {
                src
            }

            if (work.isRecycled || work.width < 32 || work.height < 32) return null

            val emptyBands = withContext(Dispatchers.Default) {
                computeEmptyBands(work, SmartScrollMath.BANDS)
            }

            val ocrText = runCatching {
                recognize(InputImage.fromBitmap(work, 0))
            }.getOrElse { err ->
                if (err is CancellationException) throw err
                Log.w("SmartScroll", "OCR failed for $key: ${err.message}")
                return null
            }

            val lines = ocrText.textBlocks.flatMap { it.lines }.mapNotNull { line ->
                val box = line.boundingBox ?: return@mapNotNull null
                val (words, chars) = SmartScrollMath.countReadableStats(line.text)
                OcrLine(
                    top = box.top,
                    bottom = box.bottom,
                    width = box.width(),
                    height = box.height(),
                    wordCount = words,
                    alnumChars = chars,
                )
            }

            val profile = SmartScrollMath.buildProfile(work.width, work.height, lines, emptyBands)
            if (cache.size >= MAX_CACHE_ENTRIES) {
                cache.clear()
            }
            cache[key] = profile
            profile
        } finally {
            ownedCopy?.let { copy ->
                if (!copy.isRecycled) runCatching { copy.recycle() }
            }
            inFlight.remove(key)
        }
    }

    /** Fast ~0.3ms strided pixel-variance check to detect blank/solid/fade gutters per band. */
    private fun computeEmptyBands(bitmap: Bitmap, bands: Int): BooleanArray {
        val w = bitmap.width
        val h = bitmap.height
        val empty = BooleanArray(bands)
        if (w <= 0 || h <= 0) return empty

        val rowBuf = IntArray(w)
        val xStart = (w * 0.04f).toInt().coerceIn(0, w - 1)
        val xEnd = (w * 0.96f).toInt().coerceIn(xStart + 1, w)
        val xStep = ((xEnd - xStart) / 32).coerceAtLeast(1)

        for (b in 0 until bands) {
            val y0 = (b * h) / bands
            val y1 = ((b + 1) * h) / bands
            val bandH = y1 - y0
            if (bandH <= 0) {
                empty[b] = true
                continue
            }
            val rowCount = minOf(4, bandH)
            var totalRowSpread = 0
            var sumLum = 0L
            var sumLumSq = 0L
            var pixelCount = 0

            for (r in 0 until rowCount) {
                val y = (y0 + ((r + 0.5f) * bandH / rowCount).toInt()).coerceIn(y0, y1 - 1)
                bitmap.getPixels(rowBuf, 0, w, 0, y, w, 1)
                var rMin = 255
                var rMax = 0
                var gMin = 255
                var gMax = 0
                var bMin = 255
                var bMax = 0

                var x = xStart
                while (x < xEnd) {
                    val px = rowBuf[x]
                    val cr = (px ushr 16) and 0xFF
                    val cg = (px ushr 8) and 0xFF
                    val cb = px and 0xFF
                    if (cr < rMin) rMin = cr
                    if (cr > rMax) rMax = cr
                    if (cg < gMin) gMin = cg
                    if (cg > gMax) gMax = cg
                    if (cb < bMin) bMin = cb
                    if (cb > bMax) bMax = cb
                    val lum = ((cr * 77 + cg * 150 + cb * 29) ushr 8).toLong()
                    sumLum += lum
                    sumLumSq += lum * lum
                    pixelCount++
                    x += xStep
                }
                totalRowSpread += maxOf(rMax - rMin, gMax - gMin, bMax - bMin)
            }

            if (pixelCount == 0) {
                empty[b] = true
                continue
            }
            val avgRowSpread = totalRowSpread.toFloat() / rowCount
            val mean = sumLum.toDouble() / pixelCount
            val variance = (sumLumSq.toDouble() / pixelCount - mean * mean).coerceAtLeast(0.0)
            val stdDev = sqrt(variance)
            empty[b] = avgRowSpread <= 18f && stdDev <= 14.0
        }
        return empty
    }

    private suspend fun recognize(image: InputImage): Text = suspendCancellableCoroutine { cont ->
        recognizer.process(image)
            .addOnSuccessListener { result ->
                if (cont.isActive) cont.resume(result)
            }
            .addOnFailureListener { err ->
                if (cont.isActive) cont.resumeWithException(err)
            }
    }
}
