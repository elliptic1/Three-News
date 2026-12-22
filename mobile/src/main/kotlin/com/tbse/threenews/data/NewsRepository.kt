package com.tbse.threenews.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.tbse.threenews.domain.NewsSource
import com.tbse.threenews.domain.NewsStory
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.Callback
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import org.xmlpull.v1.XmlPullParserException

data class FetchResult(
    val stories: List<NewsStory>,
    val updatedAtEpochMs: Long?,
    val errorMessage: String? = null,
)

class NewsRepository(
    context: Context,
    private val cache: NewsCache,
    private val parser: RssFeedParser = RssFeedParser(),
) {
    private val connectivity = context.getSystemService(ConnectivityManager::class.java)
    private val client = OkHttpClient.Builder().callTimeout(25, TimeUnit.SECONDS).build()
    private val refreshLocks = NewsSource.entries.associateWith { Mutex() }

    suspend fun getCached(source: NewsSource): CachedFeed? =
        withContext(Dispatchers.IO) { cache.read(source) }

    suspend fun refresh(source: NewsSource, allowMobileData: Boolean): FetchResult =
        refreshLocks.getValue(source).withLock {
            val cached = getCached(source)
            fun fallback(message: String) =
                FetchResult(cached?.stories.orEmpty(), cached?.updatedAtEpochMs, message)

            if (!isOnline()) return@withLock fallback("Offline. Showing saved headlines when available.")
            if (!allowMobileData && connectivity.isActiveNetworkMetered) {
                return@withLock fallback("Refresh paused on metered networks")
            }

            try {
                val stories = download(source)
                if (stories.isEmpty()) return@withLock fallback("Feed returned no headlines")
                val updatedAt = System.currentTimeMillis()
                withContext(Dispatchers.IO) {
                    cache.write(CachedFeed(source.id, updatedAt, stories), source)
                }
                FetchResult(stories, updatedAt)
            } catch (_: IOException) {
                fallback("Couldn't refresh headlines")
            } catch (_: XmlPullParserException) {
                fallback("Couldn't read the news feed")
            }
        }

    private fun isOnline(): Boolean {
        val capabilities = connectivity.getNetworkCapabilities(connectivity.activeNetwork)
        return capabilities?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true
    }

    private suspend fun download(source: NewsSource): List<NewsStory> =
        suspendCancellableCoroutine { continuation ->
            val request = Request.Builder().url(source.feedUrl)
                .header("User-Agent", "ThreeNews/2.0 (Android)").build()
            val call = client.newCall(request)
            continuation.invokeOnCancellation { call.cancel() }
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, error: IOException) = continuation.resumeWithException(error)

                override fun onResponse(call: Call, response: Response) {
                    val stories = runCatching {
                        response.use {
                            val body = it.body
                            if (!it.isSuccessful || body == null) throw IOException("HTTP ${it.code}")
                            parser.parse(body.byteStream(), source, it.request.url)
                        }
                    }
                    continuation.resumeWith(stories)
                }
            })
        }
}
