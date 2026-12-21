package com.tbse.threenews.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.tbse.threenews.MyAppWidget
import com.tbse.threenews.ThreeNewsApplication
import com.tbse.threenews.domain.AmbientSettings
import com.tbse.threenews.domain.CaptionDetail
import com.tbse.threenews.domain.ClockOverlay
import com.tbse.threenews.domain.ImageFraming
import com.tbse.threenews.domain.NewsSource
import com.tbse.threenews.domain.NewsStory
import com.tbse.threenews.domain.ScrimStrength
import com.tbse.threenews.domain.TextSize
import com.tbse.threenews.domain.TransitionStyle
import com.tbse.threenews.worker.NewsRefreshWorker
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class NewsUiState(
    val settings: AmbientSettings = AmbientSettings(),
    val stories: List<NewsStory> = emptyList(),
    val isRefreshing: Boolean = false,
    val lastUpdatedEpochMs: Long? = null,
    val errorMessage: String? = null,
)

class NewsViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as ThreeNewsApplication
    private val settingsRepo = app.container.settingsRepository
    private val newsRepo = app.container.newsRepository
    private val analytics = app.container.analytics

    private val _uiState = MutableStateFlow(NewsUiState())
    val uiState: StateFlow<NewsUiState> = _uiState.asStateFlow()

    private var refreshJob: Job? = null
    private var autoRefreshLoopJob: Job? = null

    init {
        viewModelScope.launch {
            settingsRepo.settings.collect { settings ->
                val previousSource = _uiState.value.settings.source
                val previousAllowMobile = _uiState.value.settings.allowMobileData
                val previousInterval = _uiState.value.settings.refreshIntervalMinutes

                _uiState.update { it.copy(settings = settings) }

                if (settings.allowMobileData != previousAllowMobile) {
                    NewsRefreshWorker.schedule(app, settings.allowMobileData)
                }

                if (_uiState.value.stories.isEmpty() || settings.source != previousSource) {
                    loadCachedAndRefresh(settings)
                }

                if (autoRefreshLoopJob == null || settings.refreshIntervalMinutes != previousInterval) {
                    restartAutoRefreshLoop(settings.refreshIntervalMinutes)
                }
            }
        }
    }

    private fun loadCachedAndRefresh(settings: AmbientSettings) {
        val cached = newsRepo.getCached(settings.source)
        if (cached != null) {
            _uiState.update {
                it.copy(
                    stories = cached.stories,
                    lastUpdatedEpochMs = cached.updatedAtEpochMs,
                    errorMessage = null,
                )
            }
        }
        refreshNow(isManual = false)
    }

    private fun restartAutoRefreshLoop(intervalMinutes: Int) {
        autoRefreshLoopJob?.cancel()
        autoRefreshLoopJob = viewModelScope.launch {
            val intervalMs = intervalMinutes.coerceAtLeast(1) * 60_000L
            while (isActive) {
                delay(intervalMs)
                refreshNow(isManual = false)
            }
        }
    }

    fun refreshNow(isManual: Boolean) {
        if (isManual) {
            analytics.logManualRefresh()
        }
        refreshJob?.cancel()
        refreshJob = viewModelScope.launch {
            val currentSettings = _uiState.value.settings
            _uiState.update { it.copy(isRefreshing = true, errorMessage = null) }
            val result = newsRepo.refresh(
                source = currentSettings.source,
                allowMobileData = currentSettings.allowMobileData,
            )
            _uiState.update {
                it.copy(
                    stories = if (result.stories.isNotEmpty()) result.stories else it.stories,
                    lastUpdatedEpochMs = result.updatedAtEpochMs ?: it.lastUpdatedEpochMs,
                    isRefreshing = false,
                    errorMessage = result.errorMessage,
                )
            }
            if (result.stories.isNotEmpty()) {
                MyAppWidget.updateAllWidgets(app)
            }
        }
    }

    fun onScreenViewed(screenName: String) {
        analytics.logScreenView(screenName)
    }

    fun onStoryOpened(story: NewsStory, slotIndex: Int) {
        analytics.logStoryOpened(story.sourceId, slotIndex)
    }

    fun setSource(source: NewsSource) {
        analytics.logSourceChanged(source.id)
        analytics.logSettingChanged("news_source", source.id)
        updateSetting { it.copy(source = source) }
    }

    fun setKeepScreenOn(enabled: Boolean) {
        analytics.logSettingChanged("keep_screen_on", enabled.toString())
        updateSetting { it.copy(keepScreenOn = enabled) }
    }

    fun setImmersiveMode(enabled: Boolean) {
        analytics.logSettingChanged("immersive_mode", enabled.toString())
        updateSetting { it.copy(immersiveMode = enabled) }
    }

    fun setImageFraming(framing: ImageFraming) {
        analytics.logSettingChanged("image_framing", framing.id)
        updateSetting { it.copy(imageFraming = framing) }
    }

    fun setKenBurnsEnabled(enabled: Boolean) {
        analytics.logSettingChanged("ken_burns_enabled", enabled.toString())
        updateSetting { it.copy(kenBurnsEnabled = enabled) }
    }

    fun setTransitionStyle(style: TransitionStyle) {
        analytics.logSettingChanged("transition_style", style.id)
        updateSetting { it.copy(transitionStyle = style) }
    }

    fun setCaptionDetail(detail: CaptionDetail) {
        analytics.logSettingChanged("caption_detail", detail.id)
        updateSetting { it.copy(captionDetail = detail) }
    }

    fun setTextSize(size: TextSize) {
        analytics.logSettingChanged("text_size", size.id)
        updateSetting { it.copy(textSize = size) }
    }

    fun setScrimStrength(strength: ScrimStrength) {
        analytics.logSettingChanged("scrim_strength", strength.id)
        updateSetting { it.copy(scrimStrength = strength) }
    }

    fun setShowPublishedTime(show: Boolean) {
        analytics.logSettingChanged("show_published_time", show.toString())
        updateSetting { it.copy(showPublishedTime = show) }
    }

    fun setClockOverlay(overlay: ClockOverlay) {
        analytics.logSettingChanged("clock_overlay", overlay.id)
        updateSetting { it.copy(clockOverlay = overlay) }
    }

    fun setRefreshIntervalMinutes(minutes: Int) {
        analytics.logSettingChanged("refresh_interval_minutes", minutes.toString())
        updateSetting { it.copy(refreshIntervalMinutes = minutes) }
    }

    fun setAllowMobileData(allowed: Boolean) {
        analytics.logSettingChanged("allow_mobile_data", allowed.toString())
        updateSetting { it.copy(allowMobileData = allowed) }
    }

    fun setNightDimEnabled(enabled: Boolean) {
        analytics.logSettingChanged("night_dim_enabled", enabled.toString())
        updateSetting { it.copy(nightDimEnabled = enabled) }
    }

    fun setNightDimStartHour(hour: Int) {
        analytics.logSettingChanged("night_dim_start_hour", hour.toString())
        updateSetting { it.copy(nightDimStartHour = hour) }
    }

    fun setNightDimEndHour(hour: Int) {
        analytics.logSettingChanged("night_dim_end_hour", hour.toString())
        updateSetting { it.copy(nightDimEndHour = hour) }
    }

    fun setNightDimOpacity(opacity: Float) {
        analytics.logSettingChanged("night_dim_opacity", String.format("%.2f", opacity))
        updateSetting { it.copy(nightDimOpacity = opacity) }
    }

    fun resetToDefaults() {
        analytics.logSettingChanged("reset_to_defaults", "true")
        viewModelScope.launch {
            settingsRepo.resetToDefaults()
        }
    }

    private fun updateSetting(transform: (AmbientSettings) -> AmbientSettings) {
        viewModelScope.launch {
            settingsRepo.update(transform)
        }
    }
}
