package com.tbse.threenews.domain

enum class NewsSource(
    val id: String,
    val displayName: String,
    val feedUrl: String,
) {
    BBC_NEWS(
        id = "bbc",
        displayName = "BBC News",
        feedUrl = "https://feeds.bbci.co.uk/news/rss.xml",
    ),
    ABC_NEWS(
        id = "abc",
        displayName = "ABC News",
        feedUrl = "https://abcnews.go.com/abcnews/topstories",
    ),
    SKY_NEWS(
        id = "sky",
        displayName = "Sky News",
        feedUrl = "https://feeds.skynews.com/feeds/rss/world.xml",
    ),
    ARS_TECHNICA(
        id = "ars_technica",
        displayName = "Ars Technica",
        feedUrl = "https://feeds.arstechnica.com/arstechnica/index",
    ),
    WIRED(
        id = "wired",
        displayName = "WIRED",
        feedUrl = "https://www.wired.com/feed/rss",
    );

    companion object {
        fun fromId(id: String?): NewsSource =
            entries.firstOrNull { it.id == id } ?: BBC_NEWS
    }
}
