package app.asura.reader.data.local

import android.content.Context
import app.asura.reader.data.reader.AmbilightIntensity
import app.asura.reader.data.reader.EyePacingStrength
import app.asura.reader.data.reader.GazeEngine
import app.asura.reader.data.reader.GazeScanRate
import app.asura.reader.data.reader.SmartScrollConfig
import app.asura.reader.data.reader.SmartTransitionPace
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.roundToInt

enum class ReadingWidth(val label: String, val fraction: Float) {
    Full("Full", 1f),
    Compact("90%", 0.9f),
    Narrow("80%", 0.8f),
}

enum class ReadingMode(val label: String) {
    Vertical("Webtoon"),
    PagedLtr("Paged LTR"),
    PagedRtl("Manga RTL"),
}

enum class ColorFilterMode(val label: String) {
    None("Off"),
    Warm("Warm"),
    Sepia("Sepia"),
    DarkTint("Night"),
}

data class ReaderSettings(
    val width: ReadingWidth = ReadingWidth.Full,
    val pageGapDp: Int = 0,
    val tapZones: Boolean = false,
    val volumeKeyScroll: Boolean = true,
    val keepScreenOn: Boolean = true,
    val dimmer: Float = 0f,
    val showProgressBar: Boolean = true,
    val readingMode: ReadingMode = ReadingMode.Vertical,
    val autoScrollSpeed: Float = 1.0f,
    val smartAutoScroll: Boolean = true,
    val smartScroll: SmartScrollConfig = SmartScrollConfig(),
    val autoNextChapter: Boolean = false,
    val preloadNextChapter: Boolean = true,
    val brightness: Float = -1f, // -1f = system default, 0.05f..1.0f = custom
    val colorFilter: ColorFilterMode = ColorFilterMode.None,
    val panelAmbilight: AmbilightIntensity = AmbilightIntensity.Off,
    val cropMargins: Boolean = false,
    val showPercentBadge: Boolean = true,
)

class ReaderPrefs(context: Context) {

    private val prefs = context.getSharedPreferences("reader_prefs", Context.MODE_PRIVATE)
    private val _settings = MutableStateFlow(read())
    val settings: StateFlow<ReaderSettings> = _settings.asStateFlow()

    val current: ReaderSettings get() = _settings.value

    private fun read(): ReaderSettings {
        val widthName = prefs.getString(KEY_WIDTH, ReadingWidth.Full.name)
        val width = ReadingWidth.entries.firstOrNull { it.name == widthName } ?: ReadingWidth.Full
        val modeName = prefs.getString(KEY_READING_MODE, ReadingMode.Vertical.name)
        val mode = ReadingMode.entries.firstOrNull { it.name == modeName } ?: ReadingMode.Vertical
        val filterName = prefs.getString(KEY_COLOR_FILTER, ColorFilterMode.None.name)
        val filter = ColorFilterMode.entries.firstOrNull { it.name == filterName } ?: ColorFilterMode.None
        val transitionName = prefs.getString(KEY_SMART_TRANSITION, SmartTransitionPace.Balanced.name)
        val transition = SmartTransitionPace.entries.firstOrNull { it.name == transitionName }
            ?: SmartTransitionPace.Balanced
        val scanRateName = prefs.getString(KEY_GAZE_SCAN_RATE, GazeScanRate.Balanced.name)
        val scanRate = GazeScanRate.entries.firstOrNull { it.name == scanRateName }
            ?: GazeScanRate.Balanced
        val gazeEngineName = prefs.getString(KEY_GAZE_ENGINE, GazeEngine.MlKit.name)
        val gazeEngine = GazeEngine.entries.firstOrNull { it.name == gazeEngineName }
            ?: GazeEngine.MlKit
        val eyeStrengthName = prefs.getString(KEY_EYE_PACING_STRENGTH, EyePacingStrength.Balanced.name)
        val eyeStrength = EyePacingStrength.entries.firstOrNull { it.name == eyeStrengthName }
            ?: EyePacingStrength.Balanced
        val ambilightName = prefs.getString(KEY_PANEL_AMBILIGHT, AmbilightIntensity.Off.name)
        val ambilight = AmbilightIntensity.entries.firstOrNull { it.name == ambilightName }
            ?: AmbilightIntensity.Off
        val smartScroll = SmartScrollConfig(
            skipMultiplier = prefs.getFloat(KEY_SMART_SKIP_MULT, 2.75f),
            artMultiplier = prefs.getFloat(KEY_SMART_ART_MULT, 1.35f),
            lightMultiplier = prefs.getFloat(KEY_SMART_LIGHT_MULT, 0.90f),
            readMultiplier = prefs.getFloat(KEY_SMART_READ_MULT, 0.35f),
            focusTopInset = prefs.getFloat(KEY_SMART_FOCUS_TOP, 0.15f),
            focusBottomInset = prefs.getFloat(KEY_SMART_FOCUS_BOTTOM, 0.20f),
            showFocusGuide = prefs.getBoolean(KEY_SMART_SHOW_GUIDE, false),
            discountSfx = prefs.getBoolean(KEY_SMART_DISCOUNT_SFX, true),
            holdToPause = prefs.getBoolean(KEY_SMART_HOLD_PAUSE, true),
            transition = transition,
            gazePauseEnabled = prefs.getBoolean(KEY_GAZE_ENABLED, false),
            gazeEngine = gazeEngine,
            gazeAwayDelayMs = prefs.getInt(KEY_GAZE_AWAY_DELAY_MS, 900),
            gazeAngleThresholdDeg = prefs.getInt(KEY_GAZE_ANGLE_DEG, 25),
            gazeEyeThreshold = prefs.getFloat(KEY_GAZE_EYE_THRESHOLD, 0.55f),
            gazePauseEyesClosed = prefs.getBoolean(KEY_GAZE_EYES_CLOSED, true),
            gazeScanRate = scanRate,
            gazeDarkRoomFallback = prefs.getBoolean(KEY_GAZE_DARK_FALLBACK, true),
            gazeLowBatteryPercent = prefs.getInt(KEY_GAZE_LOW_BATTERY_PCT, 20),
            eyeHeightPacingEnabled = prefs.getBoolean(KEY_EYE_PACING_ENABLED, false),
            eyePacingStrength = eyeStrength,
            eyePacingSensitivity = prefs.getFloat(KEY_EYE_PACING_SENSITIVITY, 1.0f),
            gazeMicroRewindEnabled = prefs.getBoolean(KEY_GAZE_MICRO_REWIND, true),
            sleepDriftEnabled = prefs.getBoolean(KEY_SLEEP_DRIFT_ENABLED, false),
            sleepDriftSeconds = prefs.getInt(KEY_SLEEP_DRIFT_SECONDS, 20),
        ).coerced()
        val autoScrollSpeed = readAndMigrateAutoScrollSpeed()
        val rawBrightness = prefs.getFloat(KEY_BRIGHTNESS, -1f)
        return ReaderSettings(
            width = width,
            pageGapDp = prefs.getInt(KEY_PAGE_GAP, 0).coerceIn(0, 12),
            tapZones = prefs.getBoolean(KEY_TAP_ZONES, false),
            volumeKeyScroll = prefs.getBoolean(KEY_VOLUME_SCROLL, true),
            keepScreenOn = prefs.getBoolean(KEY_KEEP_SCREEN_ON, true),
            dimmer = prefs.getFloat(KEY_DIMMER, 0f).coerceIn(0f, 0.7f),
            showProgressBar = prefs.getBoolean(KEY_SHOW_PROGRESS_BAR, true),
            readingMode = mode,
            autoScrollSpeed = autoScrollSpeed,
            smartAutoScroll = prefs.getBoolean(KEY_SMART_AUTO_SCROLL, true),
            smartScroll = smartScroll,
            autoNextChapter = prefs.getBoolean(KEY_AUTO_NEXT, false),
            preloadNextChapter = prefs.getBoolean(KEY_PRELOAD_NEXT, true),
            brightness = if (rawBrightness < 0f) -1f else rawBrightness.coerceIn(0.05f, 1.0f),
            colorFilter = filter,
            panelAmbilight = ambilight,
            cropMargins = prefs.getBoolean(KEY_CROP_MARGINS, false),
            showPercentBadge = prefs.getBoolean(KEY_SHOW_PERCENT_BADGE, true),
        )
    }

    /**
     * One-time migration when base webtoon auto-scroll speed increased 2.5x (72 -> 180 dp/s):
     * rescales any previously customized speed (e.g. old 3.0x -> 1.2x) so existing users keep
     * their familiar real pace while gaining headroom up to 3.0x.
     */
    private fun readAndMigrateAutoScrollSpeed(): Float {
        if (!prefs.getBoolean(KEY_AUTO_SCROLL_SPEED_SCALE_V2, false)) {
            val edit = prefs.edit().putBoolean(KEY_AUTO_SCROLL_SPEED_SCALE_V2, true)
            val resolved = if (prefs.contains(KEY_AUTO_SCROLL_SPEED)) {
                val old = prefs.getFloat(KEY_AUTO_SCROLL_SPEED, 1.0f)
                val scaled = ((old / 2.5f) * 20f).roundToInt() / 20f
                scaled.coerceIn(0.4f, 3.0f).also { edit.putFloat(KEY_AUTO_SCROLL_SPEED, it) }
            } else {
                1.0f
            }
            edit.apply()
            return resolved
        }
        return prefs.getFloat(KEY_AUTO_SCROLL_SPEED, 1.0f).coerceIn(0.4f, 3.0f)
    }

    fun update(transform: (ReaderSettings) -> ReaderSettings) {
        val rawNext = transform(_settings.value)
        val next = rawNext.copy(smartScroll = rawNext.smartScroll.coerced())
        _settings.value = next
        val sc = next.smartScroll
        prefs.edit()
            .putString(KEY_WIDTH, next.width.name)
            .putInt(KEY_PAGE_GAP, next.pageGapDp)
            .putBoolean(KEY_TAP_ZONES, next.tapZones)
            .putBoolean(KEY_VOLUME_SCROLL, next.volumeKeyScroll)
            .putBoolean(KEY_KEEP_SCREEN_ON, next.keepScreenOn)
            .putFloat(KEY_DIMMER, next.dimmer)
            .putBoolean(KEY_SHOW_PROGRESS_BAR, next.showProgressBar)
            .putString(KEY_READING_MODE, next.readingMode.name)
            .putFloat(KEY_AUTO_SCROLL_SPEED, next.autoScrollSpeed)
            .putBoolean(KEY_SMART_AUTO_SCROLL, next.smartAutoScroll)
            .putFloat(KEY_SMART_SKIP_MULT, sc.skipMultiplier)
            .putFloat(KEY_SMART_ART_MULT, sc.artMultiplier)
            .putFloat(KEY_SMART_LIGHT_MULT, sc.lightMultiplier)
            .putFloat(KEY_SMART_READ_MULT, sc.readMultiplier)
            .putFloat(KEY_SMART_FOCUS_TOP, sc.focusTopInset)
            .putFloat(KEY_SMART_FOCUS_BOTTOM, sc.focusBottomInset)
            .putBoolean(KEY_SMART_SHOW_GUIDE, sc.showFocusGuide)
            .putBoolean(KEY_SMART_DISCOUNT_SFX, sc.discountSfx)
            .putBoolean(KEY_SMART_HOLD_PAUSE, sc.holdToPause)
            .putString(KEY_SMART_TRANSITION, sc.transition.name)
            .putBoolean(KEY_GAZE_ENABLED, sc.gazePauseEnabled)
            .putString(KEY_GAZE_ENGINE, sc.gazeEngine.name)
            .putInt(KEY_GAZE_AWAY_DELAY_MS, sc.gazeAwayDelayMs)
            .putInt(KEY_GAZE_ANGLE_DEG, sc.gazeAngleThresholdDeg)
            .putFloat(KEY_GAZE_EYE_THRESHOLD, sc.gazeEyeThreshold)
            .putBoolean(KEY_GAZE_EYES_CLOSED, sc.gazePauseEyesClosed)
            .putString(KEY_GAZE_SCAN_RATE, sc.gazeScanRate.name)
            .putBoolean(KEY_GAZE_DARK_FALLBACK, sc.gazeDarkRoomFallback)
            .putInt(KEY_GAZE_LOW_BATTERY_PCT, sc.gazeLowBatteryPercent)
            .putBoolean(KEY_EYE_PACING_ENABLED, sc.eyeHeightPacingEnabled)
            .putString(KEY_EYE_PACING_STRENGTH, sc.eyePacingStrength.name)
            .putFloat(KEY_EYE_PACING_SENSITIVITY, sc.eyePacingSensitivity)
            .putBoolean(KEY_GAZE_MICRO_REWIND, sc.gazeMicroRewindEnabled)
            .putBoolean(KEY_SLEEP_DRIFT_ENABLED, sc.sleepDriftEnabled)
            .putInt(KEY_SLEEP_DRIFT_SECONDS, sc.sleepDriftSeconds)
            .putBoolean(KEY_AUTO_NEXT, next.autoNextChapter)
            .putBoolean(KEY_PRELOAD_NEXT, next.preloadNextChapter)
            .putFloat(KEY_BRIGHTNESS, next.brightness)
            .putString(KEY_COLOR_FILTER, next.colorFilter.name)
            .putString(KEY_PANEL_AMBILIGHT, next.panelAmbilight.name)
            .putBoolean(KEY_CROP_MARGINS, next.cropMargins)
            .putBoolean(KEY_SHOW_PERCENT_BADGE, next.showPercentBadge)
            .apply()
    }

    companion object {
        private const val KEY_WIDTH = "width"
        private const val KEY_PAGE_GAP = "page_gap"
        private const val KEY_TAP_ZONES = "tap_zones"
        private const val KEY_VOLUME_SCROLL = "volume_scroll"
        private const val KEY_KEEP_SCREEN_ON = "keep_screen_on"
        private const val KEY_DIMMER = "dimmer"
        private const val KEY_SHOW_PROGRESS_BAR = "show_progress_bar"
        private const val KEY_READING_MODE = "reading_mode"
        private const val KEY_AUTO_SCROLL_SPEED = "auto_scroll_speed"
        private const val KEY_AUTO_SCROLL_SPEED_SCALE_V2 = "auto_scroll_speed_scale_v2"
        private const val KEY_SMART_AUTO_SCROLL = "smart_auto_scroll"
        private const val KEY_SMART_SKIP_MULT = "smart_skip_mult"
        private const val KEY_SMART_ART_MULT = "smart_art_mult"
        private const val KEY_SMART_LIGHT_MULT = "smart_light_mult"
        private const val KEY_SMART_READ_MULT = "smart_read_mult"
        private const val KEY_SMART_FOCUS_TOP = "smart_focus_top"
        private const val KEY_SMART_FOCUS_BOTTOM = "smart_focus_bottom"
        private const val KEY_SMART_SHOW_GUIDE = "smart_show_guide"
        private const val KEY_SMART_DISCOUNT_SFX = "smart_discount_sfx"
        private const val KEY_SMART_HOLD_PAUSE = "smart_hold_pause"
        private const val KEY_SMART_TRANSITION = "smart_transition"
        private const val KEY_GAZE_ENABLED = "gaze_pause_enabled"
        private const val KEY_GAZE_ENGINE = "gaze_engine"
        private const val KEY_GAZE_AWAY_DELAY_MS = "gaze_away_delay_ms"
        private const val KEY_GAZE_ANGLE_DEG = "gaze_angle_deg"
        private const val KEY_GAZE_EYE_THRESHOLD = "gaze_eye_threshold"
        private const val KEY_GAZE_EYES_CLOSED = "gaze_eyes_closed"
        private const val KEY_GAZE_SCAN_RATE = "gaze_scan_rate"
        private const val KEY_GAZE_DARK_FALLBACK = "gaze_dark_fallback"
        private const val KEY_GAZE_LOW_BATTERY_PCT = "gaze_low_battery_pct"
        private const val KEY_EYE_PACING_ENABLED = "eye_pacing_enabled"
        private const val KEY_EYE_PACING_STRENGTH = "eye_pacing_strength"
        private const val KEY_EYE_PACING_SENSITIVITY = "eye_pacing_sensitivity"
        private const val KEY_GAZE_MICRO_REWIND = "gaze_micro_rewind"
        private const val KEY_SLEEP_DRIFT_ENABLED = "sleep_drift_enabled"
        private const val KEY_SLEEP_DRIFT_SECONDS = "sleep_drift_seconds"
        private const val KEY_AUTO_NEXT = "auto_next_chapter"
        private const val KEY_PRELOAD_NEXT = "preload_next_chapter"
        private const val KEY_BRIGHTNESS = "brightness"
        private const val KEY_COLOR_FILTER = "color_filter"
        private const val KEY_PANEL_AMBILIGHT = "panel_ambilight"
        private const val KEY_CROP_MARGINS = "crop_margins"
        private const val KEY_SHOW_PERCENT_BADGE = "show_percent_badge"
    }
}
