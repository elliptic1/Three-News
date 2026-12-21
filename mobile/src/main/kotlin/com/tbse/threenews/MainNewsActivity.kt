package com.tbse.threenews

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.browser.customtabs.CustomTabsIntent
import androidx.compose.animation.Crossfade
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.tbse.threenews.data.AnalyticsEvents
import com.tbse.threenews.ui.NewsViewModel
import com.tbse.threenews.ui.ambient.AmbientDisplayScreen
import com.tbse.threenews.ui.settings.SettingsScreen
import com.tbse.threenews.ui.theme.ThreeNewsTheme

class MainNewsActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleWidgetLaunch(intent)

        setContent {
            val viewModel: NewsViewModel = viewModel()
            val state by viewModel.uiState.collectAsStateWithLifecycle()

            LaunchedEffect(state.settings.keepScreenOn) {
                if (state.settings.keepScreenOn) {
                    window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                } else {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                }
            }

            ThreeNewsTheme {
                ThreeNewsRoot(
                    viewModel = viewModel,
                    onImmersiveChanged = { immersive -> applyImmersiveMode(immersive) },
                    onOpenUrl = { url -> openArticle(url) },
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleWidgetLaunch(intent)
    }

    private fun handleWidgetLaunch(launchIntent: Intent?) {
        if (launchIntent?.getBooleanExtra(MyAppWidget.EXTRA_FROM_WIDGET, false) == true) {
            val app = application as? ThreeNewsApplication
            app?.container?.analytics?.logWidgetStoryOpened()
            val storyUrl = launchIntent.getStringExtra(MyAppWidget.EXTRA_STORY_URL)
            launchIntent.removeExtra(MyAppWidget.EXTRA_FROM_WIDGET)
            launchIntent.removeExtra(MyAppWidget.EXTRA_STORY_URL)
            if (!storyUrl.isNullOrBlank()) {
                openArticle(storyUrl)
            }
        }
    }

    private fun applyImmersiveMode(immersive: Boolean) {
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        controller.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        if (immersive) {
            controller.hide(WindowInsetsCompat.Type.systemBars())
        } else {
            controller.show(WindowInsetsCompat.Type.systemBars())
        }
    }

    private fun openArticle(url: String) {
        val uri = runCatching { Uri.parse(url) }.getOrNull() ?: return
        runCatching {
            CustomTabsIntent.Builder()
                .setShowTitle(true)
                .build()
                .launchUrl(this, uri)
        }.onFailure {
            runCatching {
                startActivity(Intent(Intent.ACTION_VIEW, uri))
            }
        }
    }
}

private enum class AppScreen {
    AMBIENT,
    SETTINGS,
}

@Composable
private fun ThreeNewsRoot(
    viewModel: NewsViewModel,
    onImmersiveChanged: (Boolean) -> Unit,
    onOpenUrl: (String) -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var currentScreen by rememberSaveable { mutableStateOf(AppScreen.AMBIENT) }

    LaunchedEffect(currentScreen) {
        val screenName = when (currentScreen) {
            AppScreen.AMBIENT -> AnalyticsEvents.SCREEN_AMBIENT_DISPLAY
            AppScreen.SETTINGS -> AnalyticsEvents.SCREEN_SETTINGS
        }
        viewModel.onScreenViewed(screenName)
    }

    LaunchedEffect(currentScreen, state.settings.immersiveMode) {
        onImmersiveChanged(currentScreen == AppScreen.AMBIENT && state.settings.immersiveMode)
    }

    BackHandler(enabled = currentScreen == AppScreen.SETTINGS) {
        currentScreen = AppScreen.AMBIENT
    }

    Crossfade(targetState = currentScreen, label = "screen_crossfade") { screen ->
        when (screen) {
            AppScreen.AMBIENT -> AmbientDisplayScreen(
                state = state,
                onStoryClick = { story, slotIndex ->
                    viewModel.onStoryOpened(story, slotIndex)
                    onOpenUrl(story.link)
                },
                onManualRefresh = { viewModel.refreshNow(isManual = true) },
                onOpenSettings = { currentScreen = AppScreen.SETTINGS },
            )

            AppScreen.SETTINGS -> SettingsScreen(
                state = state,
                onBack = { currentScreen = AppScreen.AMBIENT },
                onSelectSource = viewModel::setSource,
                onKeepScreenOnChanged = viewModel::setKeepScreenOn,
                onImmersiveModeChanged = viewModel::setImmersiveMode,
                onImageFramingChanged = viewModel::setImageFraming,
                onKenBurnsChanged = viewModel::setKenBurnsEnabled,
                onTransitionStyleChanged = viewModel::setTransitionStyle,
                onCaptionDetailChanged = viewModel::setCaptionDetail,
                onTextSizeChanged = viewModel::setTextSize,
                onScrimStrengthChanged = viewModel::setScrimStrength,
                onShowPublishedTimeChanged = viewModel::setShowPublishedTime,
                onClockOverlayChanged = viewModel::setClockOverlay,
                onRefreshIntervalChanged = viewModel::setRefreshIntervalMinutes,
                onAllowMobileDataChanged = viewModel::setAllowMobileData,
                onManualRefresh = { viewModel.refreshNow(isManual = true) },
                onNightDimEnabledChanged = viewModel::setNightDimEnabled,
                onNightDimStartHourChanged = viewModel::setNightDimStartHour,
                onNightDimEndHourChanged = viewModel::setNightDimEndHour,
                onNightDimOpacityChanged = viewModel::setNightDimOpacity,
                onResetDefaults = viewModel::resetToDefaults,
            )
        }
    }
}
