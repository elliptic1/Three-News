package com.tbse.threenews;

import java.util.concurrent.TimeUnit;

/** Preference keys and parsing shared by the settings screen and ambient display. */
final class NewsSettings {
    static final String KEEP_SCREEN_ON = "keep_screen_on";
    static final String IMMERSIVE = "immersive";
    static final String HIDE_MENU = "hide_news_menu";
    static final String AUTO_HIDE_MENU = "auto_hide_news_menu";
    static final String PHOTO_TRANSITION = "photo_transition";
    static final String PHOTO_MOTION = "photo_motion";
    static final String PHOTO_SCALE = "photo_scale";
    static final String HEADLINE_SIZE = "headline_size";
    static final String SHOW_OUTLET = "show_outlet";
    static final String SHOW_STORY_AGE = "show_story_age";
    static final String CAPTION_SCRIM = "caption_scrim";
    static final String REFRESH_INTERVAL = "foreground_refresh_interval";
    static final String NIGHT_DIM = "night_dim";
    static final String NIGHT_START = "night_start";
    static final String NIGHT_END = "night_end";

    private NewsSettings() {
    }

    static long refreshIntervalMillis(String value) {
        final int minutes = switch (value == null ? "" : value) {
            case "15" -> 15;
            case "30" -> 30;
            case "60" -> 60;
            default -> 5;
        };
        return TimeUnit.MINUTES.toMillis(minutes);
    }

    static int hour(String value, int fallback) {
        if (value != null) {
            try {
                final int hour = Integer.parseInt(value);
                if (hour >= 0 && hour < 24) {
                    return hour;
                }
            } catch (NumberFormatException ignored) {
                // Use the default for an invalid stored value.
            }
        }
        return fallback;
    }

    /** Start inclusive, end exclusive. Equal times define an empty window. */
    static boolean isNightHour(int hour, int start, int end) {
        return start <= end ? hour >= start && hour < end : hour >= start || hour < end;
    }
}
