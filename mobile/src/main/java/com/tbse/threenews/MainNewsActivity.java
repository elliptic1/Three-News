package com.tbse.threenews;

import android.content.SharedPreferences;
import android.database.ContentObserver;
import android.database.Cursor;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.Toolbar;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.lifecycle.Lifecycle;
import androidx.preference.PreferenceManager;
import androidx.work.WorkInfo;
import androidx.work.WorkManager;

import com.tbse.threenews.mysyncadapter.NewsRepository;
import com.tbse.threenews.mysyncadapter.Sources;

import java.util.List;

import static com.tbse.threenews.mysyncadapter.MyContentProvider.CONTENT_URI;
import static com.tbse.threenews.mysyncadapter.MyContentProvider.DATE;
import static com.tbse.threenews.mysyncadapter.MyContentProvider.HEADLINE;
import static com.tbse.threenews.mysyncadapter.MyContentProvider.IMG;
import static com.tbse.threenews.mysyncadapter.MyContentProvider.LINK;
import static com.tbse.threenews.mysyncadapter.MyContentProvider.PROJECTION;
import static com.tbse.threenews.mysyncadapter.MyContentProvider.SOURCE;
import static com.tbse.threenews.mysyncadapter.MyContentProvider._ID;

/** Full-screen 3-pane view of the chosen outlet's top three headlines. */
public class MainNewsActivity extends AppCompatActivity
        implements SharedPreferences.OnSharedPreferenceChangeListener {

    private final NewsStoryFragment[] fragments = new NewsStoryFragment[3];
    private View progress;
    private TextView statusText;
    private int storyCount;
    private boolean refreshing;
    private AlertDialog aboutDialog;

    private final ContentObserver storiesObserver = new ContentObserver(new Handler(Looper.getMainLooper())) {
        @Override
        public void onChange(boolean selfChange) {
            render();
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main_news);

        final Toolbar toolbar = findViewById(R.id.my_toolbar);
        setSupportActionBar(toolbar);

        // targetSdk 35+ draws edge-to-edge: keep content clear of the system bars.
        final View root = findViewById(R.id.root);
        ViewCompat.setOnApplyWindowInsetsListener(root, (v, insets) -> {
            final Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars()
                    | WindowInsetsCompat.Type.displayCutout());
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            return WindowInsetsCompat.CONSUMED;
        });

        progress = findViewById(R.id.progress);
        statusText = findViewById(R.id.status_text);
        statusText.setOnClickListener(v -> refreshFromUser());
        getSupportFragmentManager().addOnBackStackChangedListener(() -> {
            if (getLifecycle().getCurrentState().isAtLeast(Lifecycle.State.RESUMED)
                    && aboutDialog == null) {
                logCurrentScreen();
            }
        });

        fragments[0] = (NewsStoryFragment) getSupportFragmentManager().findFragmentById(R.id.article_main);
        fragments[1] = (NewsStoryFragment) getSupportFragmentManager().findFragmentById(R.id.article_top_right);
        fragments[2] = (NewsStoryFragment) getSupportFragmentManager().findFragmentById(R.id.article_bot_right);

        WorkManager.getInstance(this).getWorkInfosForUniqueWorkLiveData(RefreshScheduler.UNIQUE_NOW)
                .observe(this, this::onRefreshWork);

        if (savedInstanceState == null) {
            startRefresh();
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        logCurrentScreen();
    }

    private void logCurrentScreen() {
        if (aboutDialog != null) {
            UsageAnalytics.screen(this, "about", "AboutDialog");
        } else if (getSupportFragmentManager().findFragmentByTag(SettingsFragment.TAG) != null) {
            UsageAnalytics.screen(this, "settings", "SettingsFragment");
        } else {
            UsageAnalytics.screen(this, "headlines", "MainNewsActivity");
        }
    }

    @Override
    protected void onStart() {
        super.onStart();
        getContentResolver().registerContentObserver(CONTENT_URI, true, storiesObserver);
        PreferenceManager.getDefaultSharedPreferences(this).registerOnSharedPreferenceChangeListener(this);
        render();
    }

    @Override
    protected void onStop() {
        getContentResolver().unregisterContentObserver(storiesObserver);
        PreferenceManager.getDefaultSharedPreferences(this).unregisterOnSharedPreferenceChangeListener(this);
        super.onStop();
    }

    private void onRefreshWork(List<WorkInfo> infos) {
        if (infos == null || infos.isEmpty()) {
            return;
        }
        final WorkInfo info = infos.get(0);
        final boolean running = !info.getState().isFinished();
        if (refreshing && !running) {
            // A refresh just finished: tell the user if it failed but we still show saved stories.
            final NewsRepository.Status status = NewsRepository.lastStatus(this);
            if (status != NewsRepository.Status.OK && storyCount > 0) {
                Toast.makeText(this, getString(R.string.refresh_failed_showing_saved,
                        getString(messageFor(status))), Toast.LENGTH_LONG).show();
            }
        }
        refreshing = running;
        render();
    }

    private void render() {
        storyCount = 0;
        try (Cursor c = getContentResolver().query(CONTENT_URI, PROJECTION, null, null, _ID + " ASC")) {
            for (int i = 0; i < 3; i++) {
                if (fragments[i] == null) {
                    continue;
                }
                if (c != null && c.moveToPosition(i)) {
                    final String source = c.getString(c.getColumnIndexOrThrow(SOURCE));
                    fragments[i].bind(
                            c.getString(c.getColumnIndexOrThrow(HEADLINE)),
                            StoryLinks.attribution(Sources.displayName(this, source),
                                    c.getLong(c.getColumnIndexOrThrow(DATE))),
                            c.getString(c.getColumnIndexOrThrow(IMG)),
                            c.getString(c.getColumnIndexOrThrow(LINK)),
                            source);
                    storyCount++;
                } else {
                    fragments[i].clear();
                }
            }
        }
        progress.setVisibility(refreshing && storyCount == 0 ? View.VISIBLE : View.GONE);
        if (storyCount == 0 && !refreshing) {
            statusText.setText(getString(R.string.no_stories_message,
                    getString(messageFor(NewsRepository.lastStatus(this)))));
            statusText.setVisibility(View.VISIBLE);
        } else if (storyCount == 0) {
            statusText.setText(R.string.gettinglatestnews);
            statusText.setVisibility(View.VISIBLE);
        } else {
            statusText.setVisibility(View.GONE);
        }
        final String name = Sources.displayName(this, Sources.selectedSource(this));
        if (getSupportActionBar() != null) {
            getSupportActionBar().setTitle(getString(R.string.app_name));
            getSupportActionBar().setSubtitle(getString(R.string.headlines_from, name));
        }
    }

    private static int messageFor(NewsRepository.Status status) {
        switch (status) {
            case OFFLINE:
                return R.string.status_offline;
            case MOBILE_DATA_OFF:
                return R.string.cantupdatenewsondata;
            case NO_STORIES:
                return R.string.status_no_stories;
            case ERROR:
                return R.string.status_error;
            default:
                return R.string.status_unknown;
        }
    }

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        getMenuInflater().inflate(R.menu.menu, menu);
        return true;
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        final int id = item.getItemId();
        if (id == R.id.action_settings) {
            launchSettings();
            return true;
        } else if (id == R.id.action_refresh) {
            refreshFromUser();
            return true;
        } else if (id == R.id.action_about) {
            showAbout();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }

    @Override
    public void onSharedPreferenceChanged(SharedPreferences prefs, String key) {
        if (key == null) {
            return;
        }
        if (key.equals(getString(R.string.pref_allow_mobile_data))) {
            RefreshScheduler.schedulePeriodic(this);
        } else if (key.equals(getString(R.string.pref_news_source))) {
            getSupportFragmentManager().popBackStack(SettingsFragment.TAG,
                    androidx.fragment.app.FragmentManager.POP_BACK_STACK_INCLUSIVE);
            startRefresh();
        }
    }

    private void launchSettings() {
        if (getSupportFragmentManager().findFragmentByTag(SettingsFragment.TAG) != null) {
            return;
        }
        getSupportFragmentManager().beginTransaction()
                .replace(R.id.settings_container, new SettingsFragment(), SettingsFragment.TAG)
                .addToBackStack(SettingsFragment.TAG)
                .commit();
    }

    private void startRefresh() {
        refreshing = true;
        render();
        RefreshScheduler.refreshNow(this);
    }

    private void refreshFromUser() {
        UsageAnalytics.event(this, "refresh");
        startRefresh();
    }

    private void showAbout() {
        aboutDialog = new AlertDialog.Builder(this)
                .setTitle(R.string.about_title)
                .setMessage(getString(R.string.about_message, BuildConfig.VERSION_NAME))
                .setPositiveButton(android.R.string.ok, null)
                .setNeutralButton(R.string.privacy_policy,
                        (d, w) -> StoryLinks.open(this, getString(R.string.privacy_policy_url)))
                .setNegativeButton(R.string.contact_and_sources,
                        (d, w) -> StoryLinks.open(this, getString(R.string.website_url)))
                .show();
        logCurrentScreen();
        aboutDialog.setOnDismissListener(dialog -> {
            aboutDialog = null;
            if (getLifecycle().getCurrentState().isAtLeast(Lifecycle.State.RESUMED)) {
                logCurrentScreen();
            }
        });
    }
}
