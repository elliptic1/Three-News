package com.tbse.threenews.data

import com.tbse.threenews.domain.NewsSource
import com.tbse.threenews.domain.NewsStory
import org.w3c.dom.Element
import java.io.ByteArrayInputStream
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import javax.xml.parsers.DocumentBuilderFactory

class RssFeedParser {

    fun parse(xml: String, source: NewsSource, maxStories: Int = 3): List<NewsStory> {
        if (xml.isBlank()) return emptyList()
        val factory = DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = true
            isExpandEntityReferences = false
            runCatching { setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
            runCatching { setFeature("http://xml.org/sax/features/external-general-entities", false) }
            runCatching { setFeature("http://xml.org/sax/features/external-parameter-entities", false) }
        }
        val document = factory.newDocumentBuilder()
            .parse(ByteArrayInputStream(xml.trim().toByteArray(Charsets.UTF_8)))
        document.documentElement.normalize()

        val items = collectElements(document.documentElement, "item")
            .ifEmpty { collectElements(document.documentElement, "entry") }

        val parsed = mutableListOf<NewsStory>()
        val seenLinks = HashSet<String>()

        for (element in items) {
            val title = decodeEntities(firstChildText(element, "title").orEmpty()).trim()
            val link = extractLink(element)?.trim().orEmpty()
            if (title.isEmpty() || link.isEmpty()) continue
            if (!seenLinks.add(link)) continue

            val imageUrl = extractImageUrl(element)
            val pubDateRaw = firstChildText(element, "pubDate")
                ?: firstChildText(element, "published")
                ?: firstChildText(element, "updated")
                ?: firstChildText(element, "date")
            val publishedAt = pubDateRaw?.let(::parseDateToEpochMs)

            parsed += NewsStory(
                title = title,
                link = link,
                imageUrl = imageUrl,
                publishedAtEpochMs = publishedAt,
                sourceId = source.id,
                sourceName = source.displayName,
            )
            if (parsed.size >= maxStories) break
        }
        return parsed
    }

    private fun collectElements(root: Element, localName: String): List<Element> {
        val result = mutableListOf<Element>()
        val all = root.getElementsByTagName("*")
        for (i in 0 until all.length) {
            val node = all.item(i)
            if (node is Element && matchesName(node, localName)) {
                result += node
            }
        }
        return result
    }

    private fun matchesName(element: Element, expectedLocalName: String): Boolean {
        val local = element.localName ?: element.nodeName.substringAfter(':')
        return local.equals(expectedLocalName, ignoreCase = true)
    }

    private fun firstChildText(parent: Element, localName: String): String? {
        val children = parent.childNodes
        for (i in 0 until children.length) {
            val child = children.item(i)
            if (child is Element && matchesName(child, localName)) {
                val text = child.textContent?.trim()
                if (!text.isNullOrEmpty()) return text
            }
        }
        return null
    }

    private fun extractLink(item: Element): String? {
        val children = item.childNodes
        for (i in 0 until children.length) {
            val child = children.item(i)
            if (child is Element && matchesName(child, "link")) {
                val href = child.getAttribute("href").takeIf { it.isNotBlank() }
                if (href != null) return href
                val text = child.textContent?.trim()
                if (!text.isNullOrEmpty()) return text
            }
        }
        return firstChildText(item, "guid")?.takeIf { it.startsWith("http") }
    }

    private fun extractImageUrl(item: Element): String? {
        var bestMediaUrl: String? = null
        var bestWidth = -1

        val descendants = item.getElementsByTagName("*")
        for (i in 0 until descendants.length) {
            val node = descendants.item(i) as? Element ?: continue
            val local = (node.localName ?: node.nodeName.substringAfter(':')).lowercase(Locale.US)
            if (local == "content" || local == "thumbnail") {
                val url = node.getAttribute("url").trim()
                val medium = node.getAttribute("medium").lowercase(Locale.US)
                val type = node.getAttribute("type").lowercase(Locale.US)
                val isImage = local == "thumbnail" ||
                    medium == "image" ||
                    type.startsWith("image/") ||
                    (medium.isEmpty() && type.isEmpty() && looksLikeImageUrl(url))
                if (url.startsWith("http") && isImage) {
                    val width = node.getAttribute("width").toIntOrNull() ?: 0
                    if (bestMediaUrl == null || width > bestWidth) {
                        bestMediaUrl = url
                        bestWidth = width
                    }
                }
            } else if (local == "enclosure") {
                val url = node.getAttribute("url").trim()
                val type = node.getAttribute("type").lowercase(Locale.US)
                if (url.startsWith("http") && (type.startsWith("image/") || looksLikeImageUrl(url))) {
                    if (bestMediaUrl == null) bestMediaUrl = url
                }
            }
        }
        if (bestMediaUrl != null) return bestMediaUrl

        val htmlCandidates = listOfNotNull(
            firstChildText(item, "encoded"),
            firstChildText(item, "description"),
            firstChildText(item, "summary"),
        )
        for (html in htmlCandidates) {
            val match = IMG_SRC_REGEX.find(html)
            val candidate = match?.groupValues?.getOrNull(1)?.trim()
            if (!candidate.isNullOrEmpty() && candidate.startsWith("http")) {
                return decodeEntities(candidate)
            }
        }
        return null
    }

    private fun looksLikeImageUrl(url: String): Boolean {
        val lower = url.lowercase(Locale.US)
        return lower.contains(".jpg") ||
            lower.contains(".jpeg") ||
            lower.contains(".png") ||
            lower.contains(".webp") ||
            lower.contains("ichef.bbci.co.uk") ||
            lower.contains("media.") ||
            lower.contains("images.")
    }

    fun parseDateToEpochMs(raw: String): Long? {
        val cleaned = raw.trim()
        for (pattern in DATE_PATTERNS) {
            try {
                val sdf = SimpleDateFormat(pattern, Locale.US).apply {
                    isLenient = true
                    timeZone = TimeZone.getTimeZone("UTC")
                }
                val parsed = sdf.parse(cleaned)
                if (parsed != null) return parsed.time
            } catch (_: Exception) {
                // try next format
            }
        }
        return null
    }

    private fun decodeEntities(input: String): String = input
        .replace("&amp;", "&")
        .replace("&quot;", "\"")
        .replace("&#39;", "'")
        .replace("&apos;", "'")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&nbsp;", " ")
        .replace(NUMERIC_ENTITY_REGEX) { m ->
            m.groupValues[1].toIntOrNull()?.toChar()?.toString() ?: m.value
        }

    companion object {
        private val NUMERIC_ENTITY_REGEX = Regex("&#(\\d+);")
        private val IMG_SRC_REGEX = Regex(
            pattern = """<img[^>]+src=["']([^"']+)["']""",
            option = RegexOption.IGNORE_CASE,
        )

        private val DATE_PATTERNS = listOf(
            "EEE, dd MMM yyyy HH:mm:ss Z",
            "EEE, d MMM yyyy HH:mm:ss Z",
            "EEE, dd MMM yyyy HH:mm:ss zzz",
            "EEE, d MMM yyyy HH:mm:ss zzz",
            "yyyy-MM-dd'T'HH:mm:ssXXX",
            "yyyy-MM-dd'T'HH:mm:ss.SSSXXX",
            "yyyy-MM-dd'T'HH:mm:ss'Z'",
            "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
            "yyyy-MM-dd HH:mm:ss",
        )
    }
}
