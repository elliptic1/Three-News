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
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import java.io.IOException
import java.util.Locale
import kotlinx.coroutines.launch

data class NewsUiState(
    val settings: AmbientSettings = AmbientSettings(),
    val stories: List<NewsStory> = emptyList(),
    val isRefreshing: Boolean = false,
    val lastUpdatedEpochMs: Long? = null,
    val errorMessage: String? = null,
    val settingsError: String? = null,
)

class NewsViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as ThreeNewsApplication
    private val settingsRepo = app.container.settingsRepository
    private val newsRepo = app.container.newsRepository
    private val analytics = app.container.analytics

    private val _uiState = MutableStateFlow(NewsUiState(isRefreshing = true))
    val uiState: StateFlow<NewsUiState> = _uiState.asStateFlow()

    private val refreshPlans = MutableStateFlow<RefreshPlan?>(null)
    private val refreshRequests = MutableStateFlow(0L)

    init {
        viewModelScope.launch {
            settingsRepo.settings.collect { settings ->
                val newSource = settings.source != refreshPlans.value?.source
                if (newSource) {
                    val cached = newsRepo.getCached(settings.source)
                    _uiState.update {
                        NewsUiState(settings, cached?.stories.orEmpty(), lastUpdatedEpochMs = cached?.updatedAtEpochMs)
                    }
                } else {
                    _uiState.update { it.copy(settings = settings) }
                }
                refreshPlans.value = RefreshPlan(settings.source, settings.refreshIntervalMinutes, settings.allowMobileData)
            }
        }
    }

    suspend fun refreshWhileVisible() {
        combine(refreshPlans, refreshRequests) { plan, request -> plan?.let { it to request } }
            .collectLatest { request ->
                val plan = request?.first ?: return@collectLatest
                while (true) {
                    refresh(plan)
                    delay(plan.intervalMinutes * 60_000L)
                }
            }
    }

    fun refreshNow() {
        analytics.logManualRefresh()
        refreshRequests.value++
    }

    private suspend fun refresh(plan: RefreshPlan) {
        _uiState.update { it.copy(isRefreshing = true, errorMessage = null) }
        try {
            val result = newsRepo.refresh(plan.source, plan.allowMobileData)
            _uiState.update {
                if (it.settings.source != plan.source) it else it.copy(
                    stories = result.stories,
                    lastUpdatedEpochMs = result.updatedAtEpochMs,
                    errorMessage = result.errorMessage,
                )
            }
            if (result.errorMessage == null) MyAppWidget.updateAllWidgets(app)
        } finally {
            _uiState.update { it.copy(isRefreshing = false) }
        }
    }

    private data class RefreshPlan(
        val source: NewsSource,
        val intervalMinutes: Int,
        val allowMobileData: Boolean,
    )

    fun onScreenViewed(screenName: String) {
        analytics.logScreenView(screenName)
    }

    fun onStoryOpened(story: NewsStory, slotIndex: Int) {
        analytics.logStoryOpened(story.sourceId, slotIndex)
    }

    fun setSource(source: NewsSource) {
        updateSetting("news_source", source.id) { it.copy(source = source) }
    }

    fun setKeepScreenOn(enabled: Boolean) {
        updateSetting("keep_screen_on", enabled.toString()) { it.copy(keepScreenOn = enabled) }
    }

    fun setImmersiveMode(enabled: Boolean) {
        updateSetting("immersive_mode", enabled.toString()) { it.copy(immersiveMode = enabled) }
    }

    fun setImageFraming(framing: ImageFraming) {
        updateSetting("image_framing", framing.id) { it.copy(imageFraming = framing) }
    }

    fun setKenBurnsEnabled(enabled: Boolean) {
        updateSetting("ken_burns_enabled", enabled.toString()) { it.copy(kenBurnsEnabled = enabled) }
    }

    fun setTransitionStyle(style: TransitionStyle) {
        updateSetting("transition_style", style.id) { it.copy(transitionStyle = style) }
    }

    fun setCaptionDetail(detail: CaptionDetail) {
        updateSetting("caption_detail", detail.id) { it.copy(captionDetail = detail) }
    }

    fun setTextSize(size: TextSize) {
        updateSetting("text_size", size.id) { it.copy(textSize = size) }
    }

    fun setScrimStrength(strength: ScrimStrength) {
        updateSetting("scrim_strength", strength.id) { it.copy(scrimStrength = strength) }
    }

    fun setShowPublishedTime(show: Boolean) {
        updateSetting("show_published_time", show.toString()) { it.copy(showPublishedTime = show) }
    }

    fun setClockOverlay(overlay: ClockOverlay) {
        updateSetting("clock_overlay", overlay.id) { it.copy(clockOverlay = overlay) }
    }

    fun setRefreshIntervalMinutes(minutes: Int) {
        updateSetting("refresh_interval_minutes", minutes.toString()) { it.copy(refreshIntervalMinutes = minutes) }
    }

    fun setAllowMobileData(allowed: Boolean) {
        updateSetting("allow_mobile_data", allowed.toString()) { it.copy(allowMobileData = allowed) }
    }

    fun setNightDimEnabled(enabled: Boolean) {
        updateSetting("night_dim_enabled", enabled.toString()) { it.copy(nightDimEnabled = enabled) }
    }

    fun setNightDimStartHour(hour: Int) {
        updateSetting("night_dim_start_hour", hour.toString()) { it.copy(nightDimStartHour = hour) }
    }

    fun setNightDimEndHour(hour: Int) {
        updateSetting("night_dim_end_hour", hour.toString()) { it.copy(nightDimEndHour = hour) }
    }

    fun setNightDimOpacity(opacity: Float) {
        updateSetting("night_dim_opacity", String.format(Locale.ROOT, "%.2f", opacity)) { it.copy(nightDimOpacity = opacity) }
    }

    fun resetToDefaults() {
        saveSettings {
            val previousSource = settingsRepo.resetToDefaults()
            val defaultSource = AmbientSettings().source
            analytics.logSettingChanged("reset_to_defaults", "true")
            if (previousSource != defaultSource) analytics.logSourceChanged(defaultSource.id)
        }
    }

    private fun updateSetting(name: String, value: String, transform: (AmbientSettings) -> AmbientSettings) {
        saveSettings {
            if (settingsRepo.update(transform)) {
                if (name == "news_source") analytics.logSourceChanged(value)
                analytics.logSettingChanged(name, value)
            }
        }
    }

    private fun saveSettings(action: suspend () -> Unit) {
        viewModelScope.launch {
            try {
                action()
                _uiState.update { it.copy(settingsError = null) }
            } catch (_: IOException) {
                _uiState.update { it.copy(settingsError = "Couldn't save settings. Try again.") }
            }
        }
    }
}
