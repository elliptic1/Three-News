package com.tbse.threenews.data

import com.tbse.threenews.domain.NewsSource
import com.tbse.threenews.domain.NewsStory
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

@Serializable
data class CachedFeed(
    val sourceId: String,
    val updatedAtEpochMs: Long,
    val stories: List<NewsStory>,
)

class NewsCache(
    private val cacheDir: File,
) {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private fun fileFor(source: NewsSource): File =
        File(cacheDir, "feed_${source.id}.json")

    private fun latestFile(): File =
        File(cacheDir, "feed_latest.json")

    fun read(source: NewsSource): CachedFeed? = readFile(fileFor(source))

    fun readLatest(): CachedFeed? = readFile(latestFile())

    fun write(feed: CachedFeed, source: NewsSource) {
        if (!cacheDir.exists()) cacheDir.mkdirs()
        val encoded = json.encodeToString(feed)
        fileFor(source).writeText(encoded, Charsets.UTF_8)
        latestFile().writeText(encoded, Charsets.UTF_8)
    }

    private fun readFile(file: File): CachedFeed? {
        if (!file.exists()) return null
        return runCatching {
            json.decodeFromString<CachedFeed>(file.readText(Charsets.UTF_8))
        }.getOrNull()
    }
}
