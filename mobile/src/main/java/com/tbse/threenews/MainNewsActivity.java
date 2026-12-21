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
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityManager;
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

import java.util.Calendar;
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

    private static final long MENU_IDLE_TIMEOUT = 5_000L;
    private static final long ONE_MINUTE = 60_000L;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final NewsStoryFragment[] fragments = new NewsStoryFragment[3];
    private View progress;
    private View menuButton;
    private View menuAnchor;
    private View storyPanes;
    private View nightOverlay;
    private SharedPreferences prefs;
    private boolean resumed;
    private PopupMenu newsPopup;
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
            scheduleAmbientRefresh();
        }
    };

    private final Runnable updateTime = new Runnable() {
        @Override
        public void run() {
            updateNightDimming();
            for (NewsStoryFragment fragment : fragments) {
                fragment.updateStoryAge();
            }
            handler.postDelayed(this, ONE_MINUTE - System.currentTimeMillis() % ONE_MINUTE);
        }
    };

    private final Runnable fadeMenu = this::fadeMenuButton;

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
        prefs = PreferenceManager.getDefaultSharedPreferences(this);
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
        menuAnchor = findViewById(R.id.news_menu_anchor);
        storyPanes = findViewById(R.id.story_panes);
        nightOverlay = findViewById(R.id.night_overlay);
        menuButton = findViewById(R.id.news_menu);
        menuButton.setOnFocusChangeListener((view, focused) -> {
            if (focused) {
                updateMenuButton();
            } else if (menuButton.getVisibility() == View.VISIBLE) {
                scheduleMenuFade();
            }
        });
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

        final Insets bars = prefs.getBoolean(NewsSettings.IMMERSIVE, true)
                ? Insets.NONE : insets.getInsetsIgnoringVisibility(WindowInsetsCompat.Type.systemBars());
        storyPanes.setPadding(bars.left, bars.top, bars.right, bars.bottom);

        final boolean rtl = root.getLayoutDirection() == View.LAYOUT_DIRECTION_RTL;
        final int margin = getResources().getDimensionPixelSize(R.dimen.news_menu_margin);
        final FrameLayout.LayoutParams params = (FrameLayout.LayoutParams) menuAnchor.getLayoutParams();
        params.topMargin = margin + controls.top;
        params.setMarginEnd(margin + (rtl ? controls.left : controls.right));
        menuAnchor.setLayoutParams(params);
        settingsContainer.setPadding(settings.left, settings.top, settings.right, settings.bottom);

        final boolean landscape =
                getResources().getConfiguration().orientation == Configuration.ORIENTATION_LANDSCAPE;
        for (int i = 0; i < fragments.length; i++) {
            final boolean leftEdge = !landscape || ((i == 0) != rtl);
            final boolean rightEdge = !landscape || !leftEdge;
            final boolean bottomEdge = i == 2 || (landscape && i == 0);
            fragments[i].setCaptionInsets(Insets.of(leftEdge ? Math.max(0, cutout.left - bars.left) : 0,
                    0, rightEdge ? Math.max(0, cutout.right - bars.right) : 0,
                    bottomEdge ? Math.max(0, cutout.bottom - bars.bottom) : 0));
        }
    }

    private SettingsFragment settingsFragment() {
        return (SettingsFragment) getSupportFragmentManager().findFragmentByTag(SettingsFragment.TAG);
    }

    private void updateDisplayMode() {
        final boolean settingsOpen = settingsFragment() != null;
        final WindowInsetsControllerCompat controller =
                WindowCompat.getInsetsController(getWindow(), getWindow().getDecorView());
        controller.setSystemBarsBehavior(
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
        controller.setAppearanceLightStatusBars(settingsOpen);
        controller.setAppearanceLightNavigationBars(settingsOpen);
        settingsContainer.setBackgroundColor(settingsOpen ? 0xFFFFFFFF : 0x00000000);
        settingsContainer.setClickable(settingsOpen);
        final int accessibility = settingsOpen ? View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
                : View.IMPORTANT_FOR_ACCESSIBILITY_AUTO;
        storyPanes.setVisibility(settingsOpen ? View.INVISIBLE : View.VISIBLE);
        statusText.setImportantForAccessibility(accessibility);
        progress.setImportantForAccessibility(accessibility);
        if (settingsOpen || !prefs.getBoolean(NewsSettings.IMMERSIVE, true)) {
            controller.show(WindowInsetsCompat.Type.systemBars());
        } else {
            controller.hide(WindowInsetsCompat.Type.systemBars());
        }
        ViewCompat.requestApplyInsets(findViewById(R.id.root));
        updateKeepScreenOn();
        updateMenuButton();
        updateNightDimming();
        updateStoryDisplay();
    }

    private void updateKeepScreenOn() {
        if (prefs.getBoolean(NewsSettings.KEEP_SCREEN_ON, true)) {
            getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        } else {
            getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        }
    }

    private void updateNightDimming() {
        final int hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
        final boolean dim = settingsFragment() == null && prefs.getBoolean(NewsSettings.NIGHT_DIM, false)
                && NewsSettings.isNightHour(hour,
                        NewsSettings.hour(prefs.getString(NewsSettings.NIGHT_START, "22"), 22),
                        NewsSettings.hour(prefs.getString(NewsSettings.NIGHT_END, "7"), 7));
        final float brightness = dim ? 0.12f : WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE;
        final WindowManager.LayoutParams attributes = getWindow().getAttributes();
        if (attributes.screenBrightness != brightness) {
            attributes.screenBrightness = brightness;
            getWindow().setAttributes(attributes);
        }
        nightOverlay.setVisibility(dim ? View.VISIBLE : View.GONE);
    }

    private void updateStoryDisplay() {
        final boolean animate = resumed && settingsFragment() == null;
        for (NewsStoryFragment fragment : fragments) {
            fragment.applySettings(prefs, animate);
        }
    }

    private void updateMenuButton() {
        menuButton.animate().cancel();
        menuButton.setAlpha(1f);
        final boolean visible = settingsFragment() == null
                && (storyCount == 0 || !prefs.getBoolean(NewsSettings.HIDE_MENU, false));
        menuButton.setVisibility(visible ? View.VISIBLE : View.INVISIBLE);
        scheduleMenuFade();
    }

    private void scheduleMenuFade() {
        handler.removeCallbacks(fadeMenu);
        if (resumed && storyCount > 0 && newsPopup == null && menuButton.getVisibility() == View.VISIBLE
                && !menuButton.hasFocus() && prefs.getBoolean(NewsSettings.AUTO_HIDE_MENU, false)) {
            handler.postDelayed(fadeMenu, MENU_IDLE_TIMEOUT);
        }
    }

    private void fadeMenuButton() {
        final AccessibilityManager accessibility = getSystemService(AccessibilityManager.class);
        if (accessibility != null && accessibility.isTouchExplorationEnabled()) {
            return;
        }
        menuButton.animate().alpha(0.28f).setDuration(300).start();
    }

    @Override
    public boolean dispatchTouchEvent(MotionEvent event) {
        final boolean handled = super.dispatchTouchEvent(event);
        if (event.getActionMasked() == MotionEvent.ACTION_DOWN
                || event.getActionMasked() == MotionEvent.ACTION_UP) {
            updateMenuButton();
        }
        return handled;
    }

    private void scheduleAmbientRefresh() {
        handler.removeCallbacks(ambientRefresh);
        if (resumed) {
            final long interval = NewsSettings.refreshIntervalMillis(
                    prefs.getString(NewsSettings.REFRESH_INTERVAL, "5"));
            handler.postDelayed(ambientRefresh, interval);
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
        resumed = true;
        updateDisplayMode();
        updateTime.run();
        scheduleAmbientRefresh();
        logCurrentScreen();
    }

    @Override
    protected void onPause() {
        resumed = false;
        handler.removeCallbacks(ambientRefresh);
        handler.removeCallbacks(fadeMenu);
        handler.removeCallbacks(updateTime);
        menuButton.animate().cancel();
        updateStoryDisplay();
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
        prefs.registerOnSharedPreferenceChangeListener(this);
        updateDisplayMode();
        render();
    }

    @Override
    protected void onStop() {
        getContentResolver().unregisterContentObserver(storiesObserver);
        prefs.unregisterOnSharedPreferenceChangeListener(this);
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
            if (status != NewsRepository.Status.OK) {
                if (storyCount > 0) {
                    Toast.makeText(this, getString(R.string.refresh_failed_showing_saved,
                            getString(messageFor(status))), Toast.LENGTH_LONG).show();
                } else if (settingsFragment() != null) {
                    Toast.makeText(this, messageFor(status), Toast.LENGTH_LONG).show();
                }
            }
        }
        refreshing = running;
        updateRefreshSummary();
        render();
    }

    private void render() {
        final boolean wasEmpty = storyCount == 0;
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
                            source, c.getLong(c.getColumnIndexOrThrow(DATE)));
                    storyCount++;
                } else {
                    fragments[i].clear();
                }
            }
        }
        if (wasEmpty != (storyCount == 0)) {
            updateMenuButton();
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
        if (newsPopup != null || settingsFragment() != null) {
            return;
        }
        final PopupMenu popup = new PopupMenu(this, menuAnchor);
        newsPopup = popup;
        handler.removeCallbacks(fadeMenu);
        popup.inflate(R.menu.menu);
        popup.setOnMenuItemClickListener(this::onNewsMenuItem);
        popup.setOnDismissListener(menu -> {
            newsPopup = null;
            scheduleMenuFade();
        });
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
        } else {
            switch (key) {
                case NewsSettings.KEEP_SCREEN_ON -> updateKeepScreenOn();
                case NewsSettings.IMMERSIVE -> updateDisplayMode();
                case NewsSettings.HIDE_MENU, NewsSettings.AUTO_HIDE_MENU -> updateMenuButton();
                case NewsSettings.PHOTO_TRANSITION, NewsSettings.PHOTO_MOTION, NewsSettings.PHOTO_SCALE,
                        NewsSettings.HEADLINE_SIZE, NewsSettings.SHOW_OUTLET, NewsSettings.SHOW_STORY_AGE,
                        NewsSettings.CAPTION_SCRIM -> updateStoryDisplay();
                case NewsSettings.REFRESH_INTERVAL -> scheduleAmbientRefresh();
                case NewsSettings.NIGHT_DIM, NewsSettings.NIGHT_START, NewsSettings.NIGHT_END ->
                        updateNightDimming();
                case NewsRepository.PREF_LAST_SUCCESS -> updateRefreshSummary();
            }
        }
    }

    boolean isRefreshing() {
        return refreshing;
    }

    private void updateRefreshSummary() {
        final SettingsFragment settings = settingsFragment();
        if (settings != null) {
            settings.updateRefreshSummary();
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
        updateRefreshSummary();
        render();
        RefreshScheduler.refreshNow(this);
    }

    void refreshFromUser() {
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
