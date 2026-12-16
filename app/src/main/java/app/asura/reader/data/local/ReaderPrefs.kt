package app.asura.reader.data.local

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class ReadingWidth(val label: String, val fraction: Float) {
    Full("Full", 1f),
    Compact("90%", 0.9f),
    Narrow("80%", 0.8f),
}

data class ReaderSettings(
    val width: ReadingWidth = ReadingWidth.Full,
    val pageGapDp: Int = 0,
    val tapZones: Boolean = false,
    val volumeKeyScroll: Boolean = true,
    val keepScreenOn: Boolean = true,
    val dimmer: Float = 0f,
    val showProgressBar: Boolean = true,
)

class ReaderPrefs(context: Context) {

    private val prefs = context.getSharedPreferences("reader_prefs", Context.MODE_PRIVATE)
    private val _settings = MutableStateFlow(read())
    val settings: StateFlow<ReaderSettings> = _settings.asStateFlow()

    private fun read(): ReaderSettings {
        val widthName = prefs.getString(KEY_WIDTH, ReadingWidth.Full.name)
        val width = ReadingWidth.entries.firstOrNull { it.name == widthName } ?: ReadingWidth.Full
        return ReaderSettings(
            width = width,
            pageGapDp = prefs.getInt(KEY_PAGE_GAP, 0).coerceIn(0, 12),
            tapZones = prefs.getBoolean(KEY_TAP_ZONES, false),
            volumeKeyScroll = prefs.getBoolean(KEY_VOLUME_SCROLL, true),
            keepScreenOn = prefs.getBoolean(KEY_KEEP_SCREEN_ON, true),
            dimmer = prefs.getFloat(KEY_DIMMER, 0f).coerceIn(0f, 0.7f),
            showProgressBar = prefs.getBoolean(KEY_SHOW_PROGRESS_BAR, true),
        )
    }

    fun update(transform: (ReaderSettings) -> ReaderSettings) {
        val next = transform(_settings.value)
        _settings.value = next
        prefs.edit()
            .putString(KEY_WIDTH, next.width.name)
            .putInt(KEY_PAGE_GAP, next.pageGapDp)
            .putBoolean(KEY_TAP_ZONES, next.tapZones)
            .putBoolean(KEY_VOLUME_SCROLL, next.volumeKeyScroll)
            .putBoolean(KEY_KEEP_SCREEN_ON, next.keepScreenOn)
            .putFloat(KEY_DIMMER, next.dimmer)
            .putBoolean(KEY_SHOW_PROGRESS_BAR, next.showProgressBar)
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
    }
}
