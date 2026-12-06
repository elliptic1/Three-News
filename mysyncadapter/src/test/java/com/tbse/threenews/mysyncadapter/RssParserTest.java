package com.tbse.threenews.mysyncadapter;

import org.junit.Test;
import org.kxml2.io.KXmlParser;
import org.xmlpull.v1.XmlPullParserException;

import java.io.StringReader;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class RssParserTest {

    private static final long NOW = 1_700_000_000L;

    private static List<Story> parse(String xml, int max) throws Exception {
        return RssParser.parse(new KXmlParser(), new StringReader(xml), max, NOW);
    }

    private static String feed(String items) {
        return "<?xml version=\"1.0\" encoding=\"UTF-8\"?>"
                + "<rss version=\"2.0\" xmlns:media=\"http://search.yahoo.com/mrss/\"><channel>"
                + "<title>Feed</title><link>https://example.com/</link>" + items
                + "</channel></rss>";
    }

    @Test
    public void parsesItemsInFeedOrderWithLargestImage() throws Exception {
        final List<Story> s = parse(feed(
                "<item><title> First  story </title><link>https://example.com/1</link>"
                        + "<pubDate>Sat, 05 Dec 2026 12:00:00 GMT</pubDate>"
                        + "<media:thumbnail width=\"240\" url=\"https://img.example.com/small.jpg\"/>"
                        + "<media:thumbnail width=\"976\" url=\"https://img.example.com/big.jpg\"/></item>"
                        + "<item><title>Second</title><link>https://example.com/2</link>"
                        + "<pubDate>Sat, 05 Dec 2026 07:30:00 -0500</pubDate>"
                        + "<enclosure url=\"https://img.example.com/2.png\" type=\"image/png\"/></item>"), 10);
        assertEquals(2, s.size());
        assertEquals("First story", s.get(0).headline);
        assertEquals("https://example.com/1", s.get(0).link);
        assertEquals("https://img.example.com/big.jpg", s.get(0).imageUrl);
        assertEquals(1796472000L, s.get(0).publishedSeconds);
        assertEquals("https://img.example.com/2.png", s.get(1).imageUrl);
        assertEquals(1796473800L, s.get(1).publishedSeconds);
    }

    @Test
    public void skipsItemsWithoutTitleOrWebLinkAndDuplicates() throws Exception {
        final List<Story> s = parse(feed(
                "<item><title>No link</title></item>"
                        + "<item><title></title><link>https://example.com/empty</link></item>"
                        + "<item><title>Bad scheme</title><link>javascript:alert(1)</link></item>"
                        + "<item><title>Good</title><link>https://example.com/good</link></item>"
                        + "<item><title>Good</title><link>https://example.com/dupe</link></item>"), 10);
        assertEquals(1, s.size());
        assertEquals("https://example.com/good", s.get(0).link);
    }

    @Test
    public void missingImageAndDateUseFallbacks() throws Exception {
        final List<Story> s = parse(feed(
                "<item><title>Plain</title><link>https://example.com/p</link>"
                        + "<pubDate>not a date</pubDate>"
                        + "<enclosure url=\"https://cdn.example.com/clip.mp4\" type=\"video/mp4\"/></item>"), 10);
        assertEquals(1, s.size());
        assertNull(s.get(0).imageUrl);
        assertEquals(NOW, s.get(0).publishedSeconds);
    }

    @Test
    public void respectsMax() throws Exception {
        final StringBuilder items = new StringBuilder();
        for (int i = 0; i < 20; i++) {
            items.append("<item><title>T").append(i).append("</title><link>https://e.com/")
                    .append(i).append("</link></item>");
        }
        assertEquals(3, parse(feed(items.toString()), 3).size());
    }

    @Test
    public void emptyFeedGivesNoStories() throws Exception {
        assertTrue(parse(feed(""), 10).isEmpty());
    }

    @Test(expected = XmlPullParserException.class)
    public void malformedXmlThrows() throws Exception {
        parse("<html><body>Service unavailable<p></body>", 10);
    }

    @Test
    public void webUrlCheck() {
        assertTrue(RssParser.isWebUrl("https://a.b/c"));
        assertTrue(RssParser.isWebUrl("HTTP://a.b/c"));
        assertEquals(false, RssParser.isWebUrl("intent://x"));
        assertEquals(false, RssParser.isWebUrl(null));
    }
}
