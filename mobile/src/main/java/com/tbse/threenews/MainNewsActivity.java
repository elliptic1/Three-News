package com.tbse.threenews;

import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.database.ContentObserver;
import android.database.Cursor;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.MenuItem;
import android.view.View;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.PopupMenu;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;
import androidx.lifecycle.Lifecycle;
import androidx.preference.PreferenceManager;
import androidx.work.WorkInfo;
import androidx.work.WorkManager;

import com.tbse.threenews.mysyncadapter.NewsRepository;
import com.tbse.threenews.mysyncadapter.Sources;

import java.util.List;
import java.util.concurrent.TimeUnit;

import static com.tbse.threenews.mysyncadapter.MyContentProvider.CONTENT_URI;
import static com.tbse.threenews.mysyncadapter.MyContentProvider.HEADLINE;
import static com.tbse.threenews.mysyncadapter.MyContentProvider.IMG;
import static com.tbse.threenews.mysyncadapter.MyContentProvider.LINK;
import static com.tbse.threenews.mysyncadapter.MyContentProvider.PROJECTION;
import static com.tbse.threenews.mysyncadapter.MyContentProvider.SOURCE;
import static com.tbse.threenews.mysyncadapter.MyContentProvider._ID;

/** Full-screen 3-pane view of the chosen outlet's top three headlines. */
public class MainNewsActivity extends AppCompatActivity
        implements SharedPreferences.OnSharedPreferenceChangeListener {

    private static final long AMBIENT_REFRESH_INTERVAL = TimeUnit.MINUTES.toMillis(5);

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final NewsStoryFragment[] fragments = new NewsStoryFragment[3];
    private View progress;
    private View menuButton;
    private View settingsContainer;
    private TextView statusText;
    private int storyCount;
    private boolean refreshing;
    private boolean showRefreshFailure;
    private AlertDialog aboutDialog;

    private final Runnable ambientRefresh = new Runnable() {
        @Override
        public void run() {
            if (!refreshing) {
                startRefresh();
            }
            handler.postDelayed(this, AMBIENT_REFRESH_INTERVAL);
        }
    };

    private final ContentObserver storiesObserver = new ContentObserver(handler) {
        @Override
        public void onChange(boolean selfChange) {
            render();
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            final WindowManager.LayoutParams attributes = getWindow().getAttributes();
            attributes.layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
            getWindow().setAttributes(attributes);
        }
        setContentView(R.layout.activity_main_news);
        progress = findViewById(R.id.progress);
        statusText = findViewById(R.id.status_text);
        statusText.setOnClickListener(v -> refreshFromUser());
        menuButton = findViewById(R.id.news_menu);
        menuButton.setOnClickListener(v -> showNewsMenu());
        settingsContainer = findViewById(R.id.settings_container);

        fragments[0] = (NewsStoryFragment) getSupportFragmentManager().findFragmentById(R.id.article_main);
        fragments[1] = (NewsStoryFragment) getSupportFragmentManager().findFragmentById(R.id.article_top_right);
        fragments[2] = (NewsStoryFragment) getSupportFragmentManager().findFragmentById(R.id.article_bot_right);

        final View root = findViewById(R.id.root);
        ViewCompat.setOnApplyWindowInsetsListener(root, (v, insets) -> {
            applyInsets(root, insets);
            return WindowInsetsCompat.CONSUMED;
        });
        updateDisplayMode();
        getSupportFragmentManager().addOnBackStackChangedListener(() -> {
            updateDisplayMode();
            if (getLifecycle().getCurrentState().isAtLeast(Lifecycle.State.RESUMED)
                    && aboutDialog == null) {
                logCurrentScreen();
            }
        });

        WorkManager.getInstance(this).getWorkInfosForUniqueWorkLiveData(RefreshScheduler.UNIQUE_NOW)
                .observe(this, this::onRefreshWork);

        if (savedInstanceState == null) {
            startRefresh();
        }
    }

    private void applyInsets(View root, WindowInsetsCompat insets) {
        final Insets cutout = insets.getInsets(WindowInsetsCompat.Type.displayCutout());
        final Insets controls = insets.getInsets(WindowInsetsCompat.Type.systemBars()
                | WindowInsetsCompat.Type.displayCutout());
        final Insets settings = insets.getInsetsIgnoringVisibility(WindowInsetsCompat.Type.systemBars()
                | WindowInsetsCompat.Type.displayCutout());

        final boolean rtl = root.getLayoutDirection() == View.LAYOUT_DIRECTION_RTL;
        final int margin = getResources().getDimensionPixelSize(R.dimen.news_menu_margin);
        final FrameLayout.LayoutParams params = (FrameLayout.LayoutParams) menuButton.getLayoutParams();
        params.topMargin = margin + controls.top;
        params.setMarginEnd(margin + (rtl ? controls.left : controls.right));
        menuButton.setLayoutParams(params);
        settingsContainer.setPadding(settings.left, settings.top, settings.right, settings.bottom);

        final boolean landscape =
                getResources().getConfiguration().orientation == Configuration.ORIENTATION_LANDSCAPE;
        for (int i = 0; i < fragments.length; i++) {
            final boolean leftEdge = !landscape || ((i == 0) != rtl);
            final boolean rightEdge = !landscape || !leftEdge;
            final boolean bottomEdge = i == 2 || (landscape && i == 0);
            fragments[i].setCaptionInsets(Insets.of(leftEdge ? cutout.left : 0, 0,
                    rightEdge ? cutout.right : 0, bottomEdge ? cutout.bottom : 0));
        }
    }

    private void updateDisplayMode() {
        final boolean settingsOpen =
                getSupportFragmentManager().findFragmentByTag(SettingsFragment.TAG) != null;
        final WindowInsetsControllerCompat controller =
                WindowCompat.getInsetsController(getWindow(), getWindow().getDecorView());
        controller.setSystemBarsBehavior(
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
        controller.setAppearanceLightStatusBars(settingsOpen);
        controller.setAppearanceLightNavigationBars(settingsOpen);
        menuButton.setVisibility(settingsOpen ? View.GONE : View.VISIBLE);
        settingsContainer.setBackgroundColor(settingsOpen ? 0xFFFFFFFF : 0x00000000);
        settingsContainer.setClickable(settingsOpen);
        findViewById(R.id.story_panes).setImportantForAccessibility(settingsOpen
                ? View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
                : View.IMPORTANT_FOR_ACCESSIBILITY_AUTO);
        if (settingsOpen) {
            controller.show(WindowInsetsCompat.Type.systemBars());
        } else {
            controller.hide(WindowInsetsCompat.Type.systemBars());
        }
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus && menuButton != null) {
            updateDisplayMode();
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        logCurrentScreen();
        handler.postDelayed(ambientRefresh, AMBIENT_REFRESH_INTERVAL);
    }

    @Override
    protected void onPause() {
        handler.removeCallbacks(ambientRefresh);
        super.onPause();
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
        if (refreshing && !running && showRefreshFailure) {
            showRefreshFailure = false;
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
                            Sources.displayName(this, source),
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

    void showNewsMenu() {
        final PopupMenu popup = new PopupMenu(this, menuButton);
        popup.inflate(R.menu.menu);
        popup.setOnMenuItemClickListener(this::onNewsMenuItem);
        popup.show();
    }

    private boolean onNewsMenuItem(MenuItem item) {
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
        return false;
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
            showRefreshFailure = true;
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
        showRefreshFailure = true;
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
