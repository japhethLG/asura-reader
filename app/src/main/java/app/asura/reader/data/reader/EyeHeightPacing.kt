package app.asura.reader.data.reader

import kotlin.math.abs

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
 * Uses vertical eye-gaze deflection from MediaPipe blendshapes (`eyeLookDown - eyeLookUp`,
 * combined with a mild pitch component) relative to a slowly adapting personal neutral baseline:
 * - Eyes toward top of screen  -> slows down (`< 1.0x`) so you finish reading above.
 * - Eyes near comfortable center -> neutral (`1.0x`).
 * - Eyes toward bottom of screen -> speeds up (`> 1.0x`) to pull upcoming panels under your gaze.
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
     * and returns a bounded speed multiplier according to [strength].
     */
    fun onSample(
        rawVerticalGaze: Float,
        strength: EyePacingStrength = EyePacingStrength.Balanced,
    ): Float {
        if (!hasBaseline) {
            baseline = rawVerticalGaze
            hasBaseline = true
            smoothedSignal = 0f
            return 1.0f
        }
        // Very slow EMA tracks the user's comfortable holding angle without erasing intentional glances.
        baseline += (rawVerticalGaze - baseline) * BASELINE_ADAPT_ALPHA
        val relative = (rawVerticalGaze - baseline).coerceIn(-1f, 1f)
        smoothedSignal += (relative - smoothedSignal) * SIGNAL_SMOOTH_ALPHA

        return mapSignalToMultiplier(smoothedSignal, strength)
    }

    companion object {
        private const val BASELINE_ADAPT_ALPHA = 0.03f
        private const val SIGNAL_SMOOTH_ALPHA = 0.35f
        private const val DEADZONE = 0.08f
        private const val FULL_RANGE = 0.42f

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

        /** Maps centered vertical gaze signal (-1=top, 0=center, +1=bottom) to speed multiplier. */
        fun mapSignalToMultiplier(
            signal: Float,
            strength: EyePacingStrength = EyePacingStrength.Balanced,
        ): Float {
            val mag = abs(signal)
            if (mag <= DEADZONE) return 1.0f
            val normalized = ((mag - DEADZONE) / (FULL_RANGE - DEADZONE)).coerceIn(0f, 1f)
            return if (signal < 0f) {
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
