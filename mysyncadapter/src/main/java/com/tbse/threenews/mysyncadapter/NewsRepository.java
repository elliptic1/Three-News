package com.tbse.threenews.mysyncadapter;

import android.content.ContentValues;
import android.content.Context;
import android.content.SharedPreferences;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.util.Log;
import android.util.Xml;

import androidx.preference.PreferenceManager;

import org.xmlpull.v1.XmlPullParser;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.StringReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static com.tbse.threenews.mysyncadapter.MyContentProvider.CONTENT_URI;
import static com.tbse.threenews.mysyncadapter.MyContentProvider.DATE;
import static com.tbse.threenews.mysyncadapter.MyContentProvider.HEADLINE;
import static com.tbse.threenews.mysyncadapter.MyContentProvider.IMG;
import static com.tbse.threenews.mysyncadapter.MyContentProvider.LINK;
import static com.tbse.threenews.mysyncadapter.MyContentProvider.SOURCE;

/**
 * Fetches the chosen outlet's RSS feed and replaces the stored stories. Blocking: call it from a
 * background thread (NewsRefreshWorker). On any failure the previously stored stories are kept.
 */
public final class NewsRepository {

    private static final String TAG = "NewsRepository";
    private static final int MAX_STORIES = 10;
    private static final int MAX_BYTES = 3 * 1024 * 1024;

    public static final String PREF_LAST_STATUS = "last_refresh_status";
    public static final String PREF_LAST_SUCCESS = "last_refresh_success_millis";

    public enum Status { OK, OFFLINE, MOBILE_DATA_OFF, NO_STORIES, ERROR }

    private NewsRepository() {
    }

    public static Status refresh(Context context) {
        final Status status = doRefresh(context.getApplicationContext());
        final SharedPreferences.Editor e = prefs(context).edit().putString(PREF_LAST_STATUS, status.name());
        if (status == Status.OK) {
            e.putLong(PREF_LAST_SUCCESS, System.currentTimeMillis());
        }
        e.apply();
        return status;
    }

    public static Status lastStatus(Context context) {
        try {
            return Status.valueOf(prefs(context).getString(PREF_LAST_STATUS, Status.OK.name()));
        } catch (IllegalArgumentException e) {
            return Status.OK;
        }
    }

    private static Status doRefresh(Context context) {
        if (!isOnline(context)) {
            return Status.OFFLINE;
        }
        if (!shouldGetNews(context)) {
            return Status.MOBILE_DATA_OFF;
        }
        final String source = Sources.selectedSource(context);
        final String url = Sources.feedUrl(context, source);
        if (url == null) {
            return Status.ERROR;
        }
        try {
            final String xml = download(url);
            final XmlPullParser parser = Xml.newPullParser();
            final List<Story> stories = RssParser.parse(parser, new StringReader(xml),
                    MAX_STORIES, System.currentTimeMillis() / 1000);
            if (stories.isEmpty()) {
                return Status.NO_STORIES;
            }
            final ContentValues[] rows = new ContentValues[stories.size()];
            for (int i = 0; i < rows.length; i++) {
                final Story s = stories.get(i);
                final ContentValues cv = new ContentValues();
                cv.put(IMG, s.imageUrl);
                cv.put(HEADLINE, s.headline);
                cv.put(SOURCE, source);
                cv.put(LINK, s.link);
                cv.put(DATE, s.publishedSeconds);
                rows[i] = cv;
            }
            // bulkInsert on CONTENT_URI atomically replaces all stored stories.
            context.getContentResolver().bulkInsert(CONTENT_URI, rows);
            Log.d(TAG, "stored " + rows.length + " stories from " + source);
            return Status.OK;
        } catch (IOException e) {
            Log.w(TAG, "feed download failed: " + e);
            return Status.ERROR;
        } catch (Exception e) {
            Log.w(TAG, "feed parse failed", e);
            return Status.ERROR;
        }
    }

    private static String download(String url) throws IOException {
        HttpURLConnection conn = null;
        try {
            conn = (HttpURLConnection) new URL(url).openConnection();
            conn.setConnectTimeout(15000);
            conn.setReadTimeout(20000);
            conn.setInstanceFollowRedirects(true);
            conn.setRequestProperty("User-Agent", "ThreeNews/1.0 (Android RSS reader)");
            conn.setRequestProperty("Accept", "application/rss+xml, application/xml, text/xml");
            final int code = conn.getResponseCode();
            if (code != HttpURLConnection.HTTP_OK) {
                throw new IOException("HTTP " + code);
            }
            try (InputStream in = conn.getInputStream();
                 BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
                final StringBuilder sb = new StringBuilder();
                final char[] buf = new char[8192];
                int n;
                while ((n = r.read(buf)) != -1) {
                    sb.append(buf, 0, n);
                    if (sb.length() > MAX_BYTES) {
                        throw new IOException("feed too large");
                    }
                }
                return sb.toString();
            }
        } finally {
            if (conn != null) {
                conn.disconnect();
            }
        }
    }

    public static boolean isOnline(Context context) {
        final NetworkCapabilities caps = activeCaps(context);
        return caps != null && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET);
    }

    /** True unless the user turned off mobile data use and the active network is metered. */
    public static boolean shouldGetNews(Context context) {
        if (allowMobileData(context)) {
            return true;
        }
        final NetworkCapabilities caps = activeCaps(context);
        return caps != null && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED);
    }

    public static boolean allowMobileData(Context context) {
        return prefs(context).getBoolean(context.getString(R.string.pref_allow_mobile_data), true);
    }

    private static NetworkCapabilities activeCaps(Context context) {
        final ConnectivityManager cm =
                (ConnectivityManager) context.getSystemService(Context.CONNECTIVITY_SERVICE);
        if (cm == null) {
            return null;
        }
        final Network network = cm.getActiveNetwork();
        return network == null ? null : cm.getNetworkCapabilities(network);
    }

    private static SharedPreferences prefs(Context context) {
        return PreferenceManager.getDefaultSharedPreferences(context);
    }
}
