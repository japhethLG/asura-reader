package app.asura.reader.data.work

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import app.asura.reader.MainActivity
import app.asura.reader.R
import app.asura.reader.data.remote.chapterKey
import app.asura.reader.data.remote.chapterLabel

/**
 * Local Android notifications for newly released chapters on followed titles and completed
 * offline downloads. Tapping a notification opens the target series or chapter directly.
 */
object AppNotifications {

    const val CHANNEL_NEW_CHAPTERS = "new_chapters"
    const val CHANNEL_DOWNLOADS = "chapter_downloads"
    const val CHANNEL_REWARDS = "daily_rewards"

    const val EXTRA_SERIES_ID = "asura_open_series_id"
    const val EXTRA_CHAPTER_NUMBER = "asura_open_chapter_number"

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_NEW_CHAPTERS,
                "New Chapters",
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply {
                description = "Alerts when followed series release new chapters"
            },
        )
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_DOWNLOADS,
                "Chapter Downloads",
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = "Alerts when offline chapter downloads finish"
            },
        )
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_REWARDS,
                "Daily Tokens",
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = "Alerts when your daily free Asura token is automatically claimed"
            },
        )
    }

    fun hasPermission(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS,
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun notifyNewChapters(
        context: Context,
        seriesId: Long,
        seriesTitle: String,
        newChapters: List<Double>,
        autoDownloading: Boolean,
    ) {
        if (newChapters.isEmpty() || !hasPermission(context)) return
        ensureChannels(context)

        val sorted = newChapters.sorted()
        val body = buildString {
            if (sorted.size == 1) {
                append(sorted.first().chapterLabel()).append(" is out")
            } else {
                append("${sorted.size} new chapters (Ch. ${sorted.first().chapterKey()}–${sorted.last().chapterKey()})")
            }
            if (autoDownloading) append(" · Auto-downloading")
        }

        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_SERIES_ID, seriesId)
            if (sorted.size == 1) putExtra(EXTRA_CHAPTER_NUMBER, sorted.first())
        }
        val requestCode = (seriesId.toInt() and 0x7FFF) + 10_000
        val pending = PendingIntent.getActivity(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_NEW_CHAPTERS)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(seriesTitle)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setAutoCancel(true)
            .setContentIntent(pending)
            .setGroup("asura_new_chapters")
            .build()

        runCatching {
            NotificationManagerCompat.from(context).notify(requestCode, notification)
        }
    }

    fun notifyChapterDownloaded(
        context: Context,
        seriesId: Long,
        seriesTitle: String,
        chapterNumber: Double,
    ) {
        if (!hasPermission(context)) return
        ensureChannels(context)

        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_SERIES_ID, seriesId)
            putExtra(EXTRA_CHAPTER_NUMBER, chapterNumber)
        }
        val requestCode = ((seriesId * 31 + chapterNumber.hashCode()).toInt() and 0x7FFF) + 50_000
        val pending = PendingIntent.getActivity(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_DOWNLOADS)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(seriesTitle.ifBlank { "Chapter downloaded" })
            .setContentText("${chapterNumber.chapterLabel()} is ready to read offline")
            .setAutoCancel(true)
            .setContentIntent(pending)
            .setGroup("asura_downloads")
            .build()

        runCatching {
            NotificationManagerCompat.from(context).notify(requestCode, notification)
        }
    }

    fun notifyDailyTokenClaimed(context: Context, newBalance: Int) {
        if (!hasPermission(context)) return
        ensureChannels(context)

        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pending = PendingIntent.getActivity(
            context,
            30_001,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val body = if (newBalance >= 5) {
            "Balance: $newBalance tokens — ready to unlock an early-access chapter!"
        } else {
            "Balance: $newBalance / 5 tokens toward your next chapter unlock."
        }
        val notification = NotificationCompat.Builder(context, CHANNEL_REWARDS)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("Daily Asura Token Claimed (+1)")
            .setContentText(body)
            .setAutoCancel(true)
            .setContentIntent(pending)
            .build()

        runCatching {
            NotificationManagerCompat.from(context).notify(30_001, notification)
        }
    }
}
