package com.tbse.threenews.mysyncadapter;

import org.joda.time.format.DateTimeFormat;
import org.joda.time.format.DateTimeFormatter;
import org.xmlpull.v1.XmlPullParser;
import org.xmlpull.v1.XmlPullParserException;

import java.io.IOException;
import java.io.Reader;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Parses an RSS 2.0 feed into {@link Story} items, in feed (editorial) order.
 * Only the headline, link, image and date are kept: the app never shows article text.
 */
public final class RssParser {

    // RSS pubDate is RFC-822; feeds use either a zone name ("GMT") or a numeric offset ("+0000").
    private static final DateTimeFormatter RSS_DATE_ZONE =
            DateTimeFormat.forPattern("EEE, dd MMM yyyy HH:mm:ss zzz").withLocale(Locale.ENGLISH);
    private static final DateTimeFormatter RSS_DATE_OFFSET =
            DateTimeFormat.forPattern("EEE, dd MMM yyyy HH:mm:ss Z").withLocale(Locale.ENGLISH);

    private RssParser() {
    }

    /**
     * @param parser   a fresh pull parser (namespace processing is switched off here so prefixed
     *                 names like "media:thumbnail" are seen as-is; android.util.Xml turns it on)
     * @param input    the feed XML
     * @param max      maximum number of stories to return
     * @param nowSeconds fallback timestamp for items without a parseable pubDate
     */
    public static List<Story> parse(XmlPullParser parser, Reader input, int max, long nowSeconds)
            throws XmlPullParserException, IOException {
        parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false);
        parser.setInput(input);
        final List<Story> stories = new ArrayList<>();
        final Set<String> seen = new HashSet<>();

        boolean inItem = false;
        String title = null, link = null, pubDate = null, image = null;
        int imageWidth = -1;
        int event = parser.getEventType();
        while (event != XmlPullParser.END_DOCUMENT && stories.size() < max) {
            if (event == XmlPullParser.START_TAG) {
                final String name = parser.getName();
                if ("item".equals(name)) {
                    inItem = true;
                    title = link = pubDate = image = null;
                    imageWidth = -1;
                } else if (inItem && "title".equals(name)) {
                    title = parser.nextText();
                } else if (inItem && "link".equals(name)) {
                    link = parser.nextText();
                } else if (inItem && "pubDate".equals(name)) {
                    pubDate = parser.nextText();
                } else if (inItem && ("media:content".equals(name)
                        || "media:thumbnail".equals(name) || "enclosure".equals(name))) {
                    final String url = parser.getAttributeValue(null, "url");
                    if (isImageCandidate(url, parser.getAttributeValue(null, "type"))) {
                        final int w = parseIntOrZero(parser.getAttributeValue(null, "width"));
                        // Keep the largest image so it looks decent when cropped to the pane.
                        if (image == null || w > imageWidth) {
                            image = url.trim();
                            imageWidth = w;
                        }
                    }
                }
            } else if (event == XmlPullParser.END_TAG && "item".equals(parser.getName())) {
                inItem = false;
                final String headline = clean(title);
                final String url = clean(link);
                if (headline != null && isWebUrl(url) && seen.add(headline)) {
                    stories.add(new Story(headline, url, isWebUrl(image) ? largerImage(image) : null,
                            parsePubDateSeconds(pubDate, nowSeconds)));
                }
            }
            event = parser.next();
        }
        return stories;
    }

    /** BBC feeds list 240px thumbnails; the same image is served at 976px, which suits the panes. */
    static String largerImage(String url) {
        if (url.startsWith("https://ichef.bbci.co.uk/") && url.contains("/standard/240/")) {
            return url.replace("/standard/240/", "/standard/976/");
        }
        return url;
    }

    static boolean isWebUrl(String url) {
        if (url == null) {
            return false;
        }
        final String lower = url.toLowerCase(Locale.US);
        return lower.startsWith("https://") || lower.startsWith("http://");
    }

    private static String clean(String s) {
        if (s == null) {
            return null;
        }
        final String t = s.replaceAll("\\s+", " ").trim();
        return t.isEmpty() ? null : t;
    }

    private static boolean isImageCandidate(String url, String type) {
        if (url == null || url.trim().isEmpty()) {
            return false;
        }
        if (type != null) {
            return type.startsWith("image");
        }
        // media:content / media:thumbnail without a type are images in these feeds; skip obvious
        // audio/video files.
        final String lower = url.toLowerCase(Locale.US);
        return !(lower.contains(".mp4") || lower.contains(".mp3") || lower.contains(".m3u8")
                || lower.contains(".mov"));
    }

    private static int parseIntOrZero(String s) {
        try {
            return s == null ? 0 : Integer.parseInt(s.trim());
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    static long parsePubDateSeconds(String pubDate, long fallbackSeconds) {
        if (pubDate != null) {
            final String p = pubDate.trim();
            try {
                return RSS_DATE_ZONE.parseDateTime(p).getMillis() / 1000;
            } catch (Exception ignored) {
                try {
                    return RSS_DATE_OFFSET.parseDateTime(p).getMillis() / 1000;
                } catch (Exception ignored2) {
                    // fall through
                }
            }
        }
        return fallbackSeconds;
    }
}
