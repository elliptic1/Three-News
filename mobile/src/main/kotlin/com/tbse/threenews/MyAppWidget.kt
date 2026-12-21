package com.tbse.threenews

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.tbse.threenews.data.NewsCache
import java.io.File

class MyAppWidget : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
    ) {
        for (appWidgetId in appWidgetIds) {
            updateWidget(context, appWidgetManager, appWidgetId)
        }
    }

    companion object {
        const val EXTRA_FROM_WIDGET = "com.tbse.threenews.EXTRA_FROM_WIDGET"
        const val EXTRA_STORY_URL = "com.tbse.threenews.EXTRA_STORY_URL"

        fun updateAllWidgets(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, MyAppWidget::class.java))
            if (ids.isEmpty()) return
            for (id in ids) {
                updateWidget(context, manager, id)
            }
        }

        private fun updateWidget(
            context: Context,
            manager: AppWidgetManager,
            appWidgetId: Int,
        ) {
            val cache = NewsCache(File(context.filesDir, "news_cache"))
            val topStory = cache.readLatest()?.stories?.firstOrNull()

            val views = RemoteViews(context.packageName, R.layout.appwidget)
            views.setTextViewText(
                R.id.widget_source,
                topStory?.sourceName ?: context.getString(R.string.app_name),
            )
            views.setTextViewText(
                R.id.widget_headline,
                topStory?.title ?: context.getString(R.string.widget_placeholder),
            )

            val launchIntent = Intent(context, MainNewsActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(EXTRA_FROM_WIDGET, true)
                if (!topStory?.link.isNullOrBlank()) {
                    putExtra(EXTRA_STORY_URL, topStory?.link)
                }
            }
            val pendingIntent = PendingIntent.getActivity(
                context,
                appWidgetId,
                launchIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            views.setOnClickPendingIntent(R.id.widget_root, pendingIntent)
            manager.updateAppWidget(appWidgetId, views)
        }
    }
}
