package app.asura.reader.data.local

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class AppSettings(
    val checkNewChapters: Boolean = true,
    val checkIntervalHours: Int = 3,
    val checkWifiOnly: Boolean = false,
    val autoDownloadEnabled: Boolean = false,
    val autoDownloadAllFollowed: Boolean = false,
    val autoDownloadWifiOnly: Boolean = true,
    val notifyNewChapters: Boolean = true,
    val notifyDownloads: Boolean = true,
    val lastChapterCheckAt: Long = 0L,
)

class AppPrefs(context: Context) {

    private val prefs = context.getSharedPreferences("app_prefs", Context.MODE_PRIVATE)
    private val _settings = MutableStateFlow(read())
    val settings: StateFlow<AppSettings> = _settings.asStateFlow()

    val current: AppSettings get() = _settings.value

    private fun read(): AppSettings = AppSettings(
        checkNewChapters = prefs.getBoolean(KEY_CHECK_NEW, true),
        checkIntervalHours = prefs.getInt(KEY_CHECK_INTERVAL, 3).coerceIn(1, 24),
        checkWifiOnly = prefs.getBoolean(KEY_CHECK_WIFI_ONLY, false),
        autoDownloadEnabled = prefs.getBoolean(KEY_AUTO_DL_ENABLED, false),
        autoDownloadAllFollowed = prefs.getBoolean(KEY_AUTO_DL_ALL, false),
        autoDownloadWifiOnly = prefs.getBoolean(KEY_AUTO_DL_WIFI_ONLY, true),
        notifyNewChapters = prefs.getBoolean(KEY_NOTIFY_NEW, true),
        notifyDownloads = prefs.getBoolean(KEY_NOTIFY_DOWNLOADS, true),
        lastChapterCheckAt = prefs.getLong(KEY_LAST_CHECK_AT, 0L),
    )

    fun update(transform: (AppSettings) -> AppSettings) {
        val next = transform(_settings.value)
        _settings.value = next
        prefs.edit()
            .putBoolean(KEY_CHECK_NEW, next.checkNewChapters)
            .putInt(KEY_CHECK_INTERVAL, next.checkIntervalHours)
            .putBoolean(KEY_CHECK_WIFI_ONLY, next.checkWifiOnly)
            .putBoolean(KEY_AUTO_DL_ENABLED, next.autoDownloadEnabled)
            .putBoolean(KEY_AUTO_DL_ALL, next.autoDownloadAllFollowed)
            .putBoolean(KEY_AUTO_DL_WIFI_ONLY, next.autoDownloadWifiOnly)
            .putBoolean(KEY_NOTIFY_NEW, next.notifyNewChapters)
            .putBoolean(KEY_NOTIFY_DOWNLOADS, next.notifyDownloads)
            .putLong(KEY_LAST_CHECK_AT, next.lastChapterCheckAt)
            .apply()
    }

    companion object {
        val CHECK_INTERVALS = listOf(1, 3, 6, 12, 24)

        private const val KEY_CHECK_NEW = "check_new_chapters"
        private const val KEY_CHECK_INTERVAL = "check_interval_hours"
        private const val KEY_CHECK_WIFI_ONLY = "check_wifi_only"
        private const val KEY_AUTO_DL_ENABLED = "auto_download_enabled"
        private const val KEY_AUTO_DL_ALL = "auto_download_all_followed"
        private const val KEY_AUTO_DL_WIFI_ONLY = "auto_download_wifi_only"
        private const val KEY_NOTIFY_NEW = "notify_new_chapters"
        private const val KEY_NOTIFY_DOWNLOADS = "notify_downloads"
        private const val KEY_LAST_CHECK_AT = "last_chapter_check_at"
    }
}
