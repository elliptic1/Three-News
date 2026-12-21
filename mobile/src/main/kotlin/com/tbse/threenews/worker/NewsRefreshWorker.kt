package com.tbse.threenews.worker

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.tbse.threenews.MyAppWidget
import com.tbse.threenews.ThreeNewsApplication
import kotlinx.coroutines.flow.first
import java.util.concurrent.TimeUnit

class NewsRefreshWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? ThreeNewsApplication ?: return Result.success()
        val settings = app.container.settingsRepository.settings.first()
        val result = app.container.newsRepository.refresh(
            source = settings.source,
            allowMobileData = settings.allowMobileData,
        )
        if (result.stories.isNotEmpty()) {
            MyAppWidget.updateAllWidgets(applicationContext)
        }
        return if (result.errorMessage == null || result.stories.isNotEmpty()) {
            Result.success()
        } else {
            Result.retry()
        }
    }

    companion object {
        private const val UNIQUE_WORK_NAME = "three_news_periodic_refresh"

        fun schedule(context: Context, allowMobileData: Boolean) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(
                    if (allowMobileData) NetworkType.CONNECTED else NetworkType.UNMETERED
                )
                .build()

            val request = PeriodicWorkRequestBuilder<NewsRefreshWorker>(
                repeatInterval = 30,
                repeatIntervalTimeUnit = TimeUnit.MINUTES,
            )
                .setConstraints(constraints)
                .build()

            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                UNIQUE_WORK_NAME,
                ExistingPeriodicWorkPolicy.UPDATE,
                request,
            )
        }
    }
}
