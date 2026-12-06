package com.tbse.threenews;

import android.content.Context;

import androidx.work.Constraints;
import androidx.work.ExistingPeriodicWorkPolicy;
import androidx.work.ExistingWorkPolicy;
import androidx.work.NetworkType;
import androidx.work.OneTimeWorkRequest;
import androidx.work.PeriodicWorkRequest;
import androidx.work.WorkManager;

import com.tbse.threenews.mysyncadapter.NewsRepository;

import java.util.concurrent.TimeUnit;

/** Replaces the old SyncAdapter + repeating alarm with WorkManager jobs. */
public final class RefreshScheduler {
    public static final String UNIQUE_NOW = "refresh-now";
    private static final String UNIQUE_PERIODIC = "refresh-periodic";

    private RefreshScheduler() {
    }

    private static Constraints constraints(Context context) {
        return new Constraints.Builder()
                .setRequiredNetworkType(NewsRepository.allowMobileData(context)
                        ? NetworkType.CONNECTED : NetworkType.UNMETERED)
                .build();
    }

    /** Background refresh about once an hour (keeps the widget current). */
    public static void schedulePeriodic(Context context) {
        final PeriodicWorkRequest req = new PeriodicWorkRequest.Builder(
                NewsRefreshWorker.class, 1, TimeUnit.HOURS)
                .setConstraints(constraints(context))
                .build();
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                UNIQUE_PERIODIC, ExistingPeriodicWorkPolicy.UPDATE, req);
    }

    /** Immediate refresh (app start, refresh button, source change). Runs even when offline and
     *  reports OFFLINE, so the UI can tell the user instead of spinning forever. */
    public static void refreshNow(Context context) {
        final OneTimeWorkRequest req = new OneTimeWorkRequest.Builder(NewsRefreshWorker.class).build();
        WorkManager.getInstance(context).enqueueUniqueWork(UNIQUE_NOW, ExistingWorkPolicy.REPLACE, req);
    }
}
