package com.tbse.threenews.mysyncadapter;

import android.content.Context;

import androidx.preference.PreferenceManager;

/** Source slug / display name / feed URL lookups over the index-aligned resource arrays. */
public final class Sources {
    private Sources() {
    }

    /** The selected source slug, falling back to the default if the stored slug no longer exists. */
    public static String selectedSource(Context context) {
        final String def = context.getString(R.string.default_source);
        final String chosen = PreferenceManager.getDefaultSharedPreferences(context)
                .getString(context.getString(R.string.pref_news_source), def);
        return indexOf(context, chosen) >= 0 ? chosen : def;
    }

    public static String feedUrl(Context context, String source) {
        final String[] feeds = context.getResources().getStringArray(R.array.newsfeeds);
        final int i = indexOf(context, source);
        return i >= 0 && i < feeds.length ? feeds[i] : null;
    }

    /** Plain-text attribution name for a source slug (e.g. "BBC News"). */
    public static String displayName(Context context, String source) {
        final String[] names = context.getResources().getStringArray(R.array.newssourcesnames);
        final int i = indexOf(context, source);
        return i >= 0 && i < names.length ? names[i] : (source == null ? "" : source);
    }

    private static int indexOf(Context context, String source) {
        final String[] sources = context.getResources().getStringArray(R.array.newssources);
        for (int i = 0; i < sources.length; i++) {
            if (sources[i].equals(source)) {
                return i;
            }
        }
        return -1;
    }
}
