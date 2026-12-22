package com.tbse.threenews.data

import android.util.Xml
import com.tbse.threenews.domain.NewsSource
import com.tbse.threenews.domain.NewsStory
import java.io.InputStream
import java.text.ParsePosition
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.jsoup.Jsoup
import org.jsoup.parser.Parser
import org.xmlpull.v1.XmlPullParser

class RssFeedParser(private val newParser: () -> XmlPullParser = Xml::newPullParser) {
    fun parse(xml: String, source: NewsSource, maxStories: Int = 3): List<NewsStory> =
        xml.trim().byteInputStream().use { parse(it, source, source.feedUrl.toHttpUrl(), maxStories) }

    fun parse(
        input: InputStream,
        source: NewsSource,
        base: HttpUrl,
        maxStories: Int = 3,
    ): List<NewsStory> {
        if (maxStories <= 0) return emptyList()
        val xml = newParser().apply {
            setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, true)
            setInput(input, null)
        }
        val stories = linkedMapOf<String, NewsStory>()
        while (xml.next() != XmlPullParser.END_DOCUMENT) {
            if (xml.eventType != XmlPullParser.START_TAG || xml.name !in entryTags) continue
            val story = parseStory(xml, source, base) ?: continue
            stories.getOrPut(story.link) { story }
            if (stories.size == maxStories) break
        }
        return stories.values.toList()
    }

    private fun parseStory(xml: XmlPullParser, source: NewsSource, base: HttpUrl): NewsStory? {
        val entryDepth = xml.depth
        var headline = ""
        var article: String? = null
        var guid: String? = null
        var media: MediaImage? = null
        var enclosure: String? = null
        var htmlImage: String? = null
        var published: Long? = null
        var updated: Long? = null

        while (xml.next() != XmlPullParser.END_DOCUMENT) {
            if (xml.eventType == XmlPullParser.END_TAG && xml.depth == entryDepth) break
            if (xml.eventType != XmlPullParser.START_TAG) continue

            if (xml.namespace.trimEnd('/') == "http://search.yahoo.com/mrss") {
                val isThumbnail = xml.name == "thumbnail"
                if (isThumbnail || (xml.name == "content" && xml.isImage())) {
                    val width = xml.attr("width")?.toIntOrNull() ?: 0
                    val candidate = resolve(base, xml.attr("url"))
                    val current = media
                    if (candidate != null && (current == null || width > current.width ||
                            (width == current.width && !isThumbnail && current.isThumbnail))) {
                        media = MediaImage(candidate, width, isThumbnail)
                    }
                }
                continue
            }

            if (xml.depth != entryDepth + 1) continue
            when (xml.name) {
                "title" -> headline = Parser.unescapeEntities(xml.readText(), false)
                    .replace(whitespace, " ").trim()
                "link" -> {
                    val relationship = xml.attr("rel")
                    val href = xml.attr("href")
                    if (relationship == "enclosure" && xml.isImage()) {
                        enclosure = enclosure ?: resolve(base, href)
                    } else if (relationship == null || relationship == "alternate") {
                        article = article ?: resolve(base, href ?: xml.readText())
                    }
                }
                "guid" -> guid = resolve(base, xml.readText().trim().takeIf {
                    it.startsWith("https://", ignoreCase = true) || it.startsWith("http://", ignoreCase = true)
                })
                "enclosure" -> if (xml.isImage()) enclosure = enclosure ?: resolve(base, xml.attr("url"))
                "description", "encoded", "summary", "content" -> {
                    val html = xml.readText()
                    if (htmlImage == null && media == null && enclosure == null) {
                        htmlImage = Jsoup.parseBodyFragment(html).select("img[src]")
                            .firstNotNullOfOrNull { resolve(base, it.attr("src")) }
                    }
                }
                "pubDate", "date", "published" -> {
                    val date = parseDateToEpochMs(xml.readText())
                    published = published ?: date
                }
                "updated" -> updated = parseDateToEpochMs(xml.readText())
            }
        }

        val link = article ?: guid ?: return null
        if (headline.isBlank()) return null
        return NewsStory(
            title = headline,
            link = link,
            imageUrl = media?.url ?: enclosure ?: htmlImage,
            publishedAtEpochMs = published ?: updated,
            sourceId = source.id,
            sourceName = source.displayName,
        )
    }

    private fun XmlPullParser.isImage(): Boolean {
        val type = attr("type")
        val medium = attr("medium")
        return (type == null || type.startsWith("image/", ignoreCase = true)) &&
            (medium == null || medium.equals("image", ignoreCase = true))
    }

    private fun XmlPullParser.attr(name: String): String? = getAttributeValue(null, name)

    private fun XmlPullParser.readText(): String {
        val startDepth = depth
        return buildString {
            while (next() != XmlPullParser.END_DOCUMENT) {
                if (eventType == XmlPullParser.END_TAG && depth == startDepth) break
                if (eventType == XmlPullParser.TEXT) append(text)
            }
        }
    }

    private fun resolve(base: HttpUrl, url: String?): String? =
        url?.trim()?.takeIf(String::isNotEmpty)?.let(base::resolve)?.toString()

    private fun parseDateToEpochMs(raw: String): Long? {
        val value = raw.trim().replace(isoOffset, "$1$2").replace(isoUtc, "+0000")
        for (pattern in datePatterns) {
            val format = SimpleDateFormat(pattern, Locale.US).apply {
                isLenient = false
                timeZone = TimeZone.getTimeZone("UTC")
            }
            val position = ParsePosition(0)
            val date = format.parse(value, position)
            if (date != null && position.index == value.length) return date.time
        }
        return null
    }

    private data class MediaImage(val url: String, val width: Int, val isThumbnail: Boolean)

    private companion object {
        val whitespace = Regex("\\s+")
        val isoOffset = Regex("([+-][0-9]{2}):([0-9]{2})$")
        val isoUtc = Regex("(?<=[0-9])Z$")
        val entryTags = setOf("item", "entry")
        val datePatterns = listOf(
            "EEE, d MMM yyyy HH:mm:ss Z",
            "EEE, d MMM yyyy HH:mm:ss z",
            "yyyy-MM-dd'T'HH:mm:ss.SSSZ",
            "yyyy-MM-dd'T'HH:mm:ssZ",
            "yyyy-MM-dd'T'HH:mm:ss",
        )
    }
}
