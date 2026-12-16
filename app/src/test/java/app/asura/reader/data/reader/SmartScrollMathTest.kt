package app.asura.reader.data.reader

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SmartScrollMathTest {

    @Test
    fun countReadableStatsIgnoresPunctuationAndCountsWordsAndAlnumChars() {
        assertEquals(0 to 0, SmartScrollMath.countReadableStats(""))
        assertEquals(0 to 0, SmartScrollMath.countReadableStats("... ?! — !!"))
        assertEquals(3 to 11, SmartScrollMath.countReadableStats("Don't stop now!"))
        assertEquals(3 to 12, SmartScrollMath.countReadableStats("Wait... 3rd floor?!"))
    }

    @Test
    fun effectiveWordWeightDiscountsGiantAndVerticalSfxAndSmudges() {
        // Normal English dialogue line (24px tall on 900px strip)
        val dialogue = OcrLine(top = 100, bottom = 124, width = 260, height = 24, wordCount = 5, alnumChars = 25)
        val dialogueWeight = SmartScrollMath.effectiveWordWeight(dialogue, bitmapWidthPx = 900)
        assertEquals(5.0f, dialogueWeight, 0.01f)

        // Giant single-word SFX ("BOOM!", 100px tall on 900px strip -> 11.1% >= 8.5%)
        val giantSfx = OcrLine(top = 200, bottom = 300, width = 240, height = 100, wordCount = 1, alnumChars = 4)
        val sfxWeight = SmartScrollMath.effectiveWordWeight(giantSfx, bitmapWidthPx = 900)
        assertTrue("Expected giant SFX weight < 0.5f, got $sfxWeight", sfxWeight < 0.5f)

        // Vertical single-word SFX (width 20, height 80 -> height > width * 2)
        val verticalSfx = OcrLine(top = 300, bottom = 380, width = 20, height = 80, wordCount = 1, alnumChars = 4)
        val vertWeight = SmartScrollMath.effectiveWordWeight(verticalSfx, bitmapWidthPx = 900)
        assertTrue("Expected vertical SFX weight < 0.5f, got $vertWeight", vertWeight < 0.5f)

        // Tiny 1-char OCR smudge (height < 8)
        val smudge = OcrLine(top = 10, bottom = 16, width = 6, height = 6, wordCount = 1, alnumChars = 1)
        assertEquals(0f, SmartScrollMath.effectiveWordWeight(smudge, bitmapWidthPx = 900), 0.001f)
    }

    @Test
    fun buildProfileDistributesWordsAcrossBandsAndClearsEmptyFlag() {
        val rawEmpty = BooleanArray(SmartScrollMath.BANDS) { true }
        // Line spans 25%..37.5% of a 2048px tile -> bands 8..11 on 32 bands (64px per band)
        val line = OcrLine(top = 512, bottom = 768, width = 240, height = 24, wordCount = 6, alnumChars = 30)
        val profile = SmartScrollMath.buildProfile(
            bitmapWidth = 900,
            bitmapHeight = 2048,
            lines = listOf(line),
            rawEmptyBands = rawEmpty,
        )
        assertEquals(6.0f, profile.totalWords, 0.01f)
        for (b in 8..11) {
            assertEquals(1.5f, profile.bandWords[b], 0.01f)
            assertFalse(profile.bandEmpty[b])
        }
        assertTrue(profile.bandEmpty[0])
        assertTrue(profile.bandEmpty[SmartScrollMath.BANDS - 1])
    }

    @Test
    fun evaluateFocusWindowMatchesExpectedZonesAndMultipliers() {
        val focusH = 1200f

        // 1. Pure empty gutter -> Skip (2.75x)
        val emptyProfile = TileReadingProfile(
            bandWords = FloatArray(16) { 0f },
            bandEmpty = BooleanArray(16) { true },
        )
        val emptyRes = SmartScrollMath.evaluateFocusWindow(
            listOf(FocusSlice(emptyProfile, 0f, 1f, focusH)),
            focusH,
        )
        assertNotNull(emptyRes)
        assertEquals(ScrollPaceZone.Skip, emptyRes!!.zone)
        assertEquals(SmartScrollMath.SKIP_MULTIPLIER, emptyRes.multiplier, 0.01f)

        // 2. Art-only panel -> Art (1.35x)
        val artProfile = TileReadingProfile(
            bandWords = FloatArray(16) { 0f },
            bandEmpty = BooleanArray(16) { false },
        )
        val artRes = SmartScrollMath.evaluateFocusWindow(
            listOf(FocusSlice(artProfile, 0f, 1f, focusH)),
            focusH,
        )
        assertNotNull(artRes)
        assertEquals(ScrollPaceZone.Art, artRes!!.zone)
        assertEquals(SmartScrollMath.ART_MULTIPLIER, artRes.multiplier, 0.01f)

        // 3. Light dialogue (~5 words) -> Light (between lightMultiplier and midpoint)
        val lightWords = FloatArray(16) { 5f / 16f }
        val lightProfile = TileReadingProfile(lightWords, BooleanArray(16) { false })
        val lightRes = SmartScrollMath.evaluateFocusWindow(
            listOf(FocusSlice(lightProfile, 0f, 1f, focusH)),
            focusH,
        )
        assertNotNull(lightRes)
        assertEquals(ScrollPaceZone.Light, lightRes!!.zone)
        assertTrue("Expected Light multiplier in 0.70..0.90, got ${lightRes.multiplier}", lightRes.multiplier in 0.70f..0.90f)

        // 4. Dense dialogue (~25 words) -> Read (< 0.65x)
        val denseWords = FloatArray(16) { 25f / 16f }
        val denseProfile = TileReadingProfile(denseWords, BooleanArray(16) { false })
        val denseRes = SmartScrollMath.evaluateFocusWindow(
            listOf(FocusSlice(denseProfile, 0f, 1f, focusH)),
            focusH,
        )
        assertNotNull(denseRes)
        assertEquals(ScrollPaceZone.Read, denseRes!!.zone)
        assertTrue("Expected Read multiplier < 0.65, got ${denseRes.multiplier}", denseRes.multiplier < 0.65f)

        // 5. Wall of text (100 words) -> reaches default readMultiplier (0.35x)
        val wallProfile = TileReadingProfile(FloatArray(16) { 100f / 16f }, BooleanArray(16) { false })
        val wallRes = SmartScrollMath.evaluateFocusWindow(
            listOf(FocusSlice(wallProfile, 0f, 1f, focusH)),
            focusH,
        )
        assertNotNull(wallRes)
        assertEquals(ScrollPaceZone.Read, wallRes!!.zone)
        assertEquals(SmartScrollConfig().readMultiplier, wallRes.multiplier, 0.001f)

        // 6. Insufficient analyzed overlap (< 25%) -> null (neutral fallback)
        val partialRes = SmartScrollMath.evaluateFocusWindow(
            listOf(FocusSlice(emptyProfile, 0f, 0.2f, focusH * 0.20f)),
            focusH,
        )
        assertNull(partialRes)
    }

    @Test
    fun smoothMultiplierBrakesFasterThanItAccelerates() {
        assertEquals(1.0f, SmartScrollMath.smoothMultiplier(1.0f, 0.4f, 0f), 0.001f)

        val dt = 0.2f
        val slowed = SmartScrollMath.smoothMultiplier(current = 1.0f, target = 0.4f, dtSec = dt)
        val spedUp = SmartScrollMath.smoothMultiplier(current = 1.0f, target = 1.6f, dtSec = dt)
        val brakeDelta = 1.0f - slowed
        val accelDelta = spedUp - 1.0f
        assertTrue("Expected braking ($brakeDelta) > acceleration ($accelDelta)", brakeDelta > accelDelta)
        assertTrue(slowed in 0.4f..1.0f)
        assertTrue(spedUp in 1.0f..1.6f)
    }

    @Test
    fun pagedDwellMsScalesWithWordsAndSpeedAndClamps() {
        val artMs = SmartScrollMath.pagedDwellMs(totalWords = 0f, speed = 1.0f)
        val denseMs = SmartScrollMath.pagedDwellMs(totalWords = 30f, speed = 1.0f)
        val fastMs = SmartScrollMath.pagedDwellMs(totalWords = 30f, speed = 2.0f)
        assertTrue("Expected dense ($denseMs) > art ($artMs)", denseMs > artMs)
        assertTrue("Expected faster speed ($fastMs) < 1x ($denseMs)", fastMs < denseMs)

        // Clamps
        assertEquals(1_200L, SmartScrollMath.pagedDwellMs(totalWords = 0f, speed = 3.0f))
        assertEquals(18_000L, SmartScrollMath.pagedDwellMs(totalWords = 200f, speed = 0.4f))
    }

    @Test
    fun customSmartScrollConfigControlsStateMultipliersEasingSfxAndClamping() {
        val focusH = 1200f
        val custom = SmartScrollConfig(
            skipMultiplier = 3.5f,
            artMultiplier = 1.8f,
            lightMultiplier = 1.1f,
            readMultiplier = 0.20f,
            discountSfx = false,
            transition = SmartTransitionPace.Snappy,
        )

        val emptyProfile = TileReadingProfile(FloatArray(16) { 0f }, BooleanArray(16) { true })
        val skipRes = SmartScrollMath.evaluateFocusWindow(listOf(FocusSlice(emptyProfile, 0f, 1f, focusH)), focusH, custom)!!
        assertEquals(3.5f, skipRes.multiplier, 0.001f)

        val artProfile = TileReadingProfile(FloatArray(16) { 0f }, BooleanArray(16) { false })
        val artRes = SmartScrollMath.evaluateFocusWindow(listOf(FocusSlice(artProfile, 0f, 1f, focusH)), focusH, custom)!!
        assertEquals(1.8f, artRes.multiplier, 0.001f)

        val wallProfile = TileReadingProfile(FloatArray(16) { 50f / 16f }, BooleanArray(16) { false })
        val readRes = SmartScrollMath.evaluateFocusWindow(listOf(FocusSlice(wallProfile, 0f, 1f, focusH)), focusH, custom)!!
        assertEquals(0.20f, readRes.multiplier, 0.001f)

        // Paged dwell reflects lower readMultiplier (longer dwell on dense text)
        val defaultReadDwell = SmartScrollMath.pagedDwellMs(totalWords = 80f, speed = 1.0f, SmartScrollConfig())
        val customReadDwell = SmartScrollMath.pagedDwellMs(totalWords = 80f, speed = 1.0f, custom)
        assertTrue("Expected custom slower read dwell ($customReadDwell) > default ($defaultReadDwell)", customReadDwell > defaultReadDwell)

        // SFX toggle uses bandRawWords when discountSfx = false
        val giantSfx = OcrLine(top = 400, bottom = 520, width = 280, height = 120, wordCount = 2, alnumChars = 10)
        val sfxProfile = SmartScrollMath.buildProfile(900, 2000, listOf(giantSfx), BooleanArray(16) { false })
        assertTrue(sfxProfile.totalWords(discountSfx = false) > sfxProfile.totalWords(discountSfx = true) * 3f)

        // Snappy brakes faster than Balanced, which brakes faster than Gentle
        val snappy = SmartScrollMath.smoothMultiplier(1.0f, 0.35f, 0.15f, SmartTransitionPace.Snappy)
        val balanced = SmartScrollMath.smoothMultiplier(1.0f, 0.35f, 0.15f, SmartTransitionPace.Balanced)
        val gentle = SmartScrollMath.smoothMultiplier(1.0f, 0.35f, 0.15f, SmartTransitionPace.Gentle)
        assertTrue("Expected snappy ($snappy) < balanced ($balanced) < gentle ($gentle)", snappy < balanced && balanced < gentle)

        // Coercion clamps out-of-range settings safely
        val clamped = SmartScrollConfig(
            skipMultiplier = 99f,
            artMultiplier = -1f,
            lightMultiplier = 0.01f,
            readMultiplier = 5f,
            focusTopInset = 0.45f,
            focusBottomInset = 0.45f,
            gazeAwayDelayMs = 100,
            gazeAngleThresholdDeg = 80,
            gazeLowBatteryPercent = 90,
        ).coerced()
        assertEquals(4.0f, clamped.skipMultiplier, 0.001f)
        assertEquals(0.5f, clamped.artMultiplier, 0.001f)
        assertEquals(0.4f, clamped.lightMultiplier, 0.001f)
        assertEquals(1.0f, clamped.readMultiplier, 0.001f)
        assertTrue("Focus zone should preserve >= 20% active band", clamped.focusTopInset + clamped.focusBottomInset <= 0.801f)
        assertEquals(400, clamped.gazeAwayDelayMs)
        assertEquals(40, clamped.gazeAngleThresholdDeg)
        assertEquals(50, clamped.gazeLowBatteryPercent)
    }

    @Test
    fun shrunkFocusZoneSkipsBlankAroundLightBubble() {
        // Single 4-word Light bubble occupying only bands 24..25 (~75%..81% down a blank tile)
        val words = FloatArray(SmartScrollMath.BANDS) { 0f }
        val empty = BooleanArray(SmartScrollMath.BANDS) { true }
        words[24] = 2f
        words[25] = 2f
        empty[24] = false
        empty[25] = false
        val profile = TileReadingProfile(words, empty)

        // Wide default window (15%..80%) sees the bubble near the bottom -> Light
        val wideCfg = SmartScrollConfig(focusTopInset = 0.15f, focusBottomInset = 0.20f)
        val wideRes = SmartScrollMath.evaluateFocusWindow(
            listOf(FocusSlice(profile, wideCfg.focusTopInset, wideCfg.focusBottomFraction, 1000f)),
            1000f,
            wideCfg,
        )!!
        assertEquals(ScrollPaceZone.Light, wideRes.zone)

        // Shrunk borders (30% top, 35% bottom -> 30%..65%) ignores the bottom bubble -> Skip!
        val tightCfg = SmartScrollConfig(focusTopInset = 0.30f, focusBottomInset = 0.35f)
        val beforeRes = SmartScrollMath.evaluateFocusWindow(
            listOf(FocusSlice(profile, tightCfg.focusTopInset, tightCfg.focusBottomFraction, 600f)),
            600f,
            tightCfg,
        )!!
        assertEquals(ScrollPaceZone.Skip, beforeRes.zone)
        assertEquals(tightCfg.skipMultiplier, beforeRes.multiplier, 0.01f)
    }
}
