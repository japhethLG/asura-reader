package app.asura.reader.util

import java.time.Duration
import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val dateFormat: DateTimeFormatter =
    DateTimeFormatter.ofPattern("d MMM yyyy", Locale.US).withZone(ZoneId.systemDefault())

fun formatDate(iso: String?): String {
    if (iso.isNullOrBlank()) return ""
    return runCatching {
        val instant = OffsetDateTime.parse(iso).toInstant()
        if (instant.atZone(ZoneId.systemDefault()).year < 1970) "" else dateFormat.format(instant)
    }.getOrDefault("")
}

/** Website-style relative timestamp: "Just now", "15m ago", "3h ago", "2d ago", "4mo ago". */
fun formatRelativeTime(iso: String?, now: Instant = Instant.now()): String {
    if (iso.isNullOrBlank()) return ""
    return runCatching {
        val instant = OffsetDateTime.parse(iso).toInstant()
        if (instant.atZone(ZoneId.systemDefault()).year < 1970) return ""
        val minutes = Duration.between(instant, now).toMinutes()
        when {
            minutes < 2 -> "Just now"
            minutes < 60 -> "${minutes}m ago"
            minutes < 60 * 24 -> "${minutes / 60}h ago"
            minutes < 60 * 24 * 30 -> "${minutes / (60 * 24)}d ago"
            minutes < 60 * 24 * 365 -> "${minutes / (60 * 24 * 30)}mo ago"
            else -> "${minutes / (60 * 24 * 365)}y ago"
        }
    }.getOrDefault("")
}

/** Early-access unlock countdown matching the website: "2d 5h", "3h 15m", "12m", or null if unlocked. */
fun formatCountdown(iso: String?, now: Instant = Instant.now()): String? {
    if (iso.isNullOrBlank()) return null
    return runCatching {
        val target = OffsetDateTime.parse(iso).toInstant()
        val minutes = Duration.between(now, target).toMinutes()
        if (minutes <= 0) return null
        val hours = minutes / 60
        val days = hours / 24
        when {
            days > 0 -> "${days}d ${hours % 24}h"
            hours > 0 -> "${hours}h ${minutes % 60}m"
            else -> "${minutes}m"
        }
    }.getOrNull()
}

/** Compact stat formatter matching Asura's stats bar: "130.4K", "1.2M", "842". */
fun formatCompactCount(count: Long): String = when {
    count >= 1_000_000L -> String.format(Locale.US, "%.1fM", count / 1_000_000.0)
    count >= 1_000L -> String.format(Locale.US, "%.1fK", count / 1_000.0)
    else -> count.toString()
}

fun formatBytes(bytes: Long): String {
    if (bytes <= 0L) return "0 MB"
    val mb = bytes / (1024.0 * 1024.0)
    return when {
        mb >= 1024 -> String.format(Locale.US, "%.1f GB", mb / 1024.0)
        mb >= 10 -> String.format(Locale.US, "%.0f MB", mb)
        else -> String.format(Locale.US, "%.1f MB", mb)
    }
}

fun formatRating(value: Double): String =
    if (value <= 0.0) "—" else String.format(Locale.US, "%.1f", value)

/** Strips the tags Asura keeps in series descriptions. */
fun stripHtml(html: String): String =
    html.replace(Regex("<br\\s*/?>", RegexOption.IGNORE_CASE), "\n")
        .replace(Regex("</p>", RegexOption.IGNORE_CASE), "\n\n")
        .replace(Regex("<[^>]+>"), "")
        .replace("&nbsp;", " ")
        .replace("&amp;", "&")
        .replace("&quot;", "\"")
        .replace("&#39;", "'")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace(Regex("\n{3,}"), "\n\n")
        .trim()
