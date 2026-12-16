package app.asura.reader.data.local

import app.asura.reader.data.reader.AmbilightIntensity
import app.asura.reader.data.reader.EyePacingStrength
import app.asura.reader.data.reader.GazeEngine
import app.asura.reader.data.reader.GazeScanRate
import app.asura.reader.data.reader.SmartTransitionPace
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put

data class BackupRestoreSummary(
    val seriesRestored: Int,
    val chaptersRestored: Int,
    val progressRestored: Int,
)

/**
 * Offline JSON backup & restore of library series, reading statuses, chapter read percentages,
 * reading progress, and user preferences (ReaderPrefs + AppPrefs).
 */
object BackupManager {

    private val prettyJson = Json { prettyPrint = true; ignoreUnknownKeys = true }

    fun exportJson(
        store: LibraryStore,
        appPrefs: AppPrefs,
        readerPrefs: ReaderPrefs,
    ): String {
        val series = store.allSeries().filter { it.followed || store.progressDetail(it.id) != null }
        val chapters = store.allReadOrStartedChapters()
        val progress = store.allProgress()
        val app = appPrefs.current
        val reader = readerPrefs.current

        val root = buildJsonObject {
            put("schema", 1)
            put("exportedAt", System.currentTimeMillis())
            put("series", buildJsonArray {
                series.forEach { s ->
                    add(
                        buildJsonObject {
                            put("id", s.id)
                            put("slug", s.slug)
                            put("title", s.title)
                            put("cover", s.cover)
                            put("status", s.status)
                            put("type", s.type)
                            put("rating", s.rating)
                            put("chapterCount", s.chapterCount)
                            put("followed", s.followed)
                            put("addedAt", s.addedAt)
                            put("autoDownload", s.autoDownload)
                            put("readingStatus", s.readingStatus)
                        },
                    )
                }
            })
            put("chapters", buildJsonArray {
                chapters.forEach { c ->
                    add(
                        buildJsonObject {
                            put("seriesId", c.seriesId)
                            put("number", c.number)
                            put("isRead", c.isRead)
                            c.readAt?.let { put("readAt", it) }
                            put("readPercent", c.readPercent)
                            put("scrollOffset", c.scrollOffset)
                        },
                    )
                }
            })
            put("progress", buildJsonArray {
                progress.forEach { p ->
                    add(
                        buildJsonObject {
                            put("seriesId", p.seriesId)
                            put("chapter", p.chapter)
                            put("offsetPx", p.offsetPx)
                            put("percent", p.percent)
                            put("updatedAt", p.updatedAt)
                        },
                    )
                }
            })
            put("readerSettings", buildJsonObject {
                put("width", reader.width.name)
                put("pageGapDp", reader.pageGapDp)
                put("tapZones", reader.tapZones)
                put("volumeKeyScroll", reader.volumeKeyScroll)
                put("keepScreenOn", reader.keepScreenOn)
                put("dimmer", reader.dimmer)
                put("showProgressBar", reader.showProgressBar)
                put("readingMode", reader.readingMode.name)
                put("autoScrollSpeed", reader.autoScrollSpeed)
                put("smartAutoScroll", reader.smartAutoScroll)
                put("smartSkipMult", reader.smartScroll.skipMultiplier)
                put("smartArtMult", reader.smartScroll.artMultiplier)
                put("smartLightMult", reader.smartScroll.lightMultiplier)
                put("smartReadMult", reader.smartScroll.readMultiplier)
                put("smartFocusTop", reader.smartScroll.focusTopInset)
                put("smartFocusBottom", reader.smartScroll.focusBottomInset)
                put("smartShowFocusGuide", reader.smartScroll.showFocusGuide)
                put("smartDiscountSfx", reader.smartScroll.discountSfx)
                put("smartHoldToPause", reader.smartScroll.holdToPause)
                put("smartTransition", reader.smartScroll.transition.name)
                put("gazePauseEnabled", reader.smartScroll.gazePauseEnabled)
                put("gazeEngine", reader.smartScroll.gazeEngine.name)
                put("gazeAwayDelayMs", reader.smartScroll.gazeAwayDelayMs)
                put("gazeAngleThresholdDeg", reader.smartScroll.gazeAngleThresholdDeg)
                put("gazeEyeThreshold", reader.smartScroll.gazeEyeThreshold)
                put("gazePauseEyesClosed", reader.smartScroll.gazePauseEyesClosed)
                put("gazeScanRate", reader.smartScroll.gazeScanRate.name)
                put("gazeDarkRoomFallback", reader.smartScroll.gazeDarkRoomFallback)
                put("gazeLowBatteryPercent", reader.smartScroll.gazeLowBatteryPercent)
                put("eyeHeightPacingEnabled", reader.smartScroll.eyeHeightPacingEnabled)
                put("eyePacingStrength", reader.smartScroll.eyePacingStrength.name)
                put("gazeMicroRewindEnabled", reader.smartScroll.gazeMicroRewindEnabled)
                put("sleepDriftEnabled", reader.smartScroll.sleepDriftEnabled)
                put("sleepDriftSeconds", reader.smartScroll.sleepDriftSeconds)
                put("autoNextChapter", reader.autoNextChapter)
                put("preloadNextChapter", reader.preloadNextChapter)
                put("brightness", reader.brightness)
                put("colorFilter", reader.colorFilter.name)
                put("panelAmbilight", reader.panelAmbilight.name)
                put("cropMargins", reader.cropMargins)
                put("showPercentBadge", reader.showPercentBadge)
            })
            put("appSettings", buildJsonObject {
                put("checkNewChapters", app.checkNewChapters)
                put("smartSchedule", app.smartSchedule)
                put("checkIntervalHours", app.checkIntervalHours)
                put("checkWifiOnly", app.checkWifiOnly)
                put("autoDownloadEnabled", app.autoDownloadEnabled)
                put("autoDownloadAllFollowed", app.autoDownloadAllFollowed)
                put("autoDownloadWifiOnly", app.autoDownloadWifiOnly)
                put("notifyNewChapters", app.notifyNewChapters)
                put("notifyDownloads", app.notifyDownloads)
                put("autoDeleteAfterRead", app.autoDeleteAfterRead)
                put("keepLastDownloaded", app.keepLastDownloaded)
                put("onlineCacheCapMb", app.onlineCacheCapMb)
                put("notifySocialAlerts", app.notifySocialAlerts)
            })
        }
        return prettyJson.encodeToString(JsonObject.serializer(), root)
    }

    fun importJson(
        raw: String,
        store: LibraryStore,
        appPrefs: AppPrefs,
        readerPrefs: ReaderPrefs,
    ): BackupRestoreSummary {
        val root = prettyJson.parseToJsonElement(raw).jsonObject
        var seriesCount = 0
        var chapterCount = 0
        var progressCount = 0

        (root["series"] as? JsonArray)?.forEach { el ->
            val o = el as? JsonObject ?: return@forEach
            val id = o.long("id") ?: return@forEach
            val slug = o.str("slug") ?: return@forEach
            val title = o.str("title") ?: return@forEach
            store.upsertBackupSeries(
                SeriesRow(
                    id = id,
                    slug = slug,
                    title = title,
                    cover = o.str("cover").orEmpty(),
                    description = "",
                    status = o.str("status").orEmpty(),
                    type = o.str("type").orEmpty(),
                    author = "",
                    artist = "",
                    genres = emptyList(),
                    rating = o.dbl("rating") ?: 0.0,
                    chapterCount = o.int("chapterCount") ?: 0,
                    followed = o.bool("followed") ?: true,
                    addedAt = o.long("addedAt") ?: System.currentTimeMillis(),
                    refreshedAt = 0L,
                    autoDownload = o.bool("autoDownload") ?: false,
                    readingStatus = o.str("readingStatus") ?: ReadingStatus.Reading.key,
                ),
            )
            seriesCount++
        }

        (root["chapters"] as? JsonArray)?.forEach { el ->
            val o = el as? JsonObject ?: return@forEach
            val sid = o.long("seriesId") ?: return@forEach
            val num = o.dbl("number") ?: return@forEach
            store.restoreChapterProgress(
                seriesId = sid,
                number = num,
                isRead = o.bool("isRead") ?: false,
                readAt = o.long("readAt"),
                readPercent = o.int("readPercent") ?: 0,
                scrollOffset = o.int("scrollOffset") ?: 0,
            )
            chapterCount++
        }

        (root["progress"] as? JsonArray)?.forEach { el ->
            val o = el as? JsonObject ?: return@forEach
            val sid = o.long("seriesId") ?: return@forEach
            val ch = o.dbl("chapter") ?: return@forEach
            store.saveProgress(
                seriesId = sid,
                chapter = ch,
                offsetPx = o.int("offsetPx") ?: 0,
                percent = o.int("percent") ?: 0,
            )
            progressCount++
        }

        (root["readerSettings"] as? JsonObject)?.let { o ->
            readerPrefs.update { cur ->
                cur.copy(
                    width = ReadingWidth.entries.firstOrNull { it.name == o.str("width") } ?: cur.width,
                    pageGapDp = o.int("pageGapDp") ?: cur.pageGapDp,
                    tapZones = o.bool("tapZones") ?: cur.tapZones,
                    volumeKeyScroll = o.bool("volumeKeyScroll") ?: cur.volumeKeyScroll,
                    keepScreenOn = o.bool("keepScreenOn") ?: cur.keepScreenOn,
                    dimmer = o.dbl("dimmer")?.toFloat() ?: cur.dimmer,
                    showProgressBar = o.bool("showProgressBar") ?: cur.showProgressBar,
                    readingMode = ReadingMode.entries.firstOrNull { it.name == o.str("readingMode") } ?: cur.readingMode,
                    autoScrollSpeed = o.dbl("autoScrollSpeed")?.toFloat() ?: cur.autoScrollSpeed,
                    smartAutoScroll = o.bool("smartAutoScroll") ?: cur.smartAutoScroll,
                    smartScroll = cur.smartScroll.copy(
                        skipMultiplier = o.dbl("smartSkipMult")?.toFloat() ?: cur.smartScroll.skipMultiplier,
                        artMultiplier = o.dbl("smartArtMult")?.toFloat() ?: cur.smartScroll.artMultiplier,
                        lightMultiplier = o.dbl("smartLightMult")?.toFloat() ?: cur.smartScroll.lightMultiplier,
                        readMultiplier = o.dbl("smartReadMult")?.toFloat() ?: cur.smartScroll.readMultiplier,
                        focusTopInset = o.dbl("smartFocusTop")?.toFloat() ?: cur.smartScroll.focusTopInset,
                        focusBottomInset = o.dbl("smartFocusBottom")?.toFloat() ?: cur.smartScroll.focusBottomInset,
                        showFocusGuide = o.bool("smartShowFocusGuide") ?: cur.smartScroll.showFocusGuide,
                        discountSfx = o.bool("smartDiscountSfx") ?: cur.smartScroll.discountSfx,
                        holdToPause = o.bool("smartHoldToPause") ?: cur.smartScroll.holdToPause,
                        transition = SmartTransitionPace.entries.firstOrNull { it.name == o.str("smartTransition") }
                            ?: cur.smartScroll.transition,
                        gazePauseEnabled = o.bool("gazePauseEnabled") ?: cur.smartScroll.gazePauseEnabled,
                        gazeEngine = GazeEngine.entries.firstOrNull { it.name == o.str("gazeEngine") }
                            ?: cur.smartScroll.gazeEngine,
                        gazeAwayDelayMs = o.int("gazeAwayDelayMs") ?: cur.smartScroll.gazeAwayDelayMs,
                        gazeAngleThresholdDeg = o.int("gazeAngleThresholdDeg") ?: cur.smartScroll.gazeAngleThresholdDeg,
                        gazeEyeThreshold = o.dbl("gazeEyeThreshold")?.toFloat() ?: cur.smartScroll.gazeEyeThreshold,
                        gazePauseEyesClosed = o.bool("gazePauseEyesClosed") ?: cur.smartScroll.gazePauseEyesClosed,
                        gazeScanRate = GazeScanRate.entries.firstOrNull { it.name == o.str("gazeScanRate") }
                            ?: cur.smartScroll.gazeScanRate,
                        gazeDarkRoomFallback = o.bool("gazeDarkRoomFallback") ?: cur.smartScroll.gazeDarkRoomFallback,
                        gazeLowBatteryPercent = o.int("gazeLowBatteryPercent") ?: cur.smartScroll.gazeLowBatteryPercent,
                        eyeHeightPacingEnabled = o.bool("eyeHeightPacingEnabled") ?: cur.smartScroll.eyeHeightPacingEnabled,
                        eyePacingStrength = EyePacingStrength.entries.firstOrNull { it.name == o.str("eyePacingStrength") }
                            ?: cur.smartScroll.eyePacingStrength,
                        gazeMicroRewindEnabled = o.bool("gazeMicroRewindEnabled") ?: cur.smartScroll.gazeMicroRewindEnabled,
                        sleepDriftEnabled = o.bool("sleepDriftEnabled") ?: cur.smartScroll.sleepDriftEnabled,
                        sleepDriftSeconds = o.int("sleepDriftSeconds") ?: cur.smartScroll.sleepDriftSeconds,
                    ).coerced(),
                    autoNextChapter = o.bool("autoNextChapter") ?: cur.autoNextChapter,
                    preloadNextChapter = o.bool("preloadNextChapter") ?: cur.preloadNextChapter,
                    brightness = o.dbl("brightness")?.toFloat() ?: cur.brightness,
                    colorFilter = ColorFilterMode.entries.firstOrNull { it.name == o.str("colorFilter") } ?: cur.colorFilter,
                    panelAmbilight = AmbilightIntensity.entries.firstOrNull { it.name == o.str("panelAmbilight") }
                        ?: cur.panelAmbilight,
                    cropMargins = o.bool("cropMargins") ?: cur.cropMargins,
                    showPercentBadge = o.bool("showPercentBadge") ?: cur.showPercentBadge,
                )
            }
        }

        (root["appSettings"] as? JsonObject)?.let { o ->
            appPrefs.update { cur ->
                cur.copy(
                    checkNewChapters = o.bool("checkNewChapters") ?: cur.checkNewChapters,
                    smartSchedule = o.bool("smartSchedule") ?: cur.smartSchedule,
                    checkIntervalHours = o.int("checkIntervalHours") ?: cur.checkIntervalHours,
                    checkWifiOnly = o.bool("checkWifiOnly") ?: cur.checkWifiOnly,
                    autoDownloadEnabled = o.bool("autoDownloadEnabled") ?: cur.autoDownloadEnabled,
                    autoDownloadAllFollowed = o.bool("autoDownloadAllFollowed") ?: cur.autoDownloadAllFollowed,
                    autoDownloadWifiOnly = o.bool("autoDownloadWifiOnly") ?: cur.autoDownloadWifiOnly,
                    notifyNewChapters = o.bool("notifyNewChapters") ?: cur.notifyNewChapters,
                    notifyDownloads = o.bool("notifyDownloads") ?: cur.notifyDownloads,
                    autoDeleteAfterRead = o.bool("autoDeleteAfterRead") ?: cur.autoDeleteAfterRead,
                    keepLastDownloaded = o.int("keepLastDownloaded") ?: cur.keepLastDownloaded,
                    onlineCacheCapMb = o.int("onlineCacheCapMb") ?: cur.onlineCacheCapMb,
                    notifySocialAlerts = o.bool("notifySocialAlerts") ?: cur.notifySocialAlerts,
                )
            }
        }

        return BackupRestoreSummary(seriesCount, chapterCount, progressCount)
    }

    private fun JsonObject.str(key: String): String? = (this[key] as? JsonPrimitive)?.content
    private fun JsonObject.int(key: String): Int? = (this[key] as? JsonPrimitive)?.intOrNull
    private fun JsonObject.long(key: String): Long? = (this[key] as? JsonPrimitive)?.longOrNull
    private fun JsonObject.dbl(key: String): Double? = (this[key] as? JsonPrimitive)?.doubleOrNull
    private fun JsonObject.bool(key: String): Boolean? = (this[key] as? JsonPrimitive)?.booleanOrNull
}
