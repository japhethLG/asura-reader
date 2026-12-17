package app.asura.reader.data.local

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class AppSettings(
    val checkNewChapters: Boolean = true,
    val smartSchedule: Boolean = true,
    val checkIntervalHours: Int = 3,
    val checkWifiOnly: Boolean = false,
    val autoDownloadEnabled: Boolean = false,
    val autoDownloadAllFollowed: Boolean = false,
    val autoDownloadWifiOnly: Boolean = true,
    val notifyNewChapters: Boolean = true,
    val notifyDownloads: Boolean = true,
    val lastChapterCheckAt: Long = 0L,
    val nextAdaptiveMinutes: Int = 90,
    val nextUnlockCheckAt: Long = 0L,
    val autoClaimDailyToken: Boolean = true,
    val dailyTokenOnlyOnRead: Boolean = true,
    val notifyDailyToken: Boolean = true,
    val lastTokenClaimUtcDay: String = "",
    val lastTokenClaimAt: Long = 0L,
    val lastTokenAttemptAt: Long = 0L,
    val lastKnownTokenBalance: Int = -1,
    val deviceVid: String = "",
    val incognitoMode: Boolean = false,
    val autoDeleteAfterRead: Boolean = false,
    val keepLastDownloaded: Int = 3,
    val onlineCacheCapMb: Int = 250,
    val notifySocialAlerts: Boolean = true,
    val lastNotifiedUnreadDms: Int = 0,
    val lastNotifiedFriendReqs: Int = 0,
    val lastSeenShowcaseVersion: Int = 0,
    val dismissedShowcaseBannerVersion: Int = 0,
    val seenReaderIntroTip: Boolean = false,
    val seenAutoScrollTuneTip: Boolean = false,
)

class AppPrefs(context: Context) {

    private val prefs = context.getSharedPreferences("app_prefs", Context.MODE_PRIVATE)
    private val _settings = MutableStateFlow(read())
    val settings: StateFlow<AppSettings> = _settings.asStateFlow()

    val current: AppSettings get() = _settings.value

    private fun read(): AppSettings = AppSettings(
        checkNewChapters = prefs.getBoolean(KEY_CHECK_NEW, true),
        smartSchedule = prefs.getBoolean(KEY_SMART_SCHEDULE, true),
        checkIntervalHours = prefs.getInt(KEY_CHECK_INTERVAL, 3).coerceIn(1, 24),
        checkWifiOnly = prefs.getBoolean(KEY_CHECK_WIFI_ONLY, false),
        autoDownloadEnabled = prefs.getBoolean(KEY_AUTO_DL_ENABLED, false),
        autoDownloadAllFollowed = prefs.getBoolean(KEY_AUTO_DL_ALL, false),
        autoDownloadWifiOnly = prefs.getBoolean(KEY_AUTO_DL_WIFI_ONLY, true),
        notifyNewChapters = prefs.getBoolean(KEY_NOTIFY_NEW, true),
        notifyDownloads = prefs.getBoolean(KEY_NOTIFY_DOWNLOADS, true),
        lastChapterCheckAt = prefs.getLong(KEY_LAST_CHECK_AT, 0L),
        nextAdaptiveMinutes = prefs.getInt(KEY_NEXT_ADAPTIVE_MIN, 90),
        nextUnlockCheckAt = prefs.getLong(KEY_NEXT_UNLOCK_AT, 0L),
        autoClaimDailyToken = prefs.getBoolean(KEY_AUTO_CLAIM_TOKEN, true),
        dailyTokenOnlyOnRead = prefs.getBoolean(KEY_DAILY_TOKEN_ON_READ, true),
        notifyDailyToken = prefs.getBoolean(KEY_NOTIFY_DAILY_TOKEN, true),
        lastTokenClaimUtcDay = prefs.getString(KEY_LAST_TOKEN_CLAIM_DAY, "").orEmpty(),
        lastTokenClaimAt = prefs.getLong(KEY_LAST_TOKEN_CLAIM_AT, 0L),
        lastTokenAttemptAt = prefs.getLong(KEY_LAST_TOKEN_ATTEMPT_AT, 0L),
        lastKnownTokenBalance = prefs.getInt(KEY_LAST_TOKEN_BALANCE, -1),
        deviceVid = prefs.getString(KEY_DEVICE_VID, "").orEmpty(),
        incognitoMode = prefs.getBoolean(KEY_INCOGNITO_MODE, false),
        autoDeleteAfterRead = prefs.getBoolean(KEY_AUTO_DELETE_READ, false),
        keepLastDownloaded = prefs.getInt(KEY_KEEP_LAST_DL, 3).coerceIn(0, 20),
        onlineCacheCapMb = prefs.getInt(KEY_CACHE_CAP_MB, 250).coerceIn(50, 2048),
        notifySocialAlerts = prefs.getBoolean(KEY_NOTIFY_SOCIAL, true),
        lastNotifiedUnreadDms = prefs.getInt(KEY_LAST_DMS, 0),
        lastNotifiedFriendReqs = prefs.getInt(KEY_LAST_FRIEND_REQS, 0),
        lastSeenShowcaseVersion = prefs.getInt(KEY_LAST_SEEN_SHOWCASE, 0),
        dismissedShowcaseBannerVersion = prefs.getInt(KEY_DISMISSED_SHOWCASE_BANNER, 0),
        seenReaderIntroTip = prefs.getBoolean(KEY_SEEN_READER_INTRO_TIP, false),
        seenAutoScrollTuneTip = prefs.getBoolean(KEY_SEEN_AUTOSCROLL_TUNE_TIP, false),
    )

    fun update(transform: (AppSettings) -> AppSettings) {
        val next = transform(_settings.value)
        _settings.value = next
        prefs.edit()
            .putBoolean(KEY_CHECK_NEW, next.checkNewChapters)
            .putBoolean(KEY_SMART_SCHEDULE, next.smartSchedule)
            .putInt(KEY_CHECK_INTERVAL, next.checkIntervalHours)
            .putBoolean(KEY_CHECK_WIFI_ONLY, next.checkWifiOnly)
            .putBoolean(KEY_AUTO_DL_ENABLED, next.autoDownloadEnabled)
            .putBoolean(KEY_AUTO_DL_ALL, next.autoDownloadAllFollowed)
            .putBoolean(KEY_AUTO_DL_WIFI_ONLY, next.autoDownloadWifiOnly)
            .putBoolean(KEY_NOTIFY_NEW, next.notifyNewChapters)
            .putBoolean(KEY_NOTIFY_DOWNLOADS, next.notifyDownloads)
            .putLong(KEY_LAST_CHECK_AT, next.lastChapterCheckAt)
            .putInt(KEY_NEXT_ADAPTIVE_MIN, next.nextAdaptiveMinutes)
            .putLong(KEY_NEXT_UNLOCK_AT, next.nextUnlockCheckAt)
            .putBoolean(KEY_AUTO_CLAIM_TOKEN, next.autoClaimDailyToken)
            .putBoolean(KEY_DAILY_TOKEN_ON_READ, next.dailyTokenOnlyOnRead)
            .putBoolean(KEY_NOTIFY_DAILY_TOKEN, next.notifyDailyToken)
            .putString(KEY_LAST_TOKEN_CLAIM_DAY, next.lastTokenClaimUtcDay)
            .putLong(KEY_LAST_TOKEN_CLAIM_AT, next.lastTokenClaimAt)
            .putLong(KEY_LAST_TOKEN_ATTEMPT_AT, next.lastTokenAttemptAt)
            .putInt(KEY_LAST_TOKEN_BALANCE, next.lastKnownTokenBalance)
            .putString(KEY_DEVICE_VID, next.deviceVid)
            .putBoolean(KEY_INCOGNITO_MODE, next.incognitoMode)
            .putBoolean(KEY_AUTO_DELETE_READ, next.autoDeleteAfterRead)
            .putInt(KEY_KEEP_LAST_DL, next.keepLastDownloaded)
            .putInt(KEY_CACHE_CAP_MB, next.onlineCacheCapMb)
            .putBoolean(KEY_NOTIFY_SOCIAL, next.notifySocialAlerts)
            .putInt(KEY_LAST_DMS, next.lastNotifiedUnreadDms)
            .putInt(KEY_LAST_FRIEND_REQS, next.lastNotifiedFriendReqs)
            .putInt(KEY_LAST_SEEN_SHOWCASE, next.lastSeenShowcaseVersion)
            .putInt(KEY_DISMISSED_SHOWCASE_BANNER, next.dismissedShowcaseBannerVersion)
            .putBoolean(KEY_SEEN_READER_INTRO_TIP, next.seenReaderIntroTip)
            .putBoolean(KEY_SEEN_AUTOSCROLL_TUNE_TIP, next.seenAutoScrollTuneTip)
            .apply()
    }

    companion object {
        val CHECK_INTERVALS = listOf(1, 3, 6, 12, 24)
        val CACHE_CAP_OPTIONS_MB = listOf(100, 250, 500, 1024)
        val KEEP_LAST_OPTIONS = listOf(0, 1, 3, 5, 10)

        private const val KEY_CHECK_NEW = "check_new_chapters"
        private const val KEY_SMART_SCHEDULE = "smart_schedule"
        private const val KEY_CHECK_INTERVAL = "check_interval_hours"
        private const val KEY_CHECK_WIFI_ONLY = "check_wifi_only"
        private const val KEY_AUTO_DL_ENABLED = "auto_download_enabled"
        private const val KEY_AUTO_DL_ALL = "auto_download_all_followed"
        private const val KEY_AUTO_DL_WIFI_ONLY = "auto_download_wifi_only"
        private const val KEY_NOTIFY_NEW = "notify_new_chapters"
        private const val KEY_NOTIFY_DOWNLOADS = "notify_downloads"
        private const val KEY_LAST_CHECK_AT = "last_chapter_check_at"
        private const val KEY_NEXT_ADAPTIVE_MIN = "next_adaptive_min"
        private const val KEY_NEXT_UNLOCK_AT = "next_unlock_at"
        private const val KEY_AUTO_CLAIM_TOKEN = "auto_claim_daily_token"
        private const val KEY_DAILY_TOKEN_ON_READ = "daily_token_only_on_read"
        private const val KEY_NOTIFY_DAILY_TOKEN = "notify_daily_token"
        private const val KEY_LAST_TOKEN_CLAIM_DAY = "last_token_claim_utc_day"
        private const val KEY_LAST_TOKEN_CLAIM_AT = "last_token_claim_at"
        private const val KEY_LAST_TOKEN_ATTEMPT_AT = "last_token_attempt_at"
        private const val KEY_LAST_TOKEN_BALANCE = "last_known_token_balance"
        private const val KEY_DEVICE_VID = "device_vid"
        private const val KEY_INCOGNITO_MODE = "incognito_mode"
        private const val KEY_AUTO_DELETE_READ = "auto_delete_after_read"
        private const val KEY_KEEP_LAST_DL = "keep_last_downloaded"
        private const val KEY_CACHE_CAP_MB = "online_cache_cap_mb"
        private const val KEY_NOTIFY_SOCIAL = "notify_social_alerts"
        private const val KEY_LAST_DMS = "last_notified_unread_dms"
        private const val KEY_LAST_FRIEND_REQS = "last_notified_friend_reqs"
        private const val KEY_LAST_SEEN_SHOWCASE = "last_seen_showcase_version"
        private const val KEY_DISMISSED_SHOWCASE_BANNER = "dismissed_showcase_banner_version"
        private const val KEY_SEEN_READER_INTRO_TIP = "seen_reader_intro_tip"
        private const val KEY_SEEN_AUTOSCROLL_TUNE_TIP = "seen_autoscroll_tune_tip"
    }
}
