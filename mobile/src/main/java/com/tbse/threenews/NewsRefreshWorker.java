package com.tbse.threenews;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.work.Data;
import androidx.work.Worker;
import androidx.work.WorkerParameters;

import com.tbse.threenews.mysyncadapter.NewsRepository;

public class NewsRefreshWorker extends Worker {
    public static final String KEY_STATUS = "status";

    public NewsRefreshWorker(@NonNull Context context, @NonNull WorkerParameters params) {
        super(context, params);
    }

    @NonNull
    @Override
    public Result doWork() {
        final NewsRepository.Status status = NewsRepository.refresh(getApplicationContext());
        MyAppWidget.updateAll(getApplicationContext());
        return Result.success(new Data.Builder().putString(KEY_STATUS, status.name()).build());
    }
}
