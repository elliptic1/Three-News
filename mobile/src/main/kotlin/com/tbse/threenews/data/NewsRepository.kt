package com.tbse.threenews.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.tbse.threenews.domain.NewsSource
import com.tbse.threenews.domain.NewsStory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.util.concurrent.TimeUnit

data class FetchResult(
    val stories: List<NewsStory>,
    val updatedAtEpochMs: Long?,
    val fromCache: Boolean,
    val errorMessage: String? = null,
)

class NewsRepository(
    private val context: Context,
    private val cache: NewsCache,
    private val parser: RssFeedParser = RssFeedParser(),
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .followRedirects(true)
        .build(),
) {
    fun getCached(source: NewsSource): CachedFeed? = cache.read(source)

    fun getLatestCached(): CachedFeed? = cache.readLatest()

    suspend fun refresh(source: NewsSource, allowMobileData: Boolean): FetchResult =
        withContext(Dispatchers.IO) {
            val cached = cache.read(source)
            if (!isNetworkAllowed(allowMobileData)) {
                return@withContext FetchResult(
                    stories = cached?.stories.orEmpty(),
                    updatedAtEpochMs = cached?.updatedAtEpochMs,
                    fromCache = true,
                    errorMessage = if (allowMobileData) {
                        "Offline — showing saved headlines"
                    } else {
                        "Mobile data paused in Settings"
                    },
                )
            }

            try {
                val request = Request.Builder()
                    .url(source.feedUrl)
                    .header("User-Agent", "ThreeNews/2.0 (Android)")
                    .build()
                val xml = client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        throw IOException("HTTP ${response.code}")
                    }
                    response.body?.string().orEmpty()
                }
                val stories = parser.parse(xml, source, maxStories = 3)
                if (stories.isNotEmpty()) {
                    val now = System.currentTimeMillis()
                    cache.write(CachedFeed(source.id, now, stories), source)
                    FetchResult(
                        stories = stories,
                        updatedAtEpochMs = now,
                        fromCache = false,
                        errorMessage = null,
                    )
                } else {
                    FetchResult(
                        stories = cached?.stories.orEmpty(),
                        updatedAtEpochMs = cached?.updatedAtEpochMs,
                        fromCache = true,
                        errorMessage = "Feed returned no stories",
                    )
                }
            } catch (e: Exception) {
                FetchResult(
                    stories = cached?.stories.orEmpty(),
                    updatedAtEpochMs = cached?.updatedAtEpochMs,
                    fromCache = true,
                    errorMessage = e.message ?: "Unable to refresh headlines",
                )
            }
        }

    private fun isNetworkAllowed(allowMobileData: Boolean): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return true
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        if (!caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)) return false
        if (!allowMobileData && !caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)) {
            return false
        }
        return true
    }
}
