package com.tbse.threenews

import androidx.datastore.preferences.core.emptyPreferences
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
import org.junit.Test
import java.io.File

class AmbientSettingsTest {

    @Test
    fun emptyPreferencesYieldsExpectedDefaults() {
        val defaults = SettingsPreferencesMapper.fromPreferences(emptyPreferences())
        assertEquals(AmbientSettings(), defaults)
        assertEquals(NewsSource.BBC_NEWS, defaults.source)
        assertEquals(true, defaults.keepScreenOn)
        assertEquals(true, defaults.immersiveMode)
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
            assertEquals(feed, cache.readLatest())
        } finally {
            tempDir.deleteRecursively()
        }
    }
}
