package com.tbse.threenews

import android.app.Application
import com.tbse.threenews.data.AnalyticsTracker
import com.tbse.threenews.data.FirebaseAnalyticsTracker
import com.tbse.threenews.data.NewsCache
import com.tbse.threenews.data.NewsRepository
import com.tbse.threenews.data.RssFeedParser
import com.tbse.threenews.data.SettingsRepository
import com.tbse.threenews.worker.NewsRefreshWorker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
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
    val analytics: AnalyticsTracker = FirebaseAnalyticsTracker(application)
}

class ThreeNewsApplication : Application() {
    lateinit var container: AppContainer
        private set

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        appScope.launch {
            val settings = container.settingsRepository.settings.first()
            NewsRefreshWorker.schedule(this@ThreeNewsApplication, settings.allowMobileData)
        }
    }
}
