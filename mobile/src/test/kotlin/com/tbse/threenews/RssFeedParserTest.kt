package com.tbse.threenews

import com.tbse.threenews.data.RssFeedParser
import com.tbse.threenews.domain.NewsSource
import org.junit.Assert.assertEquals
import java.time.Instant
import org.junit.Assert.assertNull
import org.junit.Test
import org.kxml2.io.KXmlParser

class RssFeedParserTest {

    private val parser = RssFeedParser(::KXmlParser)

    @Test
    fun parsesMediaThumbnailContentEnclosureAndHtmlFallbackTopThree() {
        val xml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <rss version="2.0" xmlns:media="http://search.yahoo.com/mrss/" xmlns:content="http://purl.org/rss/1.0/modules/content/">
              <channel>
                <title>BBC News</title>
                <item>
                  <title>Lead &amp; Breaking: Orbit Mission</title>
                  <link>https://example.com/1</link>
                  <pubDate>Mon, 21 Dec 2026 08:00:00 GMT</pubDate>
                  <media:thumbnail url="https://ichef.bbci.co.uk/small.jpg" width="320" />
                  <media:content url="https://ichef.bbci.co.uk/large.jpg" width="1024" medium="image" />
                </item>
                <item>
                  <title>Second Story</title>
                  <link>https://example.com/2</link>
                  <pubDate>Mon, 21 Dec 2026 07:30:00 +0000</pubDate>
                  <enclosure url="https://cdn.example.com/enc.jpg" type="image/jpeg" />
                </item>
                <item>
                  <title>Third Story</title>
                  <link>https://example.com/3</link>
                  <pubDate>2026-12-21T06:45:00Z</pubDate>
                  <description><![CDATA[<p>Summary</p><img src="https://cdn.example.com/inline.png" />]]></description>
                </item>
                <item>
                  <title>Fourth Story Ignored</title>
                  <link>https://example.com/4</link>
                  <pubDate>Mon, 21 Dec 2026 05:00:00 GMT</pubDate>
                </item>
              </channel>
            </rss>
        """.trimIndent()

        val stories = parser.parse(xml, NewsSource.BBC_NEWS, maxStories = 3)
        assertEquals(3, stories.size)

        assertEquals("Lead & Breaking: Orbit Mission", stories[0].title)
        assertEquals("https://ichef.bbci.co.uk/large.jpg", stories[0].imageUrl)
        assertEquals("bbc", stories[0].sourceId)
        assertEquals("BBC News", stories[0].sourceName)
        assertEquals(Instant.parse("2026-12-21T08:00:00Z").toEpochMilli(), stories[0].publishedAtEpochMs)

        assertEquals("https://cdn.example.com/enc.jpg", stories[1].imageUrl)
        assertEquals(Instant.parse("2026-12-21T07:30:00Z").toEpochMilli(), stories[1].publishedAtEpochMs)

        assertEquals("https://cdn.example.com/inline.png", stories[2].imageUrl)
        assertEquals(Instant.parse("2026-12-21T06:45:00Z").toEpochMilli(), stories[2].publishedAtEpochMs)
    }

    @Test
    fun readsNestedMediaAndDublinCoreDatesAndSkipsDuplicateOrInvalidLinks() {
        val stories = parser.parse(
            """
            <rss xmlns:media="http://search.yahoo.com/mrss/"
                 xmlns:dc="http://purl.org/dc/elements/1.1/"
                 xmlns:content="http://purl.org/rss/1.0/modules/content/">
              <channel>
                <item><title>Invalid</title><link>javascript:alert(0)</link></item>
                <item>
                  <title><![CDATA[World &mdash; &#x1F30D;]]></title>
                  <link>https://example.com/a</link>
                  <dc:date>2026-12-21T08:00:00+02:00</dc:date>
                  <media:group>
                    <media:content url="https://example.com/video.mp4" type="video/mp4" />
                    <media:thumbnail url="//example.com/thumb.jpg" />
                  </media:group>
                </item>
                <item><title>Duplicate</title><link>https://example.com/a</link></item>
                <item>
                  <title>HTML image</title><link>https://example.com/b</link>
                  <content:encoded><![CDATA[<img data-src="ignored" src='/photo?id=3&amp;size=large'>]]></content:encoded>
                </item>
              </channel>
            </rss>
            """.trimIndent(),
            NewsSource.ARS_TECHNICA,
        )
        assertEquals(listOf("World — 🌍", "HTML image"), stories.map { it.title })
        assertEquals("https://example.com/thumb.jpg", stories[0].imageUrl)
        assertEquals(Instant.parse("2026-12-21T06:00:00Z").toEpochMilli(), stories[0].publishedAtEpochMs)
        assertEquals("https://feeds.arstechnica.com/photo?id=3&size=large", stories[1].imageUrl)
        assertNull(stories[1].publishedAtEpochMs)
    }

    @Test
    fun skipsArticleLinksWithNonWebSchemes() {
        val stories = parser.parse(
            """
            <rss><channel>
              <item><title>Script URI</title><link>javascript:void(0)</link></item>
              <item><title>Intent URI</title><link>intent:example</link></item>
              <item><title>Telephone URI</title><link>tel:5550100</link></item>
              <item><title>Article</title><link>https://example.com/news</link></item>
            </channel></rss>
            """.trimIndent(),
            NewsSource.BBC_NEWS,
        )

        assertEquals(listOf("https://example.com/news"), stories.map { it.link })
    }

    @Test
    fun atomChoosesAlternateArticleAndUpdatedTimestamp() {
        val story = parser.parse(
            """
            <feed xmlns="http://www.w3.org/2005/Atom">
              <entry>
                <title>Article</title>
                <link rel="self" href="/entry.xml" />
                <link rel="enclosure" type="image/jpeg" href="/photo.jpg" />
                <link rel="alternate" href="/article" />
                <updated>2026-12-21T08:00:00Z</updated>
              </entry>
            </feed>
            """.trimIndent(),
            NewsSource.WIRED,
        ).single()

        assertEquals("https://www.wired.com/article", story.link)
        assertEquals("https://www.wired.com/photo.jpg", story.imageUrl)
        assertEquals(Instant.parse("2026-12-21T08:00:00Z").toEpochMilli(), story.publishedAtEpochMs)
    }

    @Test
    fun preservesAllFiveNewsSourceUrls() {
        assertEquals(
            listOf(
                "https://feeds.bbci.co.uk/news/rss.xml",
                "https://abcnews.go.com/abcnews/topstories",
                "https://feeds.skynews.com/feeds/rss/world.xml",
                "https://feeds.arstechnica.com/arstechnica/index",
                "https://www.wired.com/feed/rss",
            ),
            NewsSource.entries.map(NewsSource::feedUrl),
        )
    }
}
