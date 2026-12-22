package com.tbse.threenews

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.emptyPreferences
import com.tbse.threenews.data.LegacySettings
import com.tbse.threenews.data.SettingsRepository
import androidx.datastore.preferences.core.mutablePreferencesOf
import com.tbse.threenews.data.CachedFeed
import com.tbse.threenews.data.NewsCache
import com.tbse.threenews.data.SettingsPreferencesMapper
import com.tbse.threenews.domain.AmbientSettings
import com.tbse.threenews.domain.CaptionDetail
import com.tbse.threenews.domain.ClockOverlay
import com.tbse.threenews.domain.ImageFraming
import com.tbse.threenews.domain.NewsSource
import com.tbse.threenews.domain.NewsStory
import com.tbse.threenews.domain.ScrimStrength
import com.tbse.threenews.domain.TextSize
import com.tbse.threenews.domain.TransitionStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Test
import java.io.File

class AmbientSettingsTest {
    @get:Rule
    val directory = TemporaryFolder()

    @Test
    fun emptyPreferencesYieldsExpectedDefaults() {
        val defaults = SettingsPreferencesMapper.fromPreferences(emptyPreferences())
        assertEquals(AmbientSettings(), defaults)
        assertEquals(NewsSource.BBC_NEWS, defaults.source)
        assertEquals(true, defaults.keepScreenOn)
        assertEquals(true, defaults.immersiveMode)
        assertEquals(true, defaults.kenBurnsEnabled)
        assertEquals(5, defaults.refreshIntervalMinutes)
        assertEquals(22, defaults.nightDimStartHour)
        assertEquals(7, defaults.nightDimEndHour)
    }

    @Test
    fun roundTripsCustomSettingsThroughPreferences() {
        val custom = AmbientSettings(
            source = NewsSource.ARS_TECHNICA,
            keepScreenOn = false,
            immersiveMode = false,
            imageFraming = ImageFraming.FIT,
            kenBurnsEnabled = false,
            transitionStyle = TransitionStyle.INSTANT,
            captionDetail = CaptionDetail.MINIMAL,
            textSize = TextSize.LARGE,
            scrimStrength = ScrimStrength.STRONG,
            showPublishedTime = false,
            clockOverlay = ClockOverlay.BOTTOM_RIGHT,
            refreshIntervalMinutes = 15,
            allowMobileData = false,
            nightDimEnabled = true,
            nightDimStartHour = 21,
            nightDimEndHour = 6,
            nightDimOpacity = 0.72f,
        )

        val prefs = mutablePreferencesOf()
        SettingsPreferencesMapper.writeToPreferences(prefs, custom)
        val restored = SettingsPreferencesMapper.fromPreferences(prefs)
        assertEquals(custom, restored)
    }

    @Test
    fun resetRestoresEveryDefaultInDataStore() = runTest {
        val file = File(directory.root, "ambient.preferences_pb")
        val repo = SettingsRepository(PreferenceDataStoreFactory.create(scope = backgroundScope) { file })
        repo.update {
            it.copy(source = NewsSource.WIRED, allowMobileData = false, nightDimEnabled = true, nightDimStartHour = 20)
        }
        assertEquals(NewsSource.WIRED, repo.settings.first().source)
        repo.resetToDefaults()
        assertEquals(AmbientSettings(), repo.settings.first())
    }

    @Test
    fun migratesSourceAndMobileDataFromVersionOne() {
        val settings = LegacySettings.decode(mapOf(
            "news_source" to "arstechnica",
            "allow-mobile-data" to false,
            "photo_scale" to "fit",
            "foreground_refresh_interval" to "60",
            "night_start" to "25",
        ))
        assertEquals(NewsSource.ARS_TECHNICA, settings.source)
        assertEquals(false, settings.allowMobileData)
        assertEquals(ImageFraming.FIT, settings.imageFraming)
        assertEquals(30, settings.refreshIntervalMinutes)
        assertEquals(22, settings.nightDimStartHour)
    }

    @Test
    fun cachesAndRestoresFeedsOffline() {
        val tempDir = File(System.getProperty("java.io.tmpdir"), "threenews-cache-test-${System.nanoTime()}")
        try {
            val cache = NewsCache(tempDir)
            val feed = CachedFeed(
                sourceId = NewsSource.WIRED.id,
                updatedAtEpochMs = 1_766_300_000_000L,
                stories = listOf(
                    NewsStory(
                        title = "Cached Headline",
                        link = "https://wired.com/story/1",
                        imageUrl = "https://wired.com/img.jpg",
                        publishedAtEpochMs = 1_766_299_000_000L,
                        sourceId = NewsSource.WIRED.id,
                        sourceName = NewsSource.WIRED.displayName,
                    )
                ),
            )
            cache.write(feed, NewsSource.WIRED)
            val readBack = cache.read(NewsSource.WIRED)
            assertNotNull(readBack)
            assertEquals(feed, readBack)
            assertNull(cache.read(NewsSource.BBC_NEWS))
        } finally {
            tempDir.deleteRecursively()
        }
    }
}
