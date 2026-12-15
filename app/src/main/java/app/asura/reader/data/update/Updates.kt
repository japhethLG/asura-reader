package app.asura.reader.data.update

import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.core.content.FileProvider
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import app.asura.reader.BuildConfig
import app.asura.reader.MainActivity
import app.asura.reader.data.Graph
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull
import okhttp3.OkHttpClient
import okhttp3.Request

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
    private const val CHANNEL_ID = "updates"
    private const val NOTIFICATION_ID = 102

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

    /** Downloads the release APK into cache and verifies its exact size and SHA-256. */
    suspend fun download(
        cacheDir: File,
        http: OkHttpClient,
        info: ReleaseInfo,
        onProgress: (downloaded: Long, total: Long) -> Unit = { _, _ -> },
    ): File = withContext(Dispatchers.IO) {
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

    /** Hands the verified APK to Android's package installer via a read-only FileProvider URI. */
    fun openInstaller(activity: Activity, apk: File): Boolean {
        val uri = FileProvider.getUriForFile(activity, "${activity.packageName}$AUTHORITY_SUFFIX", apk)
        val intent = Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        return runCatching { activity.startActivity(intent) }.isSuccess
    }

    fun openReleasesPage(context: Context) {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(RELEASES_PAGE))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(intent) }
    }

    @Volatile
    private var installing = false

    /**
     * Downloads, verifies, and opens the update in Android's package installer.
     * Falls back to opening the GitHub release page if download or launch fails.
     */
    suspend fun install(
        activity: Activity,
        http: OkHttpClient,
        info: ReleaseInfo,
        onProgress: (Float?) -> Unit = {},
    ) {
        if (installing) return
        installing = true
        onProgress(0f)
        try {
            val apk = runCatching {
                download(activity.cacheDir, http, info) { done, total ->
                    val fraction = if (total > 0) (done.toFloat() / total).coerceIn(0f, 1f) else 0f
                    onProgress(fraction)
                }
            }.getOrNull()

            if (apk == null || !openInstaller(activity, apk)) {
                withContext(Dispatchers.Main) {
                    Toast.makeText(
                        activity,
                        "Couldn't start the installer — opening the release page instead",
                        Toast.LENGTH_LONG,
                    ).show()
                }
                openReleasesPage(activity)
            }
        } finally {
            installing = false
            onProgress(null)
        }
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
