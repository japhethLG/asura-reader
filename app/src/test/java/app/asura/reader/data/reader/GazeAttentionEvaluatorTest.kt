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

    @Test
    fun mediaPipeEyeGazeGlancePausesEvenWithStillHead() {
        val eval = GazeAttentionEvaluator()
        val cfg = SmartScrollConfig(
            gazePauseEnabled = true,
            gazeEngine = GazeEngine.MediaPipe,
            gazeAwayDelayMs = 600,
            gazeEyeThreshold = 0.55f,
        )

        // Head completely still (yaw=0, pitch=0), eyes centered -> Attentive
        val centered = MediaPipeGazeMath.computeEyeGazeOffCenter(
            mapOf("eyeLookOutLeft" to 0.1f, "eyeLookInRight" to 0.1f),
        )
        assertEquals(
            GazeAttentionStatus.Attentive,
            eval.onSample(GazeFrameSample(facePresent = true, eyeGazeOffCenter = centered, nowMs = 100L), cfg),
        )

        // Pure eyeball glance left (both eyes ~0.75) with head still -> triggers Away after delay
        val glancingLeft = MediaPipeGazeMath.computeEyeGazeOffCenter(
            mapOf("eyeLookOutLeft" to 0.78f, "eyeLookInRight" to 0.72f),
        )
        assertTrue("Expected off-center score > 0.7, got $glancingLeft", glancingLeft > 0.70f)
        assertEquals(
            GazeAttentionStatus.Attentive,
            eval.onSample(GazeFrameSample(facePresent = true, eyeGazeOffCenter = glancingLeft, nowMs = 500L), cfg),
        )
        assertEquals(
            GazeAttentionStatus.Away,
            eval.onSample(GazeFrameSample(facePresent = true, eyeGazeOffCenter = glancingLeft, nowMs = 1_150L), cfg),
        )

        // Looking slightly downward at bottom of phone (0.50) stays discounted below 0.55 -> Attentive
        val readingBottom = MediaPipeGazeMath.computeEyeGazeOffCenter(
            mapOf("eyeLookDownLeft" to 0.50f, "eyeLookDownRight" to 0.50f),
        )
        assertTrue("Expected downward reading score < 0.45, got $readingBottom", readingBottom < 0.45f)
        assertEquals(
            GazeAttentionStatus.Attentive,
            eval.onSample(GazeFrameSample(facePresent = true, eyeGazeOffCenter = readingBottom, nowMs = 1_400L), cfg),
        )
    }

    @Test
    fun mediaPipeMatrixExtractsYawAndPitchAndBlinkProbabilities() {
        val sin30 = 0.5f
        val cos30 = 0.8660254f
        // Column-major Ry(30 deg) with z translation at index 14
        val colMajorYaw30 = floatArrayOf(
            cos30, 0f, -sin30, 0f,
            0f, 1f, 0f, 0f,
            sin30, 0f, cos30, 0f,
            0f, 0f, -40f, 1f,
        )
        val (yawCol, pitchCol) = MediaPipeGazeMath.extractYawPitchDeg(colMajorYaw30)
        assertEquals(30f, yawCol, 0.5f)
        assertEquals(0f, pitchCol, 0.5f)

        // Row-major Rx(20 deg) with z translation at index 11
        val sin20 = 0.3420201f
        val cos20 = 0.9396926f
        val rowMajorPitch20 = floatArrayOf(
            1f, 0f, 0f, 0f,
            0f, cos20, -sin20, 0f,
            0f, sin20, cos20, -40f,
            0f, 0f, 0f, 1f,
        )
        val (yawRow, pitchRow) = MediaPipeGazeMath.extractYawPitchDeg(rowMajorPitch20)
        assertEquals(0f, yawRow, 0.5f)
        assertEquals(20f, pitchRow, 0.5f)

        val (leftOpen, rightOpen) = MediaPipeGazeMath.extractEyeOpenProbabilities(
            mapOf("eyeBlinkLeft" to 0.85f, "eyeBlinkRight" to 0.10f),
        )
        assertEquals(0.15f, leftOpen!!, 0.01f)
        assertEquals(0.90f, rightOpen!!, 0.01f)
    }
}
