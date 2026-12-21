import XCTest
@testable import ThreeNews

final class RSSParserTests: XCTestCase {
    func testBBCPicksLargestThumbnailAndUpgradesHTTP() throws {
        let stories = try parse(.bbc, """
        <item><title>First &amp; second</title><link>https://www.bbc.com/news/1</link>
          <pubDate>Mon, 21 Dec 2026 12:30:00 GMT</pubDate>
          <media:thumbnail width="144" url="http://ichef.bbci.co.uk/news/144/story.jpg"/>
          <media:thumbnail width="1024" url="https://ichef.bbci.co.uk/news/1024/story.jpg"/>
        </item>
        """)
        XCTAssertEqual(stories[0].title, "First & second")
        XCTAssertEqual(stories[0].date, Date(timeIntervalSince1970: 1_797_856_200))
        XCTAssertEqual(stories[0].images.map(\.absoluteString), [
            "https://ichef.bbci.co.uk/news/1024/story.jpg", "https://ichef.bbci.co.uk/news/144/story.jpg"
        ])
    }

    func testBBCPrefersLargerCDNPhotoAndKeepsOriginal() throws {
        let stories = try parse(.bbc, """
        <item><title>BBC headline</title><link>https://www.bbc.com/news/1</link>
          <media:thumbnail width="240" url="https://ichef.bbci.co.uk/ace/standard/240/photo.jpg"/>
        </item>
        """)
        XCTAssertEqual(stories[0].images.map(\.path), [
            "/ace/standard/1536/photo.jpg", "/ace/standard/240/photo.jpg"
        ])
    }

    func testABCChoosesPhotoAndIgnoresVideo() throws {
        let stories = try parse(.abc, """
        <item><title>LIVE:  ABC News Live</title><link>https://abcnews.com/video/41463246/</link>
          <media:content url="https://s.abcnews.com/images/Live/stream.jpg" medium="image"/>
        </item>
        <item><title>ABC headline</title><link>https://abcnews.com/story/123</link>
          <media:group>
            <media:content url="https://cdn.example.com/video.mp4" type="video/mp4"/>
            <media:content url="https://s.abcnews.com/images/story.jpg" medium="image" width="900"/>
          </media:group>
          <enclosure url="https://s.abcnews.com/images/secondary.jpg" type="image/jpeg"/>
        </item>
        """)
        XCTAssertEqual(stories.map(\.title), ["ABC headline"])
        XCTAssertEqual(stories[0].images.map(\.lastPathComponent), ["story.jpg", "secondary.jpg"])
    }

    func testSkyUsesImageEnclosureFirstAndFiltersLogos() throws {
        let stories = try parse(.sky, """
        <item><title>Sky headline</title><link>https://news.sky.com/story/123</link>
          <enclosure url="https://e3.365dm.com/26/12/story.jpg" type="image/jpeg"/>
          <media:thumbnail url="https://e3.365dm.com/logos/sky.png" width="400"/>
          <description><![CDATA[<img src="/photos/secondary.jpg?a=1&amp;b=2">]]></description>
        </item>
        """)
        XCTAssertEqual(stories[0].images.map(\.absoluteString), [
            "https://e3.365dm.com/26/12/story.jpg",
            "https://feeds.skynews.com/photos/secondary.jpg?a=1&b=2"
        ])
    }

    func testArsExtractsContentImageAndDeduplicates() throws {
        let stories = try parse(.ars, """
        <item><title><![CDATA[Ars headline]]></title><link>https://arstechnica.com/science/1</link>
          <content:encoded><![CDATA[<figure><img alt='photo' data-src='//cdn.arstechnica.net/story.jpg'></figure>]]></content:encoded>
          <description><![CDATA[<img src='https://cdn.arstechnica.net/story.jpg' />]]></description>
          <dc:date>2026-12-21T12:30:00Z</dc:date>
        </item>
        """)
        XCTAssertEqual(stories[0].images.map(\.absoluteString), ["https://cdn.arstechnica.net/story.jpg"])
        XCTAssertNotNil(stories[0].date)
    }

    func testWiredUsesMediaContentThenOtherImages() throws {
        let stories = try parse(.wired, """
        <item><title>WIRED headline</title><link>https://www.wired.com/story/1</link>
          <media:content medium="image" url="https://media.wired.com/photos/lead.webp" width="1200"/>
          <media:thumbnail url="https://media.wired.com/photos/thumb.webp" width="300"/>
          <itunes:image href="https://media.wired.com/photos/feature.png"/>
        </item>
        """)
        XCTAssertEqual(stories[0].images.map(\.lastPathComponent), ["lead.webp", "thumb.webp", "feature.png"])
    }

    func testAtomUsesAlternateLinkRelativeBaseAndPublishedDate() throws {
        let xml = """
        <feed xmlns="http://www.w3.org/2005/Atom" xml:base="https://example.com/news/">
          <entry xml:base="science/"><title type="xhtml"><div xmlns="http://www.w3.org/1999/xhtml">Atom headline</div></title>
            <link rel="self" href="atom"/><link rel="alternate" href="article"/>
            <published>2026-12-21T12:30:00.000Z</published><updated>2026-12-22T12:30:00Z</updated>
            <content type="html">&lt;img src="../photo.png"&gt;</content>
          </entry>
        </feed>
        """
        let story = try XCTUnwrap(RSSParser.parse(Data(xml.utf8), base: URL(string: "https://example.org")!).first)
        XCTAssertEqual(story.title, "Atom headline")
        XCTAssertEqual(story.link.absoluteString, "https://example.com/news/science/article")
        XCTAssertEqual(story.images.first?.absoluteString, "https://example.com/news/photo.png")
        XCTAssertEqual(story.date, ISO8601DateFormatter().date(from: "2026-12-21T12:30:00Z"))
    }

    func testFeedOrderAndFallbackWhenImagesMissing() throws {
        let stories = try parse(.bbc, """
        <item><title>First</title><link>/1</link></item>
        <item><title>Duplicate</title><link>/1</link></item>
        <item><title>No link</title></item>
        <item><title>Second</title><link>/2</link><enclosure type="audio/mpeg" url="/audio.mp3"/></item>
        """)
        XCTAssertEqual(stories.map(\.title), ["First", "Second"])
        XCTAssertTrue(stories.allSatisfy { $0.images.isEmpty })
    }

    func testMalformedAndEmptyFeedsFailWithoutPartialResults() throws {
        XCTAssertThrowsError(try parse(.bbc, "<item><title>Incomplete"))
        XCTAssertThrowsError(try parse(.bbc, "<item><title>No link</title></item>"))
    }

    private func parse(_ outlet: Outlet, _ entries: String) throws -> [Story] {
        let xml = """
        <rss version="2.0" xmlns:media="http://search.yahoo.com/mrss/"
             xmlns:itunes="http://www.itunes.com/dtds/podcast-1.0.dtd"
             xmlns:content="http://purl.org/rss/1.0/modules/content/"
             xmlns:dc="http://purl.org/dc/elements/1.1/">
        <channel><image><url>https://example.com/logo.png</url></image>\(entries)</channel></rss>
        """
        return try RSSParser.parse(Data(xml.utf8), base: XCTUnwrap(outlet.feedURL))
    }
}
