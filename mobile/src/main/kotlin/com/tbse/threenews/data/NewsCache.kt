package com.tbse.threenews.data

import com.tbse.threenews.domain.NewsSource
import com.tbse.threenews.domain.NewsStory
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.io.IOException
import java.io.FileOutputStream

@Serializable
data class CachedFeed(
    val sourceId: String,
    val updatedAtEpochMs: Long,
    val stories: List<NewsStory>,
)

class NewsCache(private val cacheDir: File) {
    private val json = Json { ignoreUnknownKeys = true }

    fun read(source: NewsSource): CachedFeed? = try {
        json.decodeFromString<CachedFeed>(fileFor(source).readText())
    } catch (_: IOException) {
        null
    } catch (_: SerializationException) {
        null
    }

    fun write(feed: CachedFeed, source: NewsSource) {
        if (!cacheDir.isDirectory && !cacheDir.mkdirs() && !cacheDir.isDirectory) {
            throw IOException("Couldn't create the headline cache")
        }
        val pending = File.createTempFile("feed_", ".tmp", cacheDir)
        try {
            FileOutputStream(pending).use { output ->
                output.write(json.encodeToString(feed).encodeToByteArray())
                output.fd.sync()
            }
            if (!pending.renameTo(fileFor(source))) throw IOException("Couldn't replace the headline cache")
        } finally {
            pending.delete()
        }
    }

    private fun fileFor(source: NewsSource) = File(cacheDir, "feed_${source.id}.json")
}
