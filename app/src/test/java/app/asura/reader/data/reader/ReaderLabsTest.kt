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
        // Deadzone (<= 0.035) returns exact 1.0x
        assertEquals(1.0f, EyeHeightPacer.mapSignalToMultiplier(0.0f, EyePacingStrength.Balanced), 0.001f)
        assertEquals(1.0f, EyeHeightPacer.mapSignalToMultiplier(0.03f, EyePacingStrength.Balanced), 0.001f)
        assertEquals(1.0f, EyeHeightPacer.mapSignalToMultiplier(-0.03f, EyePacingStrength.Balanced), 0.001f)

        // Realistic on-screen upper-third glance (-0.09) brakes noticeably without looking off-screen
        val upperThird = EyeHeightPacer.mapSignalToMultiplier(-0.09f, EyePacingStrength.Balanced)
        assertTrue("Expected noticeable braking at -0.09, got $upperThird", upperThird < 0.80f && upperThird > 0.55f)

        // Realistic on-screen lower-third glance (+0.11) accelerates noticeably without looking off-screen
        val lowerThird = EyeHeightPacer.mapSignalToMultiplier(0.11f, EyePacingStrength.Balanced)
        assertTrue("Expected noticeable acceleration at +0.11, got $lowerThird", lowerThird > 1.20f && lowerThird < 1.45f)

        // Looking near top edge (-0.14) hits minMult; bottom edge (+0.18) hits maxMult
        assertEquals(
            EyePacingStrength.Balanced.minMult,
            EyeHeightPacer.mapSignalToMultiplier(-0.14f, EyePacingStrength.Balanced),
            0.001f,
        )
        assertEquals(
            EyePacingStrength.Balanced.maxMult,
            EyeHeightPacer.mapSignalToMultiplier(0.18f, EyePacingStrength.Balanced),
            0.001f,
        )

        // Higher sensitivity amplifies smaller on-screen deflections
        val normalSens = EyeHeightPacer.mapSignalToMultiplier(0.08f, EyePacingStrength.Balanced, sensitivity = 1.0f)
        val highSens = EyeHeightPacer.mapSignalToMultiplier(0.08f, EyePacingStrength.Balanced, sensitivity = 1.8f)
        assertTrue("Expected higher sensitivity to accelerate more: $highSens vs $normalSens", highSens > normalSens + 0.15f)

        // Strength presets span wider ranges from Gentle -> Balanced -> Responsive
        assertTrue(
            EyeHeightPacer.mapSignalToMultiplier(-0.20f, EyePacingStrength.Gentle) >
                EyeHeightPacer.mapSignalToMultiplier(-0.20f, EyePacingStrength.Responsive),
        )
        assertTrue(
            EyeHeightPacer.mapSignalToMultiplier(0.20f, EyePacingStrength.Responsive) >
                EyeHeightPacer.mapSignalToMultiplier(0.20f, EyePacingStrength.Gentle),
        )
    }

    @Test
    fun eyeHeightPacerAdaptsBaselineAndSustainsIntentionalGlances() {
        val pacer = EyeHeightPacer()
        // First sample establishes user's neutral holding angle -> 1.0x
        assertEquals(1.0f, pacer.onSample(0.20f, EyePacingStrength.Balanced), 0.001f)
        assertEquals(1.0f, pacer.onSample(0.21f, EyePacingStrength.Balanced), 0.001f)

        // Small realistic on-screen glance toward top of screen (-0.12 from baseline) -> brakes smoothly
        var mult = 1.0f
        repeat(4) { mult = pacer.onSample(0.08f, EyePacingStrength.Balanced) }
        assertTrue("Expected braking (< 0.70x), got $mult", mult < 0.70f)

        // Sustained gaze near bottom (+0.15 from baseline) for 25 frames (~10s) must NOT get erased by baseline drift
        pacer.reset()
        assertEquals(1.0f, pacer.onSample(0.10f, EyePacingStrength.Balanced), 0.001f)
        repeat(25) { mult = pacer.onSample(0.25f, EyePacingStrength.Balanced) }
        assertTrue("Expected sustained acceleration (> 1.35x) after 25 frames, got $mult", mult > 1.35f)
    }

    @Test
    fun eyeHeightPacerIrisGeometryIsRotationInvariantAndFusesWithBlendshapes() {
        // Upright face: forehead (100, 50), chin (100, 250) -> down axis is (0, +1)
        // Eyes width = 40px, iris shifted 4px downward -> raw offset +0.10, scaled *3.0 = +0.30
        val uprightDown = EyeHeightPacer.extractIrisVerticalOffset(
            forehead = 100f to 50f,
            chin = 100f to 250f,
            leftOuter = 60f to 120f,
            leftInner = 100f to 120f,
            leftIris = 80f to 124f,
            rightOuter = 140f to 120f,
            rightInner = 100f to 120f,
            rightIris = 120f to 124f,
        )
        assertNotNull(uprightDown)
        assertEquals(0.30f, uprightDown!!, 0.01f)

        // Same face rotated 90 deg clockwise: (x, y) -> (-y, x)
        fun rot90(p: Pair<Float, Float>): Pair<Float, Float> = -p.second to p.first
        val rotatedDown = EyeHeightPacer.extractIrisVerticalOffset(
            forehead = rot90(100f to 50f),
            chin = rot90(100f to 250f),
            leftOuter = rot90(60f to 120f),
            leftInner = rot90(100f to 120f),
            leftIris = rot90(80f to 124f),
            rightOuter = rot90(140f to 120f),
            rightInner = rot90(100f to 120f),
            rightIris = rot90(120f to 124f),
        )
        assertNotNull(rotatedDown)
        assertEquals(uprightDown, rotatedDown!!, 0.005f)

        // Fusion combines 60% blendshape + 40% iris offset
        val fused = EyeHeightPacer.fuseVerticalGaze(
            blendshapes = mapOf("eyeLookDownLeft" to 0.20f, "eyeLookDownRight" to 0.20f),
            irisVerticalOffset = 0.30f,
        )
        assertEquals(0.24f, fused, 0.005f)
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

    // --- 4. Feature Showcase Policy (New Users vs. Existing Upgraders) ---

    @Test
    fun featureShowcasePolicyDistinguishesNewUsersFromUpgraders() {
        val cur = app.asura.reader.ui.common.FeatureShowcasePolicy.CURRENT_VERSION

        // Brand-new install (no local data, never seen showcase) -> auto-open tour, no redundant Home banner
        assertTrue(app.asura.reader.ui.common.FeatureShowcasePolicy.shouldAutoOpenTour(0, hasExistingUserData = false))
        assertTrue(!app.asura.reader.ui.common.FeatureShowcasePolicy.shouldShowHomeBanner(0, 0, hasExistingUserData = false))

        // Existing user upgrading (has local data, never seen showcase) -> NO startup popup, YES Home banner
        assertTrue(!app.asura.reader.ui.common.FeatureShowcasePolicy.shouldAutoOpenTour(0, hasExistingUserData = true))
        assertTrue(app.asura.reader.ui.common.FeatureShowcasePolicy.shouldShowHomeBanner(0, 0, hasExistingUserData = true))
        assertTrue(app.asura.reader.ui.common.FeatureShowcasePolicy.hasUnseenFeatures(0))

        // Dismissing Home banner hides it without marking full tour seen (NEW badge stays in Settings)
        assertTrue(!app.asura.reader.ui.common.FeatureShowcasePolicy.shouldShowHomeBanner(0, cur, hasExistingUserData = true))
        assertTrue(app.asura.reader.ui.common.FeatureShowcasePolicy.hasUnseenFeatures(0))

        // Viewing showcase clears both banner and NEW badge
        assertTrue(!app.asura.reader.ui.common.FeatureShowcasePolicy.shouldShowHomeBanner(cur, 0, hasExistingUserData = true))
        assertTrue(!app.asura.reader.ui.common.FeatureShowcasePolicy.hasUnseenFeatures(cur))

        // Active feature count reflects live settings
        val (baseActive, total) = app.asura.reader.ui.common.FeatureShowcasePolicy.activeFeatureCount(
            reader = app.asura.reader.data.local.ReaderSettings(
                smartAutoScroll = true,
                panelAmbilight = AmbilightIntensity.Medium,
            ),
            app = app.asura.reader.data.local.AppSettings(
                checkNewChapters = true,
                autoDownloadEnabled = true,
            ),
            signedIn = true,
        )
        assertEquals(8, total)
        assertEquals(4, baseActive)
    }

    @Test
    fun readerAutoScrollSessionPersistsAcrossChaptersOfSameSeriesOnlyOnce() {
        app.asura.reader.ui.reader.ReaderAutoScrollSession.clear()
        assertTrue(!app.asura.reader.ui.reader.ReaderAutoScrollSession.consumeForSeries(42L))

        // Arming for series 42 carries over to the next chapter of series 42 and is consumed once
        app.asura.reader.ui.reader.ReaderAutoScrollSession.armForNextChapter(42L)
        assertTrue(app.asura.reader.ui.reader.ReaderAutoScrollSession.consumeForSeries(42L))
        assertTrue(!app.asura.reader.ui.reader.ReaderAutoScrollSession.consumeForSeries(42L))

        // Arming for series 42 must NOT leak into a different series 99
        app.asura.reader.ui.reader.ReaderAutoScrollSession.armForNextChapter(42L)
        assertTrue(!app.asura.reader.ui.reader.ReaderAutoScrollSession.consumeForSeries(99L))
        assertTrue(!app.asura.reader.ui.reader.ReaderAutoScrollSession.consumeForSeries(42L))

        // Clearing cancels handoff
        app.asura.reader.ui.reader.ReaderAutoScrollSession.armForNextChapter(42L)
        app.asura.reader.ui.reader.ReaderAutoScrollSession.clear()
        assertTrue(!app.asura.reader.ui.reader.ReaderAutoScrollSession.consumeForSeries(42L))
    }
}
