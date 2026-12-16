package app.asura.reader.data.work

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings

/** Snapshot of Android system permissions affecting background reliability and OTA installs. */
data class BackgroundHealthStatus(
    val batteryUnrestricted: Boolean,
    val notificationsAllowed: Boolean,
    val canInstallPackages: Boolean,
) {
    val allHealthy: Boolean
        get() = batteryUnrestricted && notificationsAllowed && canInstallPackages
}

/**
 * Checks and opens Android system settings for reliable background downloads, periodic chapter
 * checks, daily token claims, and in-app OTA update installs.
 */
object BackgroundHealth {

    fun check(context: Context): BackgroundHealthStatus = BackgroundHealthStatus(
        batteryUnrestricted = isIgnoringBatteryOptimizations(context),
        notificationsAllowed = AppNotifications.hasPermission(context),
        canInstallPackages = canRequestPackageInstalls(context),
    )

    fun isIgnoringBatteryOptimizations(context: Context): Boolean {
        val pm = context.getSystemService(PowerManager::class.java) ?: return true
        return runCatching { pm.isIgnoringBatteryOptimizations(context.packageName) }.getOrDefault(false)
    }

    fun canRequestPackageInstalls(context: Context): Boolean =
        runCatching { context.packageManager.canRequestPackageInstalls() }.getOrDefault(true)

    @SuppressLint("BatteryLife")
    fun requestUnrestrictedBattery(context: Context): Boolean {
        val direct = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
            data = Uri.parse("package:${context.packageName}")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        if (runCatching { context.startActivity(direct) }.isSuccess) return true
        val fallback = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching { context.startActivity(fallback) }.isSuccess
    }

    fun openInstallUnknownAppsSettings(context: Context): Boolean {
        val intent = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES).apply {
            data = Uri.parse("package:${context.packageName}")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching { context.startActivity(intent) }.isSuccess
    }

    fun openAppNotificationSettings(context: Context): Boolean {
        val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
            putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching { context.startActivity(intent) }.isSuccess
    }
}
