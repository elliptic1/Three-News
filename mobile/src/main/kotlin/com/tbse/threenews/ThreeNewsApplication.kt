package com.tbse.threenews

import android.app.Application
import android.net.ConnectivityManager
import androidx.work.WorkManager
import coil.ImageLoader
import coil.ImageLoaderFactory
import java.io.IOException
import okhttp3.OkHttpClient
import com.tbse.threenews.data.AnalyticsTracker
import com.tbse.threenews.data.firebaseAnalyticsTracker
import com.tbse.threenews.data.NewsCache
import com.tbse.threenews.data.NewsRepository
import com.tbse.threenews.data.RssFeedParser
import com.tbse.threenews.data.SettingsRepository
import com.tbse.threenews.worker.NewsRefreshWorker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.io.File

class AppContainer(application: Application) {
    val settingsRepository: SettingsRepository = SettingsRepository(application)
    val newsCache: NewsCache = NewsCache(File(application.filesDir, "news_cache"))
    val newsRepository: NewsRepository = NewsRepository(
        context = application,
        cache = newsCache,
        parser = RssFeedParser(),
    )
    val analytics: AnalyticsTracker = firebaseAnalyticsTracker(application)
}

class ThreeNewsApplication : Application(), ImageLoaderFactory {
    lateinit var container: AppContainer
        private set

    internal val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    @Volatile
    private var allowMobileData = false

    override fun newImageLoader(): ImageLoader {
        val connectivity = getSystemService(ConnectivityManager::class.java)
        val imageClient = OkHttpClient.Builder().addInterceptor { chain ->
            if (!allowMobileData && connectivity.isActiveNetworkMetered) {
                throw IOException("Image downloads are paused on metered networks")
            }
            chain.proceed(chain.request())
        }.build()
        return ImageLoader.Builder(this).okHttpClient(imageClient).build()
    }

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        // Earlier versions used these names with a worker class that has been removed.
        WorkManager.getInstance(this).apply {
            cancelUniqueWork("refresh-now")
            cancelUniqueWork("refresh-periodic")
        }
        appScope.launch {
            container.settingsRepository.settings.map { it.allowMobileData }.distinctUntilChanged().collect {
                allowMobileData = it
                NewsRefreshWorker.schedule(this@ThreeNewsApplication, it)
            }
        }
        appScope.launch {
            container.settingsRepository.settings.map { it.source }.distinctUntilChanged().collect {
                MyAppWidget.updateAllWidgets(this@ThreeNewsApplication)
            }
        }
    }
}
