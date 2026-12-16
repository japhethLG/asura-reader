package app.asura.reader.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.view.View
import android.widget.RemoteViews
import app.asura.reader.MainActivity
import app.asura.reader.R
import app.asura.reader.data.Graph
import app.asura.reader.data.remote.chapterKey
import app.asura.reader.data.work.AppNotifications

/**
 * Compact dark home-screen widget displaying up to 3 recently read / updated series
 * with live chapter read percentages and tap-to-resume deep linking.
 */
class AsuraWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
    ) {
        for (id in appWidgetIds) {
            updateWidget(context, appWidgetManager, id)
        }
    }

    companion object {
        fun requestUpdate(context: Context) {
            runCatching {
                val manager = AppWidgetManager.getInstance(context)
                val ids = manager.getAppWidgetIds(ComponentName(context, AsuraWidgetProvider::class.java))
                if (ids.isEmpty()) return
                for (id in ids) {
                    updateWidget(context, manager, id)
                }
            }
        }

        private fun updateWidget(
            context: Context,
            manager: AppWidgetManager,
            widgetId: Int,
        ) {
            val views = RemoteViews(context.packageName, R.layout.widget_continue_reading)

            val openAppIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val openAppPending = PendingIntent.getActivity(
                context,
                widgetId,
                openAppIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            views.setOnClickPendingIntent(R.id.widget_root, openAppPending)

            val recent = runCatching {
                Graph.store.recentReading(3).ifEmpty { Graph.store.libraryItems().take(3) }
            }.getOrDefault(emptyList())

            val slots = listOf(
                Triple(R.id.widget_row_1, R.id.widget_title_1, R.id.widget_meta_1),
                Triple(R.id.widget_row_2, R.id.widget_title_2, R.id.widget_meta_2),
                Triple(R.id.widget_row_3, R.id.widget_title_3, R.id.widget_meta_3),
            )

            if (recent.isEmpty()) {
                views.setViewVisibility(R.id.widget_empty, View.VISIBLE)
                slots.forEach { (rowId, _, _) -> views.setViewVisibility(rowId, View.GONE) }
            } else {
                views.setViewVisibility(R.id.widget_empty, View.GONE)
                slots.forEachIndexed { idx, (rowId, titleId, metaId) ->
                    val item = recent.getOrNull(idx)
                    if (item == null) {
                        views.setViewVisibility(rowId, View.GONE)
                    } else {
                        views.setViewVisibility(rowId, View.VISIBLE)
                        views.setTextViewText(titleId, item.series.title)
                        val meta = buildString {
                            val ch = item.readChapter
                            if (ch != null) {
                                append("Ch. ").append(ch.chapterKey())
                                if (item.readPercent in 1..99) append(" · ").append(item.readPercent).append("% read")
                            } else {
                                append("${item.series.chapterCount} chapters")
                            }
                            if (item.unreadChapters > 0) {
                                append(" · ").append(item.unreadChapters).append(" new")
                            }
                        }
                        views.setTextViewText(metaId, meta)

                        val rowIntent = Intent(context, MainActivity::class.java).apply {
                            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                            putExtra(AppNotifications.EXTRA_SERIES_ID, item.series.id)
                            item.readChapter?.let { putExtra(AppNotifications.EXTRA_CHAPTER_NUMBER, it) }
                        }
                        val rowPending = PendingIntent.getActivity(
                            context,
                            widgetId * 10 + idx + 1,
                            rowIntent,
                            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                        )
                        views.setOnClickPendingIntent(rowId, rowPending)
                    }
                }
            }

            manager.updateAppWidget(widgetId, views)
        }
    }
}
