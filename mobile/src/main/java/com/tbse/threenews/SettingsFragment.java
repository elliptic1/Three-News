package com.tbse.threenews;

import android.os.Bundle;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.preference.ListPreference;
import androidx.preference.PreferenceFragmentCompat;

public class SettingsFragment extends PreferenceFragmentCompat {
    public static final String TAG = "settings";

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        view.setBackgroundColor(0xFFFFFFFF);
    }

    @Override
    public void onCreatePreferences(Bundle savedInstanceState, String rootKey) {
        setPreferencesFromResource(R.xml.preferences, rootKey);
        final ListPreference source = findPreference(getString(R.string.pref_news_source));
        source.setOnPreferenceChangeListener((preference, value) -> {
            if (!value.equals(source.getValue())) {
                UsageAnalytics.sourceEvent(requireContext(), "source_selected", (String) value);
            }
            return true;
        });
    }
}
