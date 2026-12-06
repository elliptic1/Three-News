package com.tbse.threenews;

import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.text.format.DateUtils;
import android.widget.Toast;

final class StoryLinks {
    private StoryLinks() {
    }

    /** Opens the original article on the publisher's site in the user's browser. */
    static void open(Context context, String link) {
        if (link == null || !(link.startsWith("https://") || link.startsWith("http://"))) {
            return;
        }
        final Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(link))
                .addCategory(Intent.CATEGORY_BROWSABLE)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            context.startActivity(intent);
        } catch (ActivityNotFoundException e) {
            Toast.makeText(context, R.string.no_browser, Toast.LENGTH_LONG).show();
        }
    }

    /** "BBC News · 2 hours ago" */
    static String attribution(String sourceName, long publishedSeconds) {
        final CharSequence when = DateUtils.getRelativeTimeSpanString(publishedSeconds * 1000L,
                System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS);
        return sourceName + " · " + when;
    }
}
