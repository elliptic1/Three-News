package com.tbse.threenews;

import android.app.Dialog;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.text.format.DateFormat;
import android.text.format.DateUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.widget.Toolbar;
import androidx.fragment.app.DialogFragment;
import androidx.preference.ListPreference;
import androidx.preference.Preference;
import androidx.preference.PreferenceFragmentCompat;
import androidx.preference.PreferenceGroup;

import com.tbse.threenews.mysyncadapter.NewsRepository;

import java.util.Date;
import java.util.TimeZone;
import java.util.concurrent.TimeUnit;

public class SettingsFragment extends PreferenceFragmentCompat {
    public static final String TAG = "settings";
    private static final String RESET_DIALOG = "reset_settings";
    private static final String REFRESH_NOW = "refresh_now";

    @NonNull
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        final View root = inflater.inflate(R.layout.fragment_settings, container, false);
        final Toolbar toolbar = root.findViewById(R.id.settings_toolbar);
        toolbar.setNavigationOnClickListener(v -> getParentFragmentManager().popBackStack());

        final ViewGroup listContainer = root.findViewById(R.id.settings_list);
        listContainer.addView(super.onCreateView(inflater, listContainer, savedInstanceState));
        final int maxWidth = getResources().getDimensionPixelSize(R.dimen.settings_max_width);
        root.addOnLayoutChangeListener((v, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom) -> {
            final int gutter = Math.max(0, (right - left - maxWidth) / 2);
            if (v.getPaddingLeft() != gutter) {
                v.setPadding(gutter, 0, gutter, 0);
            }
        });
        return root;
    }

    @Override
    public void onCreatePreferences(Bundle savedInstanceState, String rootKey) {
        loadPreferences(rootKey);
    }

    private void loadPreferences(String rootKey) {
        setPreferencesFromResource(R.xml.preferences, rootKey);
        final ListPreference source = findPreference(getString(R.string.pref_news_source));
        source.setOnPreferenceChangeListener((preference, value) -> {
            if (!value.equals(source.getValue())) {
                UsageAnalytics.sourceEvent(requireContext(), "source_selected", (String) value);
            }
            return true;
        });

        setupNightHours();
        findPreference("app_version").setSummary(getString(R.string.app_version_value,
                BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE));
        findPreference(REFRESH_NOW).setOnPreferenceClickListener(preference -> {
            ((MainNewsActivity) requireActivity()).refreshFromUser();
            return true;
        });
        findPreference("reset_defaults").setOnPreferenceClickListener(preference -> {
            if (getChildFragmentManager().findFragmentByTag(RESET_DIALOG) == null) {
                new ResetDialog().show(getChildFragmentManager(), RESET_DIALOG);
            }
            return true;
        });
        updateRefreshSummary();
    }

    private void setupNightHours() {
        final java.text.DateFormat format = DateFormat.getTimeFormat(requireContext());
        format.setTimeZone(TimeZone.getTimeZone("UTC"));
        final String[] labels = new String[24];
        final String[] values = new String[24];
        for (int hour = 0; hour < labels.length; hour++) {
            labels[hour] = format.format(new Date(TimeUnit.HOURS.toMillis(hour)));
            values[hour] = Integer.toString(hour);
        }
        for (String key : new String[]{NewsSettings.NIGHT_START, NewsSettings.NIGHT_END}) {
            final ListPreference preference = findPreference(key);
            preference.setEntries(labels);
            preference.setEntryValues(values);
        }
    }

    void updateRefreshSummary() {
        final Preference refresh = findPreference(REFRESH_NOW);
        if (refresh == null) {
            return;
        }
        final long lastSuccess = getPreferenceManager().getSharedPreferences()
                .getLong(NewsRepository.PREF_LAST_SUCCESS, 0L);
        final String lastRefresh = lastSuccess == 0L ? getString(R.string.never_refreshed)
                : getString(R.string.last_successful_refresh, DateUtils.formatDateTime(
                        requireContext(), lastSuccess, DateUtils.FORMAT_SHOW_DATE
                                | DateUtils.FORMAT_SHOW_TIME | DateUtils.FORMAT_SHOW_YEAR));
        final boolean refreshing = ((MainNewsActivity) requireActivity()).isRefreshing();
        refresh.setSummary(refreshing ? getString(R.string.refresh_in_progress, lastRefresh) : lastRefresh);
        refresh.setEnabled(!refreshing);
    }

    private void resetDefaults() {
        final SharedPreferences.Editor editor = getPreferenceManager().getSharedPreferences().edit();
        removeSettings(editor, getPreferenceScreen(), getString(R.string.pref_news_source));
        editor.apply();
        // Reinflate to restore the XML defaults and update the visible switches and lists together.
        setPreferenceScreen(null);
        loadPreferences(null);
    }

    private static void removeSettings(SharedPreferences.Editor editor, PreferenceGroup group,
                                       String sourceKey) {
        for (int i = 0; i < group.getPreferenceCount(); i++) {
            final Preference preference = group.getPreference(i);
            if (preference instanceof PreferenceGroup) {
                removeSettings(editor, (PreferenceGroup) preference, sourceKey);
            } else if (preference.isPersistent() && !sourceKey.equals(preference.getKey())) {
                editor.remove(preference.getKey());
            }
        }
    }

    public static class ResetDialog extends DialogFragment {
        @NonNull
        @Override
        public Dialog onCreateDialog(@Nullable Bundle savedInstanceState) {
            return new AlertDialog.Builder(requireContext())
                    .setTitle(R.string.reset_defaults)
                    .setMessage(R.string.reset_defaults_message)
                    .setNegativeButton(android.R.string.cancel, null)
                    .setPositiveButton(R.string.confirm_reset,
                            (dialog, which) -> ((SettingsFragment) requireParentFragment()).resetDefaults())
                    .create();
        }
    }
}
