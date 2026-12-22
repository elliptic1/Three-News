// Keep the component name so existing home screen widgets survive app updates.
package com.tbse.threenews

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.tbse.threenews.domain.NewsSource
import com.tbse.threenews.domain.NewsStory
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class MyAppWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val pending = goAsync()
        val app = context.applicationContext as ThreeNewsApplication
        app.appScope.launch {
            try {
                render(app, manager, ids)
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val EXTRA_FROM_WIDGET = "com.tbse.threenews.EXTRA_FROM_WIDGET"

        suspend fun updateAllWidgets(app: ThreeNewsApplication) {
            val manager = AppWidgetManager.getInstance(app)
            val ids = manager.getAppWidgetIds(ComponentName(app, MyAppWidget::class.java))
            if (ids.isNotEmpty()) render(app, manager, ids)
        }

        private suspend fun render(app: ThreeNewsApplication, manager: AppWidgetManager, ids: IntArray) {
            val source = app.container.settingsRepository.settings.first().source
            val story = app.container.newsRepository.getCached(source)?.stories?.firstOrNull()
            manager.updateAppWidget(ids, views(app, source, story))
        }

        private fun views(context: Context, source: NewsSource, story: NewsStory?) =
            RemoteViews(context.packageName, R.layout.appwidget).apply {
                setTextViewText(R.id.widget_source, source.displayName)
                setTextViewText(R.id.widget_headline, story?.title ?: context.getString(R.string.widget_placeholder))
                val launch = Intent(context, MainNewsActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                    .putExtra(EXTRA_FROM_WIDGET, true)
                setOnClickPendingIntent(
                    R.id.widget_root,
                    PendingIntent.getActivity(context, 0, launch, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE),
                )
            }
    }
}
