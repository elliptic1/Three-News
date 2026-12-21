package com.tbse.threenews

import com.tbse.threenews.data.RssFeedParser
import com.tbse.threenews.domain.NewsSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RssFeedParserTest {

    private val parser = RssFeedParser()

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
        assertNotNull(stories[0].publishedAtEpochMs)

        assertEquals("https://cdn.example.com/enc.jpg", stories[1].imageUrl)
        assertNotNull(stories[1].publishedAtEpochMs)

        assertEquals("https://cdn.example.com/inline.png", stories[2].imageUrl)
        assertNotNull(stories[2].publishedAtEpochMs)
    }

    @Test
    fun preservesAllFiveNewsSourceUrls() {
        assertEquals(5, NewsSource.entries.size)
        assertTrue(NewsSource.BBC_NEWS.feedUrl.contains("feeds.bbci.co.uk"))
        assertTrue(NewsSource.ABC_NEWS.feedUrl.contains("abcnews.go.com"))
        assertTrue(NewsSource.SKY_NEWS.feedUrl.contains("feeds.skynews.com"))
        assertTrue(NewsSource.ARS_TECHNICA.feedUrl.contains("feeds.arstechnica.com"))
        assertTrue(NewsSource.WIRED.feedUrl.contains("wired.com"))
    }
}
