package com.tbse.threenews;

import android.content.Context;
import android.os.Bundle;

import com.google.firebase.analytics.FirebaseAnalytics;
import com.tbse.threenews.mysyncadapter.Sources;

final class UsageAnalytics {
    private UsageAnalytics() {}

    static void screen(Context context, String name, String screenClass) {
        final Bundle params = new Bundle();
        params.putString(FirebaseAnalytics.Param.SCREEN_NAME, name);
        params.putString(FirebaseAnalytics.Param.SCREEN_CLASS, screenClass);
        FirebaseAnalytics.getInstance(context).logEvent(FirebaseAnalytics.Event.SCREEN_VIEW, params);
    }

    static void sourceEvent(Context context, String name, String source) {
        final Bundle params = new Bundle();
        if (Sources.feedUrl(context, source) != null) {
            params.putString(FirebaseAnalytics.Param.SOURCE, source);
        }
        FirebaseAnalytics.getInstance(context).logEvent(name, params);
    }

    static void event(Context context, String name) {
        FirebaseAnalytics.getInstance(context).logEvent(name, null);
    }
}
