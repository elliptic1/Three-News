package com.tbse.threenews.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.migrations.SharedPreferencesMigration
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.toMutablePreferences
import androidx.datastore.preferences.preferencesDataStore
import com.tbse.threenews.domain.AmbientSettings
import com.tbse.threenews.domain.CaptionDetail
import com.tbse.threenews.domain.ClockOverlay
import com.tbse.threenews.domain.ImageFraming
import com.tbse.threenews.domain.NewsSource
import com.tbse.threenews.domain.ScrimStrength
import com.tbse.threenews.domain.TextSize
import com.tbse.threenews.domain.TransitionStyle
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.ambientSettingsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "ambient_settings",
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
    produceMigrations = { context ->
        listOf(
            SharedPreferencesMigration(context, "${context.packageName}_preferences", LegacySettings.keys) { old, current ->
                if (current.asMap().isNotEmpty()) current else {
                    current.toMutablePreferences().apply {
                        SettingsPreferencesMapper.writeToPreferences(this, LegacySettings.decode(old.getAll()))
                    }
                }
            },
        )
    },
)

object SettingsPreferencesMapper {
    val KEY_SOURCE = stringPreferencesKey("news_source")
    val KEY_KEEP_SCREEN_ON = booleanPreferencesKey("keep_screen_on")
    val KEY_IMMERSIVE_MODE = booleanPreferencesKey("immersive_mode")
    val KEY_IMAGE_FRAMING = stringPreferencesKey("image_framing")
    val KEY_KEN_BURNS = booleanPreferencesKey("ken_burns_enabled")
    val KEY_TRANSITION_STYLE = stringPreferencesKey("transition_style")
    val KEY_CAPTION_DETAIL = stringPreferencesKey("caption_detail")
    val KEY_TEXT_SIZE = stringPreferencesKey("text_size")
    val KEY_SCRIM_STRENGTH = stringPreferencesKey("scrim_strength")
    val KEY_SHOW_PUBLISHED_TIME = booleanPreferencesKey("show_published_time")
    val KEY_CLOCK_OVERLAY = stringPreferencesKey("clock_overlay")
    val KEY_REFRESH_INTERVAL = intPreferencesKey("refresh_interval_minutes")
    val KEY_ALLOW_MOBILE_DATA = booleanPreferencesKey("allow_mobile_data")
    val KEY_NIGHT_DIM_ENABLED = booleanPreferencesKey("night_dim_enabled")
    val KEY_NIGHT_DIM_START_HOUR = intPreferencesKey("night_dim_start_hour")
    val KEY_NIGHT_DIM_END_HOUR = intPreferencesKey("night_dim_end_hour")
    val KEY_NIGHT_DIM_OPACITY = floatPreferencesKey("night_dim_opacity")

    fun fromPreferences(prefs: Preferences): AmbientSettings = AmbientSettings(
        source = NewsSource.fromId(prefs[KEY_SOURCE]),
        keepScreenOn = prefs[KEY_KEEP_SCREEN_ON] ?: true,
        immersiveMode = prefs[KEY_IMMERSIVE_MODE] ?: true,
        imageFraming = ImageFraming.fromId(prefs[KEY_IMAGE_FRAMING]),
        kenBurnsEnabled = prefs[KEY_KEN_BURNS] ?: true,
        transitionStyle = TransitionStyle.fromId(prefs[KEY_TRANSITION_STYLE]),
        captionDetail = CaptionDetail.fromId(prefs[KEY_CAPTION_DETAIL]),
        textSize = TextSize.fromId(prefs[KEY_TEXT_SIZE]),
        scrimStrength = ScrimStrength.fromId(prefs[KEY_SCRIM_STRENGTH]),
        showPublishedTime = prefs[KEY_SHOW_PUBLISHED_TIME] ?: true,
        clockOverlay = ClockOverlay.fromId(prefs[KEY_CLOCK_OVERLAY]),
        refreshIntervalMinutes = AmbientSettings.normalizeRefreshInterval(prefs[KEY_REFRESH_INTERVAL]),
        allowMobileData = prefs[KEY_ALLOW_MOBILE_DATA] ?: true,
        nightDimEnabled = prefs[KEY_NIGHT_DIM_ENABLED] ?: false,
        nightDimStartHour = AmbientSettings.normalizeHour(
            prefs[KEY_NIGHT_DIM_START_HOUR] ?: AmbientSettings.DEFAULT_NIGHT_START_HOUR
        ),
        nightDimEndHour = AmbientSettings.normalizeHour(
            prefs[KEY_NIGHT_DIM_END_HOUR] ?: AmbientSettings.DEFAULT_NIGHT_END_HOUR
        ),
        nightDimOpacity = AmbientSettings.normalizeNightOpacity(prefs[KEY_NIGHT_DIM_OPACITY]),
    )

    fun writeToPreferences(prefs: MutablePreferences, settings: AmbientSettings) {
        prefs[KEY_SOURCE] = settings.source.id
        prefs[KEY_KEEP_SCREEN_ON] = settings.keepScreenOn
        prefs[KEY_IMMERSIVE_MODE] = settings.immersiveMode
        prefs[KEY_IMAGE_FRAMING] = settings.imageFraming.id
        prefs[KEY_KEN_BURNS] = settings.kenBurnsEnabled
        prefs[KEY_TRANSITION_STYLE] = settings.transitionStyle.id
        prefs[KEY_CAPTION_DETAIL] = settings.captionDetail.id
        prefs[KEY_TEXT_SIZE] = settings.textSize.id
        prefs[KEY_SCRIM_STRENGTH] = settings.scrimStrength.id
        prefs[KEY_SHOW_PUBLISHED_TIME] = settings.showPublishedTime
        prefs[KEY_CLOCK_OVERLAY] = settings.clockOverlay.id
        prefs[KEY_REFRESH_INTERVAL] = AmbientSettings.normalizeRefreshInterval(settings.refreshIntervalMinutes)
        prefs[KEY_ALLOW_MOBILE_DATA] = settings.allowMobileData
        prefs[KEY_NIGHT_DIM_ENABLED] = settings.nightDimEnabled
        prefs[KEY_NIGHT_DIM_START_HOUR] = AmbientSettings.normalizeHour(settings.nightDimStartHour)
        prefs[KEY_NIGHT_DIM_END_HOUR] = AmbientSettings.normalizeHour(settings.nightDimEndHour)
        prefs[KEY_NIGHT_DIM_OPACITY] = AmbientSettings.normalizeNightOpacity(settings.nightDimOpacity)
    }
}

class SettingsRepository(
    private val dataStore: DataStore<Preferences>,
) {
    constructor(context: Context) : this(context.applicationContext.ambientSettingsDataStore)

    val settings: Flow<AmbientSettings> = dataStore.data.map(SettingsPreferencesMapper::fromPreferences)

    suspend fun update(transform: (AmbientSettings) -> AmbientSettings): Boolean {
        var changed = false
        dataStore.edit { prefs ->
            val current = SettingsPreferencesMapper.fromPreferences(prefs)
            val updated = transform(current)
            changed = updated != current
            if (changed) SettingsPreferencesMapper.writeToPreferences(prefs, updated)
        }
        return changed
    }

    suspend fun resetToDefaults(): NewsSource {
        var previousSource = AmbientSettings().source
        dataStore.edit { prefs ->
            previousSource = SettingsPreferencesMapper.fromPreferences(prefs).source
            prefs.clear()
            SettingsPreferencesMapper.writeToPreferences(prefs, AmbientSettings())
        }
        return previousSource
    }
}
