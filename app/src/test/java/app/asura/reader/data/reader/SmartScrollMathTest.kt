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
        // Line spans bands 4 and 5 cleanly (512..768 on a 2048px tile, 128px per band)
        val line = OcrLine(top = 512, bottom = 768, width = 240, height = 24, wordCount = 6, alnumChars = 30)
        val profile = SmartScrollMath.buildProfile(
            bitmapWidth = 900,
            bitmapHeight = 2048,
            lines = listOf(line),
            rawEmptyBands = rawEmpty,
        )
        assertEquals(6.0f, profile.totalWords, 0.01f)
        assertEquals(3.0f, profile.bandWords[4], 0.01f)
        assertEquals(3.0f, profile.bandWords[5], 0.01f)
        assertFalse(profile.bandEmpty[4])
        assertFalse(profile.bandEmpty[5])
        assertTrue(profile.bandEmpty[0])
        assertTrue(profile.bandEmpty[15])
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
        ).coerced()
        assertEquals(4.0f, clamped.skipMultiplier, 0.001f)
        assertEquals(0.5f, clamped.artMultiplier, 0.001f)
        assertEquals(0.4f, clamped.lightMultiplier, 0.001f)
        assertEquals(1.0f, clamped.readMultiplier, 0.001f)
    }
}
