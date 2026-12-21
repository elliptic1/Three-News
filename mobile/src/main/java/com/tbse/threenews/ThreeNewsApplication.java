package com.tbse.threenews;

import android.app.Application;

import androidx.preference.PreferenceManager;

public class ThreeNewsApplication extends Application {
    @Override
    public void onCreate() {
        super.onCreate();
        PreferenceManager.setDefaultValues(this, R.xml.preferences, false);
        RefreshScheduler.schedulePeriodic(this);
    }
}
