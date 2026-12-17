package app.asura.reader.data.reader

import kotlin.math.abs
import kotlin.math.hypot

/** Strength preset for Eye-Height Paced Auto-Scroll. */
enum class EyePacingStrength(
    val label: String,
    val minMult: Float,
    val maxMult: Float,
) {
    Gentle("Gentle", 0.65f, 1.35f),
    Balanced("Balanced", 0.45f, 1.55f),
    Responsive("Responsive", 0.30f, 1.75f),
}

/**
 * Pure-JVM self-contained module for Eye-Height Paced Auto-Scroll.
 *
 * Fuses MediaPipe vertical eye blendshapes (`eyeLookDown - eyeLookUp`) with rotation-invariant
 * iris-to-eye-corner vertical geometry relative to a drift-resistant personal neutral baseline:
 * - Eyes toward upper third of screen -> slows down (`< 1.0x`) so you finish reading above.
 * - Eyes near comfortable center      -> neutral (`1.0x`).
 * - Eyes toward lower third of screen -> speeds up (`> 1.0x`) to pull upcoming panels under your gaze.
 */
class EyeHeightPacer {
    private var baseline: Float = 0f
    private var hasBaseline: Boolean = false
    private var smoothedSignal: Float = 0f

    fun reset() {
        baseline = 0f
        hasBaseline = false
        smoothedSignal = 0f
    }

    /**
     * Feeds a raw vertical gaze score (negative = looking up, positive = looking down)
     * and returns a bounded speed multiplier according to [strength] and [sensitivity].
     */
    fun onSample(
        rawVerticalGaze: Float,
        strength: EyePacingStrength = EyePacingStrength.Balanced,
        sensitivity: Float = 1.0f,
    ): Float {
        if (!hasBaseline) {
            baseline = rawVerticalGaze
            hasBaseline = true
            smoothedSignal = 0f
            return 1.0f
        }
        val preRelative = (rawVerticalGaze - baseline).coerceIn(-1f, 1f)
        // Drift-resistant baseline: gently tracks tiny posture changes near neutral,
        // but barely moves while intentionally holding gaze at the top or bottom of the screen.
        val adaptAlpha = if (abs(preRelative) <= NEUTRAL_ADAPT_BAND) {
            BASELINE_NEUTRAL_ALPHA
        } else {
            BASELINE_DEFLECTED_ALPHA
        }
        baseline += (rawVerticalGaze - baseline) * adaptAlpha
        val relative = (rawVerticalGaze - baseline).coerceIn(-1f, 1f)
        smoothedSignal += (relative - smoothedSignal) * SIGNAL_SMOOTH_ALPHA

        return mapSignalToMultiplier(smoothedSignal, strength, sensitivity)
    }

    companion object {
        private const val NEUTRAL_ADAPT_BAND = 0.06f
        private const val BASELINE_NEUTRAL_ALPHA = 0.015f
        private const val BASELINE_DEFLECTED_ALPHA = 0.0015f
        private const val SIGNAL_SMOOTH_ALPHA = 0.45f

        /**
         * Tighter, asymmetric on-screen vertical gaze thresholds calibrated for smartphone viewing
         * (~10-18 deg top-to-bottom vertical eyeball travel with a top-bezel front camera).
         */
        const val DEADZONE = 0.035f
        const val FULL_RANGE_UP = 0.14f
        const val FULL_RANGE_DOWN = 0.18f

        private const val BLENDSHAPE_WEIGHT = 0.60f
        private const val IRIS_WEIGHT = 0.40f
        private const val IRIS_VERTICAL_GAIN = 3.0f

        /** Minimum away duration before micro-rewind gently nudges back on resume. */
        const val MICRO_REWIND_MIN_AWAY_MS = 2_500L
        /** Fraction of viewport height rewound when returning from a sustained Away pause. */
        const val MICRO_REWIND_VIEWPORT_FRACTION = 0.12f

        /** Computes raw vertical eye gaze in [-1, 1] from MediaPipe blendshapes (+down, -up). */
        fun extractVerticalGaze(blendshapes: Map<String, Float>): Float {
            if (blendshapes.isEmpty()) return 0f
            val lookDown = ((blendshapes["eyeLookDownLeft"] ?: 0f) + (blendshapes["eyeLookDownRight"] ?: 0f)) * 0.5f
            val lookUp = ((blendshapes["eyeLookUpLeft"] ?: 0f) + (blendshapes["eyeLookUpRight"] ?: 0f)) * 0.5f
            return (lookDown - lookUp).coerceIn(-1f, 1f)
        }

        /**
         * Computes a rotation-invariant, scale-invariant vertical iris displacement (+down, -up)
         * in pixel space using forehead (10) -> chin (152) as the face's down unit vector and rigid
         * inner/outer eye corners (33/133, 263/362) so upper-eyelid droop does not cancel downward gaze.
         */
        fun extractIrisVerticalOffset(
            forehead: Pair<Float, Float>,
            chin: Pair<Float, Float>,
            leftOuter: Pair<Float, Float>,
            leftInner: Pair<Float, Float>,
            leftIris: Pair<Float, Float>,
            rightOuter: Pair<Float, Float>,
            rightInner: Pair<Float, Float>,
            rightIris: Pair<Float, Float>,
        ): Float? {
            val fdx = chin.first - forehead.first
            val fdy = chin.second - forehead.second
            val faceLen = hypot(fdx, fdy)
            if (faceLen < 1e-3f) return null
            val ux = fdx / faceLen
            val uy = fdy / faceLen

            fun singleEyeOffset(
                outer: Pair<Float, Float>,
                inner: Pair<Float, Float>,
                iris: Pair<Float, Float>,
            ): Float? {
                val eyeW = hypot(inner.first - outer.first, inner.second - outer.second)
                if (eyeW < 1e-3f) return null
                val midX = (outer.first + inner.first) * 0.5f
                val midY = (outer.second + inner.second) * 0.5f
                return ((iris.first - midX) * ux + (iris.second - midY) * uy) / eyeW
            }

            val left = singleEyeOffset(leftOuter, leftInner, leftIris)
            val right = singleEyeOffset(rightOuter, rightInner, rightIris)
            val avg = when {
                left != null && right != null -> (left + right) * 0.5f
                left != null -> left
                right != null -> right
                else -> return null
            }
            return (avg * IRIS_VERTICAL_GAIN).coerceIn(-1f, 1f)
        }

        /**
         * Fuses MediaPipe blendshape vertical gaze with iris-to-corner vertical geometry.
         * Falls back cleanly to whichever signal is available.
         */
        fun fuseVerticalGaze(
            blendshapes: Map<String, Float>,
            irisVerticalOffset: Float? = null,
        ): Float {
            val hasBlend = blendshapes.isNotEmpty()
            val blend = if (hasBlend) extractVerticalGaze(blendshapes) else 0f
            if (irisVerticalOffset == null) return blend
            if (!hasBlend) return irisVerticalOffset.coerceIn(-1f, 1f)
            return (blend * BLENDSHAPE_WEIGHT + irisVerticalOffset * IRIS_WEIGHT).coerceIn(-1f, 1f)
        }

        /**
         * Maps centered vertical gaze signal (-1=top, 0=center, +1=bottom) to speed multiplier.
         * [sensitivity] (0.5..2.0, default 1.0) scales how small an eye shift reaches full pacing.
         */
        fun mapSignalToMultiplier(
            signal: Float,
            strength: EyePacingStrength = EyePacingStrength.Balanced,
            sensitivity: Float = 1.0f,
        ): Float {
            val scaled = signal * sensitivity.coerceIn(0.5f, 2.0f)
            val mag = abs(scaled)
            if (mag <= DEADZONE) return 1.0f
            val fullRange = if (scaled < 0f) FULL_RANGE_UP else FULL_RANGE_DOWN
            val normalized = ((mag - DEADZONE) / (fullRange - DEADZONE)).coerceIn(0f, 1f)
            return if (scaled < 0f) {
                // Looking toward top of screen -> brake smoothly
                1.0f - (1.0f - strength.minMult) * normalized
            } else {
                // Looking toward bottom of screen -> accelerate smoothly
                1.0f + (strength.maxMult - 1.0f) * normalized
            }
        }

        /** Computes how many pixels to rewind when returning from an Away pause (0 if brief). */
        fun microRewindPx(awayDurationMs: Long, viewportHeightPx: Int): Int {
            if (awayDurationMs < MICRO_REWIND_MIN_AWAY_MS || viewportHeightPx <= 0) return 0
            return (viewportHeightPx * MICRO_REWIND_VIEWPORT_FRACTION).toInt().coerceIn(48, 360)
        }
    }
}
