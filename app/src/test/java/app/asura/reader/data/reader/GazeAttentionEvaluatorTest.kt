package app.asura.reader.data.reader

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GazeAttentionEvaluatorTest {

    @Test
    fun normalBlinkDoesNotPauseButSustainedEyesClosedTriggersAway() {
        val eval = GazeAttentionEvaluator()
        val cfg = SmartScrollConfig(
            gazePauseEnabled = true,
            gazeAwayDelayMs = 900,
            gazePauseEyesClosed = true,
        )

        // Looking at screen
        assertEquals(
            GazeAttentionStatus.Attentive,
            eval.onSample(GazeFrameSample(facePresent = true, leftEyeOpen = 0.9f, rightEyeOpen = 0.9f, nowMs = 1_000L), cfg),
        )
        // Brief blink (300ms) -> stays Attentive
        assertEquals(
            GazeAttentionStatus.Attentive,
            eval.onSample(GazeFrameSample(facePresent = true, leftEyeOpen = 0.1f, rightEyeOpen = 0.1f, nowMs = 1_300L), cfg),
        )
        // Eyes reopen -> resets timer
        assertEquals(
            GazeAttentionStatus.Attentive,
            eval.onSample(GazeFrameSample(facePresent = true, leftEyeOpen = 0.85f, rightEyeOpen = 0.85f, nowMs = 1_600L), cfg),
        )
        // Sustained closed eyes >= 900ms -> Away
        assertEquals(
            GazeAttentionStatus.Attentive,
            eval.onSample(GazeFrameSample(facePresent = true, leftEyeOpen = 0.1f, rightEyeOpen = 0.15f, nowMs = 2_000L), cfg),
        )
        assertEquals(
            GazeAttentionStatus.Away,
            eval.onSample(GazeFrameSample(facePresent = true, leftEyeOpen = 0.1f, rightEyeOpen = 0.15f, nowMs = 2_950L), cfg),
        )
        // Looking back resumes immediately
        assertEquals(
            GazeAttentionStatus.Attentive,
            eval.onSample(GazeFrameSample(facePresent = true, leftEyeOpen = 0.9f, rightEyeOpen = 0.9f, nowMs = 3_200L), cfg),
        )
    }

    @Test
    fun headTurnBeyondThresholdTriggersAwayAndRespectsTolerance() {
        val eval = GazeAttentionEvaluator()
        val strictCfg = SmartScrollConfig(gazePauseEnabled = true, gazeAwayDelayMs = 600, gazeAngleThresholdDeg = 20)
        val looseCfg = SmartScrollConfig(gazePauseEnabled = true, gazeAwayDelayMs = 600, gazeAngleThresholdDeg = 35)

        // 28° yaw is outside 20° tolerance -> pauses after delay
        assertEquals(
            GazeAttentionStatus.Starting,
            eval.onSample(GazeFrameSample(facePresent = true, yawDeg = 28f, nowMs = 100L), strictCfg),
        )
        assertEquals(
            GazeAttentionStatus.Away,
            eval.onSample(GazeFrameSample(facePresent = true, yawDeg = 28f, nowMs = 750L), strictCfg),
        )

        // Same 28° yaw is within 35° tolerance -> Attentive
        assertEquals(
            GazeAttentionStatus.Attentive,
            eval.onSample(GazeFrameSample(facePresent = true, yawDeg = 28f, nowMs = 1_000L), looseCfg),
        )
    }

    @Test
    fun darkRoomFallbackAvoidsFalsePauseWhenTooDark() {
        val eval = GazeAttentionEvaluator()
        val cfg = SmartScrollConfig(
            gazePauseEnabled = true,
            gazeAwayDelayMs = 600,
            gazeDarkRoomFallback = true,
        )

        // Pitch black frame (avgLuma = 8) with no face -> DarkFallback (not Away!)
        assertEquals(
            GazeAttentionStatus.DarkFallback,
            eval.onSample(GazeFrameSample(facePresent = false, avgLuma = 8f, nowMs = 100L), cfg),
        )
        assertEquals(
            GazeAttentionStatus.DarkFallback,
            eval.onSample(GazeFrameSample(facePresent = false, avgLuma = 8f, nowMs = 2_000L), cfg),
        )

        // Even in dim light, if screen illuminates face and ML Kit detects it, gaze still works!
        assertEquals(
            GazeAttentionStatus.Attentive,
            eval.onSample(GazeFrameSample(facePresent = true, yawDeg = 5f, avgLuma = 12f, nowMs = 2_400L), cfg),
        )

        // When dark room fallback is disabled, dark frame with no face pauses as Away
        val noFallback = cfg.copy(gazeDarkRoomFallback = false)
        eval.reset()
        eval.onSample(GazeFrameSample(facePresent = false, avgLuma = 8f, nowMs = 100L), noFallback)
        assertEquals(
            GazeAttentionStatus.Away,
            eval.onSample(GazeFrameSample(facePresent = false, avgLuma = 8f, nowMs = 800L), noFallback),
        )
    }

    @Test
    fun lowBatteryShutoffRespectsThresholdAndChargingState() {
        assertTrue(GazeAttentionEvaluator.isLowBatteryShutoff(batteryPercent = 18, isCharging = false, thresholdPercent = 20))
        assertTrue(GazeAttentionEvaluator.isLowBatteryShutoff(batteryPercent = 20, isCharging = false, thresholdPercent = 20))
        assertFalse(GazeAttentionEvaluator.isLowBatteryShutoff(batteryPercent = 21, isCharging = false, thresholdPercent = 20))
        assertFalse(GazeAttentionEvaluator.isLowBatteryShutoff(batteryPercent = 10, isCharging = true, thresholdPercent = 20))
        assertFalse(GazeAttentionEvaluator.isLowBatteryShutoff(batteryPercent = 5, isCharging = false, thresholdPercent = 0))
    }
}
