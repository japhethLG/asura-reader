package app.asura.reader.data.reader

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReaderLabsTest {

    // --- 1. Eye-Height Paced Auto-Scroll & Micro-Rewind ---

    @Test
    fun eyeHeightPacerExtractsVerticalGazeFromMediaPipeBlendshapes() {
        val lookingDown = EyeHeightPacer.extractVerticalGaze(
            mapOf(
                "eyeLookDownLeft" to 0.72f,
                "eyeLookDownRight" to 0.68f,
                "eyeLookUpLeft" to 0.05f,
                "eyeLookUpRight" to 0.05f,
            ),
        )
        assertEquals(0.65f, lookingDown, 0.001f)

        val lookingUp = EyeHeightPacer.extractVerticalGaze(
            mapOf(
                "eyeLookDownLeft" to 0.04f,
                "eyeLookDownRight" to 0.06f,
                "eyeLookUpLeft" to 0.62f,
                "eyeLookUpRight" to 0.58f,
            ),
        )
        assertEquals(-0.55f, lookingUp, 0.001f)

        assertEquals(0f, EyeHeightPacer.extractVerticalGaze(emptyMap()), 0.001f)
    }

    @Test
    fun eyeHeightPacerDeadzoneBrakesNearTopAndAcceleratesNearBottom() {
        // Deadzone returns exact 1.0x
        assertEquals(1.0f, EyeHeightPacer.mapSignalToMultiplier(0.0f, EyePacingStrength.Balanced), 0.001f)
        assertEquals(1.0f, EyeHeightPacer.mapSignalToMultiplier(0.05f, EyePacingStrength.Balanced), 0.001f)
        assertEquals(1.0f, EyeHeightPacer.mapSignalToMultiplier(-0.07f, EyePacingStrength.Balanced), 0.001f)

        // Looking near top slows down down to minMult
        val topSlow = EyeHeightPacer.mapSignalToMultiplier(-0.50f, EyePacingStrength.Balanced)
        assertEquals(EyePacingStrength.Balanced.minMult, topSlow, 0.001f)

        // Looking near bottom speeds up up to maxMult
        val bottomFast = EyeHeightPacer.mapSignalToMultiplier(0.50f, EyePacingStrength.Balanced)
        assertEquals(EyePacingStrength.Balanced.maxMult, bottomFast, 0.001f)

        // Strength presets span wider ranges from Gentle -> Balanced -> Responsive
        assertTrue(
            EyeHeightPacer.mapSignalToMultiplier(-0.5f, EyePacingStrength.Gentle) >
                EyeHeightPacer.mapSignalToMultiplier(-0.5f, EyePacingStrength.Responsive),
        )
        assertTrue(
            EyeHeightPacer.mapSignalToMultiplier(0.5f, EyePacingStrength.Responsive) >
                EyeHeightPacer.mapSignalToMultiplier(0.5f, EyePacingStrength.Gentle),
        )
    }

    @Test
    fun eyeHeightPacerAdaptsBaselineAndReactsToGlances() {
        val pacer = EyeHeightPacer()
        // First sample establishes user's neutral holding angle -> 1.0x
        assertEquals(1.0f, pacer.onSample(0.20f, EyePacingStrength.Balanced), 0.001f)
        assertEquals(1.0f, pacer.onSample(0.22f, EyePacingStrength.Balanced), 0.001f)

        // Glance toward top of screen (negative relative to 0.20 baseline) -> brakes below 1.0x
        var mult = 1.0f
        repeat(4) { mult = pacer.onSample(-0.25f, EyePacingStrength.Balanced) }
        assertTrue("Expected braking (< 0.85x), got $mult", mult < 0.85f)

        // Reset and glance toward bottom -> accelerates above 1.0x
        pacer.reset()
        assertEquals(1.0f, pacer.onSample(0.10f, EyePacingStrength.Balanced), 0.001f)
        repeat(4) { mult = pacer.onSample(0.55f, EyePacingStrength.Balanced) }
        assertTrue("Expected acceleration (> 1.15x), got $mult", mult > 1.15f)
    }

    @Test
    fun microRewindOnlyTriggersAfterSustainedAwayPause() {
        // Brief glance away (< 2.5s) -> 0 rewind
        assertEquals(0, EyeHeightPacer.microRewindPx(awayDurationMs = 1_200L, viewportHeightPx = 1920))
        assertEquals(0, EyeHeightPacer.microRewindPx(awayDurationMs = 2_499L, viewportHeightPx = 1920))

        // Sustained away (>= 2.5s) -> ~12% of viewport height
        val px = EyeHeightPacer.microRewindPx(awayDurationMs = 3_000L, viewportHeightPx = 2000)
        assertEquals(240, px)

        // Clamped within [48, 360]
        assertEquals(48, EyeHeightPacer.microRewindPx(awayDurationMs = 5_000L, viewportHeightPx = 200))
        assertEquals(360, EyeHeightPacer.microRewindPx(awayDurationMs = 5_000L, viewportHeightPx = 5000))
    }

    // --- 2. Sleep-Drift Protection ("Doze-Off Bookmark") ---

    @Test
    fun sleepDriftTriggersOnlyWhenDrowsyAndPhoneStillForFullTimeout() {
        val eval = SleepDriftEvaluator()
        eval.reset(currentScrollPx = 1200)

        val attentive = GazeTelemetry(
            status = GazeAttentionStatus.Attentive,
            facePresent = true,
            eyesClosed = false,
        )
        val drowsy = GazeTelemetry(
            status = GazeAttentionStatus.Away,
            facePresent = true,
            eyesClosed = true,
        )

        // Reading normally at px 2400 -> updates lastAttentiveScrollPx, never triggers
        assertNull(eval.onTick(attentive, phoneStillMs = 30_000L, currentScrollPx = 2400, timeoutSec = 20, nowMs = 1_000L))

        // Eyes close, but user is still shifting/holding phone (still < 2s) -> doesn't arm
        assertNull(eval.onTick(drowsy, phoneStillMs = 1_000L, currentScrollPx = 2550, timeoutSec = 20, nowMs = 2_000L))

        // Phone becomes still (>= 2s) and eyes stay closed -> arms at t=5_000L
        assertNull(eval.onTick(drowsy, phoneStillMs = 3_000L, currentScrollPx = 2700, timeoutSec = 20, nowMs = 5_000L))

        // 19s later -> still below 20s timeout
        assertNull(eval.onTick(drowsy, phoneStillMs = 22_000L, currentScrollPx = 3100, timeoutSec = 20, nowMs = 24_000L))

        // 20s drowsy AND >= 20s phone still -> triggers and returns pre-doze offset (2400), not drifted 3200
        val rewind = eval.onTick(drowsy, phoneStillMs = 23_000L, currentScrollPx = 3200, timeoutSec = 20, nowMs = 25_000L)
        assertNotNull(rewind)
        assertEquals(2400, rewind)

        // Already triggered -> does not fire twice until reset/user activity
        assertNull(eval.onTick(drowsy, phoneStillMs = 30_000L, currentScrollPx = 3200, timeoutSec = 20, nowMs = 30_000L))

        // Manual touch confirms user is awake and resets state
        eval.onUserActivity(currentScrollPx = 2400)
        assertNull(eval.onTick(drowsy, phoneStillMs = 5_000L, currentScrollPx = 2450, timeoutSec = 20, nowMs = 35_000L))
    }

    @Test
    fun sleepDriftResetsIfUserWakesUpBeforeTimeout() {
        val eval = SleepDriftEvaluator()
        eval.reset(500)
        val awake = GazeTelemetry(GazeAttentionStatus.Attentive, facePresent = true, eyesClosed = false)
        val away = GazeTelemetry(GazeAttentionStatus.Away, facePresent = false, eyesClosed = false)

        assertNull(eval.onTick(away, phoneStillMs = 5_000L, currentScrollPx = 600, timeoutSec = 15, nowMs = 10_000L))
        assertNull(eval.onTick(away, phoneStillMs = 15_000L, currentScrollPx = 700, timeoutSec = 15, nowMs = 20_000L))
        // User looks back at t=22_000L -> cancels timer
        assertNull(eval.onTick(awake, phoneStillMs = 17_000L, currentScrollPx = 800, timeoutSec = 15, nowMs = 22_000L))
        // Away again for only 5s -> must NOT trigger
        assertNull(eval.onTick(away, phoneStillMs = 22_000L, currentScrollPx = 850, timeoutSec = 15, nowMs = 27_000L))
    }

    // --- 3. Panel Ambilight ---

    @Test
    fun panelAmbilightIgnoresWhiteBlackGrayAndExtractsChromaticAccent() {
        // Pure white speech bubbles + black gutters + gray borders -> neutral (0)
        val monochrome = IntArray(40) { i ->
            when (i % 3) {
                0 -> 0xFFFFFFFF.toInt()
                1 -> 0xFF080808.toInt()
                else -> 0xFF888888.toInt()
            }
        }
        assertEquals(0, PanelAmbilightMath.extractDominantAccentArgb(monochrome))

        // White speech bubbles mixed with vivid crimson aura -> extracts red-dominant accent
        val crimsonScene = IntArray(60) { i ->
            if (i % 3 == 0) 0xFFD92638.toInt() else 0xFFFFFFFF.toInt()
        }
        val accent = PanelAmbilightMath.extractDominantAccentArgb(crimsonScene)
        assertTrue("Expected non-zero chromatic accent", accent != 0)
        val r = (accent ushr 16) and 0xFF
        val g = (accent ushr 8) and 0xFF
        val b = accent and 0xFF
        assertTrue("Expected red-dominant accent, got rgb($r,$g,$b)", r > g + 80 && r > b + 80)
    }

    @Test
    fun panelAmbilightBlendsFocusWindowSlicesAndFallsBackToNeutral() {
        assertEquals(PanelAmbilightMath.NEUTRAL_DARK_ARGB, PanelAmbilightMath.evaluateFocusColor(emptyList()))

        // Upper half blue (System window), lower half crimson -> inspecting upper half yields blue
        val bands = IntArray(16) { i ->
            if (i < 8) 0xFF2080FF.toInt() else 0xFFFF2040.toInt()
        }
        val topFocus = PanelAmbilightMath.evaluateFocusColor(
            listOf(AmbilightSlice(bands, startFrac = 0.0f, endFrac = 0.5f, overlapPx = 600f)),
        )
        val topB = topFocus and 0xFF
        val topR = (topFocus ushr 16) and 0xFF
        assertTrue("Expected blue-dominant top focus, got r=$topR b=$topB", topB > topR + 100)

        val bottomFocus = PanelAmbilightMath.evaluateFocusColor(
            listOf(AmbilightSlice(bands, startFrac = 0.5f, endFrac = 1.0f, overlapPx = 600f)),
        )
        val botB = bottomFocus and 0xFF
        val botR = (bottomFocus ushr 16) and 0xFF
        assertTrue("Expected red-dominant bottom focus, got r=$botR b=$botB", botR > botB + 100)
    }
}
