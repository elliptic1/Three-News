package com.tbse.threenews.mysyncadapter;

/** One headline parsed from an outlet's RSS feed. */
public final class Story {
    public final String headline;
    public final String link;
    /** Feed-provided image URL, or null when the item has none. */
    public final String imageUrl;
    /** Publication time in epoch seconds (falls back to fetch time when the feed omits it). */
    public final long publishedSeconds;

    public Story(String headline, String link, String imageUrl, long publishedSeconds) {
        this.headline = headline;
        this.link = link;
        this.imageUrl = imageUrl;
        this.publishedSeconds = publishedSeconds;
    }
}
