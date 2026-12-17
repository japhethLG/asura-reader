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
    Away("Away"),
    Fixed("Fixed"),
}

/** On-device inference backend for Gaze Pause: fast head+eyes (ML Kit) or full iris/eye-gaze (MediaPipe). */
enum class GazeEngine(val label: String) {
    MlKit("ML Kit (Head)"),
    MediaPipe("MediaPipe (Eyes)"),
}

/** Front-camera sampling cadence for on-device Gaze Pause (power vs. responsiveness). */
enum class GazeScanRate(
    val label: String,
    val intervalMs: Long,
) {
    Fast("Fast", 250L),
    Balanced("Balanced", 400L),
    Eco("Eco", 700L),
}

/** Easing responsiveness when Smart Auto-Scroll changes pace between zones. */
enum class SmartTransitionPace(
    val label: String,
    val tauDownSec: Float,
    val tauUpSec: Float,
) {
    Snappy("Snappy", 0.12f, 0.25f),
    Balanced("Balanced", 0.22f, 0.45f),
    Gentle("Gentle", 0.38f, 0.75f),
}

/** Per-state user tuning for Smart (Text-Aware) Auto-Scroll, Focus Zone borders, and Gaze Pause. */
data class SmartScrollConfig(
    val skipMultiplier: Float = 2.75f,   // 1.0..4.0 (blank & fade gutters)
    val artMultiplier: Float = 1.35f,    // 0.5..2.5 (artwork / SFX-only panels)
    val lightMultiplier: Float = 0.90f,  // 0.4..1.5 (short dialogue)
    val readMultiplier: Float = 0.35f,   // 0.15..1.0 (heavy dialogue)
    val focusTopInset: Float = 0.15f,    // 0.00..0.45 (ignored top viewport margin)
    val focusBottomInset: Float = 0.20f, // 0.00..0.45 (ignored bottom viewport margin)
    val showFocusGuide: Boolean = false, // Show subtle horizontal focus-zone guide lines
    val discountSfx: Boolean = true,     // Discount giant/vertical SFX lettering to 25%
    val holdToPause: Boolean = true,     // Press-and-hold anywhere to pause (Hold state)
    val transition: SmartTransitionPace = SmartTransitionPace.Balanced,
    val gazePauseEnabled: Boolean = false,
    val gazeEngine: GazeEngine = GazeEngine.MlKit,
    val gazeAwayDelayMs: Int = 900,           // 400..2500ms before entering Away state
    val gazeAngleThresholdDeg: Int = 25,      // 15..40 deg max head yaw tolerance
    val gazeEyeThreshold: Float = 0.55f,      // 0.35..0.80 max eye-gaze deflection (MediaPipe)
    val gazePauseEyesClosed: Boolean = true,  // Pause when both eyes stay closed
    val gazeScanRate: GazeScanRate = GazeScanRate.Balanced,
    val gazeDarkRoomFallback: Boolean = true, // Keep scrolling if room is too dark to detect face
    val gazeLowBatteryPercent: Int = 20,      // 0 (off) or 10..50%: shut off camera below this when unplugged
    // Modular hands-free labs (opt-in)
    val eyeHeightPacingEnabled: Boolean = false,
    val eyePacingStrength: EyePacingStrength = EyePacingStrength.Balanced,
    val eyePacingSensitivity: Float = 1.0f,   // 0.5..2.0 vertical gaze sensitivity
    val gazeMicroRewindEnabled: Boolean = true,
    val sleepDriftEnabled: Boolean = false,
    val sleepDriftSeconds: Int = 20,          // 10..60s sustained doze + still phone before stopping
) {
    fun coerced(): SmartScrollConfig {
        var top = focusTopInset.coerceIn(0f, 0.45f)
        var bottom = focusBottomInset.coerceIn(0f, 0.45f)
        val maxCombined = 0.80f // Always keep at least 20% active reading band
        if (top + bottom > maxCombined) {
            val scale = maxCombined / (top + bottom)
            top *= scale
            bottom *= scale
        }
        return copy(
            skipMultiplier = skipMultiplier.coerceIn(1.0f, 4.0f),
            artMultiplier = artMultiplier.coerceIn(0.5f, 2.5f),
            lightMultiplier = lightMultiplier.coerceIn(0.4f, 1.5f),
            readMultiplier = readMultiplier.coerceIn(0.15f, 1.0f),
            focusTopInset = top,
            focusBottomInset = bottom,
            gazeAwayDelayMs = gazeAwayDelayMs.coerceIn(400, 2500),
            gazeAngleThresholdDeg = gazeAngleThresholdDeg.coerceIn(15, 40),
            gazeEyeThreshold = gazeEyeThreshold.coerceIn(0.35f, 0.80f),
            gazeLowBatteryPercent = if (gazeLowBatteryPercent <= 0) 0 else gazeLowBatteryPercent.coerceIn(10, 50),
            eyePacingSensitivity = eyePacingSensitivity.coerceIn(0.5f, 2.0f),
            sleepDriftSeconds = sleepDriftSeconds.coerceIn(10, 60),
        )
    }

    /** Active focus window bottom fraction measured from viewport top (0..1). */
    val focusBottomFraction: Float get() = (1f - focusBottomInset).coerceIn(focusTopInset + 0.15f, 1f)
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
    val bandRawWords: FloatArray = bandWords,
) {
    fun wordsFor(discountSfx: Boolean): FloatArray = if (discountSfx) bandWords else bandRawWords
    fun totalWords(discountSfx: Boolean): Float = wordsFor(discountSfx).sum()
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
    const val BANDS = 32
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

    /** Computes effective reading weight for a recognized line, optionally discounting giant/vertical SFX. */
    fun effectiveWordWeight(
        line: OcrLine,
        bitmapWidthPx: Int,
        discountSfx: Boolean = true,
    ): Float {
        if (line.wordCount <= 0 || line.height <= 0 || line.width <= 0) return 0f
        if (line.wordCount == 1 && line.alnumChars == 1 && line.height < 8) return 0f
        val base = (line.wordCount + line.alnumChars / 5f) * 0.5f
        if (!discountSfx) return base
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
        val rawWordSums = FloatArray(bands)
        val empty = BooleanArray(bands) { i -> rawEmptyBands.getOrElse(i) { false } }
        if (bitmapHeight > 0 && bands > 0) {
            for (line in lines) {
                val weight = effectiveWordWeight(line, bitmapWidth, discountSfx = true)
                val rawWeight = effectiveWordWeight(line, bitmapWidth, discountSfx = false)
                if (weight <= 0f && rawWeight <= 0f) continue
                val topF = (line.top.toFloat() / bitmapHeight * bands).coerceIn(0f, bands.toFloat())
                val botF = (line.bottom.toFloat() / bitmapHeight * bands).coerceIn(topF, bands.toFloat())
                val span = botF - topF
                if (span < 1e-3f) {
                    val b = topF.toInt().coerceIn(0, bands - 1)
                    wordSums[b] += weight
                    rawWordSums[b] += rawWeight
                } else {
                    val startBand = topF.toInt().coerceIn(0, bands - 1)
                    val endBand = ceil(botF).toInt().coerceIn(1, bands) - 1
                    for (b in startBand..endBand) {
                        val ov = (minOf(botF, b + 1f) - maxOf(topF, b.toFloat())).coerceAtLeast(0f)
                        val share = ov / span
                        wordSums[b] += weight * share
                        rawWordSums[b] += rawWeight * share
                    }
                }
            }
        }
        for (b in 0 until bands) {
            if (wordSums[b] >= 0.5f) empty[b] = false
        }
        return TileReadingProfile(wordSums, empty, rawWordSums)
    }

    /**
     * Evaluates visible tile slices overlapping the vertical reading focus window and returns
     * a continuous speed multiplier + pace zone, or `null` if less than 25% of the window has been analyzed.
     */
    fun evaluateFocusWindow(
        slices: List<FocusSlice>,
        focusHeightPx: Float,
        config: SmartScrollConfig = SmartScrollConfig(),
    ): PaceTarget? {
        if (focusHeightPx <= 0f || slices.isEmpty()) return null
        val cfg = config.coerced()
        var visibleWords = 0f
        var emptyPx = 0f
        var analyzedPx = 0f

        for (slice in slices) {
            val wordsArr = slice.profile.wordsFor(cfg.discountSfx)
            val n = wordsArr.size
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
                visibleWords += wordsArr[b] * bandOv
                if (slice.profile.bandEmpty[b] && wordsArr[b] < 0.5f) {
                    emptyPx += slice.overlapPx * (bandOv / (fracSpan * n))
                }
            }
            analyzedPx += slice.overlapPx
        }

        if (analyzedPx < focusHeightPx * 0.25f) return null
        val emptyFraction = (emptyPx / analyzedPx).coerceIn(0f, 1f)

        val skipM = cfg.skipMultiplier
        val artM = cfg.artMultiplier
        val lightM = cfg.lightMultiplier
        val readM = cfg.readMultiplier
        val midM = lightM + (readM - lightM) * 0.55f

        val multiplier = when {
            visibleWords >= 10f -> {
                val t = ((visibleWords - 10f) / 25f).coerceIn(0f, 1f)
                midM + (readM - midM) * t
            }
            visibleWords >= 2.0f -> {
                val t = ((visibleWords - 2.0f) / 8.0f).coerceIn(0f, 1f)
                lightM + (midM - lightM) * t
            }
            visibleWords > 0.5f -> {
                val t = ((visibleWords - 0.5f) / 1.5f).coerceIn(0f, 1f)
                artM + (lightM - artM) * t
            }
            emptyFraction >= 0.82f -> skipM
            emptyFraction >= 0.50f -> {
                val t = (emptyFraction - 0.50f) / 0.32f
                artM + (skipM - artM) * t
            }
            else -> artM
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
    fun smoothMultiplier(
        current: Float,
        target: Float,
        dtSec: Float,
        transition: SmartTransitionPace = SmartTransitionPace.Balanced,
    ): Float {
        if (dtSec <= 0f) return current
        val tau = if (target < current) transition.tauDownSec else transition.tauUpSec
        val alpha = (1f - exp((-dtSec / tau).toDouble()).toFloat()).coerceIn(0f, 1f)
        return current + (target - current) * alpha
    }

    /** Smart dwell time for Paged LTR/RTL auto-scroll based on detected words, user speed, and state config. */
    fun pagedDwellMs(
        totalWords: Float,
        speed: Float,
        config: SmartScrollConfig = SmartScrollConfig(),
    ): Long {
        val cfg = config.coerced()
        val safeSpeed = speed.coerceAtLeast(0.4f)
        val scaledWords = totalWords.coerceAtLeast(0f) * 0.5f
        val artM = cfg.artMultiplier
        val lightM = cfg.lightMultiplier
        val readM = cfg.readMultiplier
        val midM = lightM + (readM - lightM) * 0.55f
        val pageMult = when {
            scaledWords >= 10f -> {
                val t = ((scaledWords - 10f) / 25f).coerceIn(0f, 1f)
                midM + (readM - midM) * t
            }
            scaledWords >= 2.0f -> {
                val t = ((scaledWords - 2.0f) / 8.0f).coerceIn(0f, 1f)
                lightM + (midM - lightM) * t
            }
            scaledWords > 0.5f -> {
                val t = ((scaledWords - 0.5f) / 1.5f).coerceIn(0f, 1f)
                artM + (lightM - artM) * t
            }
            else -> artM
        }.coerceAtLeast(0.15f)
        return (4_200f / (pageMult * safeSpeed)).toLong().coerceIn(1_200L, 18_000L)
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

            val profile = withContext(Dispatchers.Default) {
                val emptyBands = computeEmptyBands(work, SmartScrollMath.BANDS)
                val ocrText = runCatching {
                    recognize(InputImage.fromBitmap(work, 0))
                }.getOrElse { err ->
                    if (err is CancellationException) throw err
                    Log.w("SmartScroll", "OCR failed for $key: ${err.message}")
                    return@withContext null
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

                SmartScrollMath.buildProfile(work.width, work.height, lines, emptyBands)
            } ?: return null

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
