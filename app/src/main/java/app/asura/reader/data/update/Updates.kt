package app.asura.reader.data.update

import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.core.app.NotificationCompat
import androidx.core.content.FileProvider
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.ForegroundInfo
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import app.asura.reader.BuildConfig
import app.asura.reader.MainActivity
import app.asura.reader.R
import app.asura.reader.data.Graph
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import okhttp3.OkHttpClient
import okhttp3.Request

/** Live state of an in-app OTA APK download (survives backgrounding & configuration changes). */
sealed interface UpdateDownloadState {
    data object Idle : UpdateDownloadState
    data class Downloading(val info: ReleaseInfo, val progress: Float) : UpdateDownloadState
    data class ReadyToInstall(val info: ReleaseInfo, val apk: File) : UpdateDownloadState
    data class Failed(val info: ReleaseInfo, val message: String) : UpdateDownloadState
}

/** Metadata from version.json published next to the APK by .github/workflows/release.yml. */
data class ReleaseInfo(
    val versionCode: Int,
    val versionName: String,
    val size: Long,
    val sha256: String,
    val apk: String,
    val notes: List<String> = emptyList(),
)

/** Small SharedPreferences wrapper for update check timestamps, cached info, and dismissals. */
class UpdatePrefs(context: Context) {
    private val prefs = context.getSharedPreferences("asura_updates", Context.MODE_PRIVATE)

    var checkedAt: Long
        get() = prefs.getLong("checked_at", 0L)
        set(value) = prefs.edit().putLong("checked_at", value).apply()

    var foundJson: String?
        get() = prefs.getString("found_json", null)
        set(value) = prefs.edit().putString("found_json", value).apply()

    var skippedCode: Int
        get() = prefs.getInt("skipped_code", 0)
        set(value) = prefs.edit().putInt("skipped_code", value).apply()

    var notifiedCode: Int
        get() = prefs.getInt("notified_code", 0)
        set(value) = prefs.edit().putInt("notified_code", value).apply()

    var notificationsAsked: Boolean
        get() = prefs.getBoolean("notifications_asked", false)
        set(value) = prefs.edit().putBoolean("notifications_asked", value).apply()
}

/**
 * Over-the-air updates from GitHub releases.
 *
 * Checks `releases/latest/download/version.json` (a plain download, no GitHub API rate limit)
 * on app open (at most once a minute) and every 15 minutes in the background via WorkManager.
 * Downloaded APKs are verified against both size and SHA-256 before being handed to Android's
 * package installer through a read-only FileProvider URI.
 */
object Updates {
    const val REPO = "japhethLG/asura-reader"

    const val LATEST_INFO_URL = "https://github.com/$REPO/releases/latest/download/version.json"
    const val RELEASES_PAGE = "https://github.com/$REPO/releases/latest"

    /** Every open checks, but not twice within this gap (switching apps back and forth). */
    const val FOREGROUND_GAP_MS = 60L * 1000

    /** WorkManager's shortest period; Android may stretch it while the phone sleeps (Doze). */
    const val BACKGROUND_EVERY_MIN = 15L

    /** FileProvider authority suffix (AndroidManifest.xml, res/xml/update_paths.xml). */
    const val AUTHORITY_SUFFIX = ".updates"

    private const val DIR = "updates"
    private const val WORK_NAME = "update-check"
    private const val DOWNLOAD_WORK_NAME = "update-download"
    private const val CHANNEL_ID = "updates"
    private const val PROGRESS_CHANNEL_ID = "update_download_progress"
    private const val NOTIFICATION_ID = 102
    internal const val DOWNLOAD_NOTIFICATION_ID = 103
    private const val READY_NOTIFICATION_ID = 104

    private val _downloadState = MutableStateFlow<UpdateDownloadState>(UpdateDownloadState.Idle)
    val downloadState: StateFlow<UpdateDownloadState> = _downloadState.asStateFlow()

    internal fun setDownloadState(state: UpdateDownloadState) {
        _downloadState.value = state
    }

    fun clearDownloadError() {
        if (_downloadState.value is UpdateDownloadState.Failed) {
            _downloadState.value = UpdateDownloadState.Idle
        }
    }

    fun encode(info: ReleaseInfo): String = buildJsonObject {
        put("versionCode", info.versionCode)
        put("versionName", info.versionName)
        put("size", info.size)
        put("sha256", info.sha256)
        put("apk", info.apk)
        put("notes", buildJsonArray { info.notes.forEach { add(JsonPrimitive(it)) } })
    }.toString()

    /** Returns an already downloaded & verified APK for [info], or null if missing/corrupt. */
    fun cachedApk(cacheDir: File, info: ReleaseInfo): File? {
        val file = File(File(cacheDir, DIR), "AsuraReader-${info.versionCode}.apk")
        if (!file.isFile || file.length() != info.size) return null
        return if (runCatching { sha256Hex(file) == info.sha256 }.getOrDefault(false)) file else null
    }

    private val SHA256 = Regex("[0-9a-f]{64}")

    /** Parses a version.json document, returning null when missing, malformed, or unsafe. */
    fun parse(raw: String?): ReleaseInfo? {
        if (raw.isNullOrBlank()) return null
        val obj = runCatching { Json.parseToJsonElement(raw) as? JsonObject }.getOrNull() ?: return null
        val versionCode = (obj["versionCode"] as? JsonPrimitive)?.intOrNull ?: return null
        val versionName = (obj["versionName"] as? JsonPrimitive)?.contentOrNull.orEmpty()
        val size = (obj["size"] as? JsonPrimitive)?.longOrNull ?: return null
        val sha256 = (obj["sha256"] as? JsonPrimitive)?.contentOrNull.orEmpty()
        val apk = (obj["apk"] as? JsonPrimitive)?.contentOrNull.orEmpty()
        val notes = (obj["notes"] as? JsonArray)
            ?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull?.takeIf(String::isNotBlank) }
            .orEmpty()

        val sane = versionCode > 0 &&
            size > 0 &&
            versionName.isNotBlank() &&
            SHA256.matches(sha256) &&
            apk.isNotBlank() &&
            !apk.contains('/') &&
            !apk.contains('\\')
        return if (sane) ReleaseInfo(versionCode, versionName, size, sha256, apk, notes) else null
    }

    /** The APK of that exact release (tag v<versionName>), not "latest", in case another lands meanwhile. */
    fun apkUrl(info: ReleaseInfo): String =
        "https://github.com/$REPO/releases/download/v${info.versionName}/${info.apk}"

    fun shouldOffer(info: ReleaseInfo?, currentCode: Int, skippedCode: Int): Boolean =
        info != null && info.versionCode > currentCode && info.versionCode != skippedCode

    /** Due when the last check is at least gapMs old (or the clock moved backwards). */
    fun dueForCheck(now: Long, checkedAt: Long, gapMs: Long = FOREGROUND_GAP_MS): Boolean =
        now - checkedAt >= gapMs || now < checkedAt

    /** A notification is posted once per release. */
    fun shouldNotify(info: ReleaseInfo, notifiedCode: Int): Boolean = info.versionCode != notifiedCode

    fun sha256Hex(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buf = ByteArray(64 * 1024)
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                digest.update(buf, 0, n)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    /**
     * Checks GitHub if due and returns the release to offer, if any. Network failures stay quiet
     * and keep the last known answer. Once nothing is on offer, cached APKs and notifications clear.
     */
    suspend fun check(
        context: Context,
        http: OkHttpClient,
        currentCode: Int = BuildConfig.VERSION_CODE,
        gapMs: Long = FOREGROUND_GAP_MS,
    ): ReleaseInfo? = withContext(Dispatchers.IO) {
        val prefs = UpdatePrefs(context)
        val now = System.currentTimeMillis()
        if (dueForCheck(now, prefs.checkedAt, gapMs)) {
            prefs.checkedAt = now
            fetchLatest(http)?.let { prefs.foundJson = it }
        }
        val offer = parse(prefs.foundJson)?.takeIf { shouldOffer(it, currentCode, prefs.skippedCode) }
        if (offer == null) {
            File(context.cacheDir, DIR).deleteRecursively()
            cancelNotification(context)
        }
        offer
    }

    sealed interface ManualResult {
        data class Available(val info: ReleaseInfo) : ManualResult
        data class UpToDate(val latest: ReleaseInfo) : ManualResult
        data object Failed : ManualResult
    }

    /**
     * Manual "Check for updates": queries GitHub immediately and re-offers a version the user
     * had previously dismissed from the banner.
     */
    suspend fun checkNow(
        context: Context,
        http: OkHttpClient,
        currentCode: Int = BuildConfig.VERSION_CODE,
    ): ManualResult = withContext(Dispatchers.IO) {
        val prefs = UpdatePrefs(context)
        val raw = fetchLatest(http) ?: return@withContext ManualResult.Failed
        prefs.checkedAt = System.currentTimeMillis()
        prefs.foundJson = raw
        val info = parse(raw) ?: return@withContext ManualResult.Failed
        if (info.versionCode > currentCode) {
            if (prefs.skippedCode == info.versionCode) prefs.skippedCode = 0
            ManualResult.Available(info)
        } else {
            ManualResult.UpToDate(info)
        }
    }

    fun skip(context: Context, versionCode: Int) {
        UpdatePrefs(context).skippedCode = versionCode
        cancelNotification(context)
    }

    private fun fetchLatest(http: OkHttpClient): String? = runCatching {
        val request = Request.Builder()
            .url(LATEST_INFO_URL)
            .header("Accept", "application/json")
            .build()
        http.newCall(request).execute().use { resp ->
            val body = if (resp.isSuccessful) resp.body?.string() else null
            body?.takeIf { parse(it) != null }
        }
    }.getOrNull()

    /** Schedules the background check via WorkManager (KEEP preserves an already-scheduled one). */
    fun schedule(context: Context) {
        val request = PeriodicWorkRequestBuilder<UpdateWorker>(BACKGROUND_EVERY_MIN, TimeUnit.MINUTES)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            WORK_NAME,
            ExistingPeriodicWorkPolicy.KEEP,
            request,
        )
    }

    /** Posts a notification once per release; tapping it opens the app where the update banner is. */
    fun notify(context: Context, info: ReleaseInfo) {
        val prefs = UpdatePrefs(context)
        if (!shouldNotify(info, prefs.notifiedCode)) return
        runCatching {
            val nm = context.getSystemService(NotificationManager::class.java)
            if (!nm.areNotificationsEnabled()) return
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "App updates", NotificationManager.IMPORTANCE_DEFAULT),
            )
            val open = PendingIntent.getActivity(
                context,
                NOTIFICATION_ID,
                Intent(context, MainActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            val text = info.notes.firstOrNull()?.let { "New: $it" } ?: "Tap to download and install."
            nm.notify(
                NOTIFICATION_ID,
                Notification.Builder(context, CHANNEL_ID)
                    .setSmallIcon(android.R.drawable.stat_sys_download_done)
                    .setContentTitle("Asura Reader ${info.versionName} is available")
                    .setContentText(text)
                    .setStyle(Notification.BigTextStyle().bigText(text))
                    .setContentIntent(open)
                    .setAutoCancel(true)
                    .build(),
            )
            prefs.notifiedCode = info.versionCode
        }
    }

    fun cancelNotification(context: Context) {
        runCatching { context.getSystemService(NotificationManager::class.java).cancel(NOTIFICATION_ID) }
    }

    /** Ensures notification channels used by OTA update alerts & download progress exist. */
    fun ensureChannels(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "App updates", NotificationManager.IMPORTANCE_DEFAULT),
        )
        nm.createNotificationChannel(
            NotificationChannel(PROGRESS_CHANNEL_ID, "Update download progress", NotificationManager.IMPORTANCE_LOW).apply {
                setShowBadge(false)
            },
        )
    }

    internal fun buildDownloadNotification(
        context: Context,
        versionName: String,
        progressPct: Int,
        indeterminate: Boolean = false,
    ): Notification {
        ensureChannels(context)
        val open = PendingIntent.getActivity(
            context,
            DOWNLOAD_NOTIFICATION_ID,
            Intent(context, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val subtitle = if (indeterminate) {
            "Preparing download…"
        } else {
            "Downloading in background · $progressPct%"
        }
        return NotificationCompat.Builder(context, PROGRESS_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("Updating Asura Reader to $versionName")
            .setContentText(subtitle)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setProgress(100, progressPct.coerceIn(0, 100), indeterminate)
            .setContentIntent(open)
            .build()
    }

    internal fun notifyReadyToInstall(context: Context, info: ReleaseInfo, apk: File) {
        runCatching {
            ensureChannels(context)
            val nm = context.getSystemService(NotificationManager::class.java) ?: return
            if (!nm.areNotificationsEnabled()) return
            val installPending = PendingIntent.getActivity(
                context,
                READY_NOTIFICATION_ID,
                installerIntent(context, apk),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            val notif = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.stat_sys_download_done)
                .setContentTitle("Asura Reader ${info.versionName} ready to install")
                .setContentText("Download verified. Tap to install update.")
                .setContentIntent(installPending)
                .setAutoCancel(true)
                .build()
            nm.notify(READY_NOTIFICATION_ID, notif)
        }
    }

    /** Downloads the release APK into cache and verifies its exact size and SHA-256. */
    suspend fun download(
        cacheDir: File,
        http: OkHttpClient,
        info: ReleaseInfo,
        onProgress: (downloaded: Long, total: Long) -> Unit = { _, _ -> },
    ): File = withContext(Dispatchers.IO) {
        cachedApk(cacheDir, info)?.let { existing ->
            onProgress(info.size, info.size)
            return@withContext existing
        }
        val dir = File(cacheDir, DIR).apply { deleteRecursively(); mkdirs() }
        val part = File(dir, "AsuraReader-${info.versionCode}.apk.part")
        val request = Request.Builder()
            .url(apkUrl(info))
            .header("Accept", "application/octet-stream")
            .build()
        http.newCall(request).execute().use { resp ->
            check(resp.isSuccessful) { "Download failed: HTTP ${resp.code}" }
            val body = checkNotNull(resp.body) { "Download failed: empty body" }
            body.byteStream().use { input ->
                part.outputStream().use { output ->
                    val buf = ByteArray(64 * 1024)
                    var total = 0L
                    var lastReport = 0L
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        output.write(buf, 0, n)
                        total += n
                        if (total - lastReport >= 128 * 1024 || total >= info.size) {
                            lastReport = total
                            onProgress(total, info.size)
                        }
                    }
                }
            }
        }
        check(part.length() == info.size) {
            "Download is ${part.length()} bytes, release expects ${info.size}"
        }
        check(sha256Hex(part) == info.sha256) {
            "Downloaded APK does not match the release SHA-256"
        }
        File(dir, part.name.removeSuffix(".part")).also {
            check(part.renameTo(it)) { "Could not save the downloaded APK" }
        }
    }

    fun installerIntent(context: Context, apk: File): Intent {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}$AUTHORITY_SUFFIX", apk)
        return Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    /** Hands the verified APK to Android's package installer via a read-only FileProvider URI. */
    fun openInstaller(context: Context, apk: File): Boolean =
        runCatching {
            context.getSystemService(NotificationManager::class.java)?.cancel(READY_NOTIFICATION_ID)
            context.startActivity(installerIntent(context, apk))
        }.isSuccess

    fun openReleasesPage(context: Context) {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(RELEASES_PAGE))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(intent) }
    }

    /**
     * Starts a foreground-service-backed WorkManager OTA download so the APK keeps downloading
     * cleanly even when the user switches apps or turns off the screen.
     * If the verified APK is already cached, launches the installer immediately.
     */
    fun startBackgroundDownload(context: Context, info: ReleaseInfo) {
        val appCtx = context.applicationContext
        val cur = _downloadState.value
        if (cur is UpdateDownloadState.Downloading && cur.info.versionCode == info.versionCode) return
        if (cur is UpdateDownloadState.ReadyToInstall &&
            cur.info.versionCode == info.versionCode &&
            cur.apk.isFile &&
            cur.apk.length() == info.size
        ) {
            if (!openInstaller(context, cur.apk)) {
                openReleasesPage(context)
            }
            return
        }
        val already = cachedApk(appCtx.cacheDir, info)
        if (already != null) {
            _downloadState.value = UpdateDownloadState.ReadyToInstall(info, already)
            if (!openInstaller(context, already)) {
                openReleasesPage(context)
            }
            return
        }

        _downloadState.value = UpdateDownloadState.Downloading(info, 0f)
        val request = OneTimeWorkRequestBuilder<UpdateDownloadWorker>()
            .setConstraints(
                Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .build(),
            )
            .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
            .setInputData(workDataOf(UpdateDownloadWorker.KEY_INFO_JSON to encode(info)))
            .build()
        WorkManager.getInstance(appCtx).enqueueUniqueWork(
            DOWNLOAD_WORK_NAME,
            ExistingWorkPolicy.REPLACE,
            request,
        )
    }

    /** Syncs in-memory download state with any already-verified cached APK for [info]. */
    fun syncCachedReadyState(context: Context, info: ReleaseInfo?) {
        if (info == null) return
        val cur = _downloadState.value
        if (cur is UpdateDownloadState.Downloading) return
        val cached = cachedApk(context.applicationContext.cacheDir, info)
        if (cached != null) {
            _downloadState.value = UpdateDownloadState.ReadyToInstall(info, cached)
        }
    }

    /** Fallback helper when launching installer fails from foreground UI. */
    fun launchInstallerOrFallback(activity: Activity, apk: File) {
        if (!openInstaller(activity, apk)) {
            Toast.makeText(
                activity,
                "Couldn't start the installer — opening the release page instead",
                Toast.LENGTH_LONG,
            ).show()
            openReleasesPage(activity)
        }
    }
}

/**
 * Foreground-service-backed WorkManager worker that downloads and SHA-256 verifies an OTA APK
 * safely in the background without being killed by Android's Cached App Freezer.
 */
class UpdateDownloadWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun getForegroundInfo(): ForegroundInfo {
        val info = Updates.parse(inputData.getString(KEY_INFO_JSON))
        return foregroundInfo(info?.versionName ?: "latest", 0, indeterminate = true)
    }

    override suspend fun doWork(): Result {
        val info = Updates.parse(inputData.getString(KEY_INFO_JSON)) ?: return Result.failure()
        Updates.setDownloadState(UpdateDownloadState.Downloading(info, 0f))
        runCatching { setForeground(foregroundInfo(info.versionName, 0, indeterminate = true)) }

        var lastNotifPct = -1
        var lastNotifAt = 0L

        return try {
            val apk = Updates.download(applicationContext.cacheDir, Graph.updateHttp, info) { done, total ->
                val frac = if (total > 0L) (done.toFloat() / total).coerceIn(0f, 1f) else 0f
                Updates.setDownloadState(UpdateDownloadState.Downloading(info, frac))
                val pct = (frac * 100f).toInt().coerceIn(0, 100)
                val now = System.currentTimeMillis()
                if (pct != lastNotifPct && (pct == 100 || pct - lastNotifPct >= 3 || now - lastNotifAt >= 600L)) {
                    lastNotifPct = pct
                    lastNotifAt = now
                    runCatching {
                        val nm = applicationContext.getSystemService(NotificationManager::class.java)
                        nm?.notify(
                            Updates.DOWNLOAD_NOTIFICATION_ID,
                            Updates.buildDownloadNotification(applicationContext, info.versionName, pct),
                        )
                    }
                }
            }
            Updates.setDownloadState(UpdateDownloadState.ReadyToInstall(info, apk))
            Updates.notifyReadyToInstall(applicationContext, info, apk)
            Result.success()
        } catch (cancelled: CancellationException) {
            Updates.setDownloadState(UpdateDownloadState.Idle)
            throw cancelled
        } catch (err: Exception) {
            Updates.setDownloadState(
                UpdateDownloadState.Failed(info, err.message ?: "Update download failed"),
            )
            Result.failure()
        }
    }

    private fun foregroundInfo(versionName: String, pct: Int, indeterminate: Boolean): ForegroundInfo {
        val notif = Updates.buildDownloadNotification(applicationContext, versionName, pct, indeterminate)
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(
                Updates.DOWNLOAD_NOTIFICATION_ID,
                notif,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
            )
        } else {
            ForegroundInfo(Updates.DOWNLOAD_NOTIFICATION_ID, notif)
        }
    }

    companion object {
        const val KEY_INFO_JSON = "release_info_json"
    }
}

/** Background check scheduled by [Updates.schedule]: finds a newer release and notifies once. */
class UpdateWorker(appContext: Context, params: WorkerParameters) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        if (BuildConfig.DEBUG) return Result.success()
        Updates.check(applicationContext, Graph.updateHttp, gapMs = 0)?.let {
            Updates.notify(applicationContext, it)
        }
        return Result.success()
    }
}
