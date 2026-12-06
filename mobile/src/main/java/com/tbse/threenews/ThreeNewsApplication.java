package com.tbse.threenews;

import android.app.Application;

public class ThreeNewsApplication extends Application {
    @Override
    public void onCreate() {
        super.onCreate();
        RefreshScheduler.schedulePeriodic(this);
    }
}
