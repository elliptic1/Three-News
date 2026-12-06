package com.tbse.threenews;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.database.Cursor;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.widget.RemoteViews;

import com.squareup.picasso.Picasso;
import com.tbse.threenews.mysyncadapter.Sources;

import static com.tbse.threenews.mysyncadapter.MyContentProvider.CONTENT_URI;
import static com.tbse.threenews.mysyncadapter.MyContentProvider.DATE;
import static com.tbse.threenews.mysyncadapter.MyContentProvider.HEADLINE;
import static com.tbse.threenews.mysyncadapter.MyContentProvider.IMG;
import static com.tbse.threenews.mysyncadapter.MyContentProvider.LINK;
import static com.tbse.threenews.mysyncadapter.MyContentProvider.PROJECTION;
import static com.tbse.threenews.mysyncadapter.MyContentProvider.SOURCE;
import static com.tbse.threenews.mysyncadapter.MyContentProvider._ID;

/** Home-screen widget showing the top headline; tap opens the article on the publisher's site. */
public class MyAppWidget extends AppWidgetProvider {

    @Override
    public void onEnabled(Context context) {
        UsageAnalytics.event(context, "widget_added");
        RefreshScheduler.schedulePeriodic(context);
        RefreshScheduler.refreshNow(context);
    }

    @Override
    public void onUpdate(Context context, AppWidgetManager manager, int[] appWidgetIds) {
        render(context, manager, appWidgetIds);
    }

    /** Re-render every placed widget from the stored stories. Safe to call from any thread. */
    static void updateAll(Context context) {
        final AppWidgetManager manager = AppWidgetManager.getInstance(context);
        final int[] ids = manager.getAppWidgetIds(new ComponentName(context, MyAppWidget.class));
        if (ids != null && ids.length > 0) {
            render(context, manager, ids);
        }
    }

    private static void render(Context context, AppWidgetManager manager, int[] ids) {
        String headline = null, link = null, img = null, attribution = null;
        try (Cursor c = context.getContentResolver().query(CONTENT_URI, PROJECTION, null, null, _ID + " ASC")) {
            if (c != null && c.moveToFirst()) {
                headline = c.getString(c.getColumnIndexOrThrow(HEADLINE));
                link = c.getString(c.getColumnIndexOrThrow(LINK));
                img = c.getString(c.getColumnIndexOrThrow(IMG));
                attribution = StoryLinks.attribution(
                        Sources.displayName(context, c.getString(c.getColumnIndexOrThrow(SOURCE))),
                        c.getLong(c.getColumnIndexOrThrow(DATE)));
            }
        }

        final RemoteViews views = new RemoteViews(context.getPackageName(), R.layout.appwidget);
        final Intent click;
        if (headline != null) {
            views.setTextViewText(R.id.headline, headline);
            views.setTextViewText(R.id.source_line, attribution);
            click = new Intent(Intent.ACTION_VIEW, Uri.parse(link)).addCategory(Intent.CATEGORY_BROWSABLE);
        } else {
            views.setTextViewText(R.id.headline, context.getString(R.string.widget_empty));
            views.setTextViewText(R.id.source_line, context.getString(R.string.app_name));
            click = new Intent(context, MainNewsActivity.class);
        }
        views.setOnClickPendingIntent(R.id.widget_root, PendingIntent.getActivity(context, 0, click,
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT));
        views.setImageViewResource(R.id.main_image, R.drawable.loading);
        manager.updateAppWidget(ids, views);

        if (img != null && !img.isEmpty()) {
            final String url = img;
            // Picasso's RemoteViews target must be used on the main thread.
            new Handler(Looper.getMainLooper()).post(() -> Picasso.get().load(url)
                    .resize(640, 360).centerCrop().into(views, R.id.main_image, ids));
        }
    }
}
