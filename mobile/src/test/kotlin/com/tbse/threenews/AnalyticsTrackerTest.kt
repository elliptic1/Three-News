package com.tbse.threenews

import com.tbse.threenews.data.AnalyticsEvent
import com.tbse.threenews.data.AnalyticsEvents
import com.tbse.threenews.data.EventAnalyticsTracker
import org.junit.Assert.assertEquals
import org.junit.Test

class AnalyticsTrackerTest {
    @Test
    fun emitsProductionPayloadsToTheEventSink() {
        val events = mutableListOf<AnalyticsEvent>()
        val tracker = EventAnalyticsTracker { events += it }
        tracker.logScreenView(AnalyticsEvents.SCREEN_AMBIENT_DISPLAY)
        tracker.logScreenView(AnalyticsEvents.SCREEN_SETTINGS)
        for (slot in 0..2) tracker.logStoryOpened("bbc", slot)
        tracker.logSourceChanged("wired")
        tracker.logManualRefresh()
        tracker.logSettingChanged("night_dim_enabled", "true")
        tracker.logWidgetStoryOpened()

        assertEquals(
            listOf(
                AnalyticsEvent("screen_view", mapOf("screen_name" to "ambient_display", "screen_class" to "ambient_display")),
                AnalyticsEvent("screen_view", mapOf("screen_name" to "settings", "screen_class" to "settings")),
                AnalyticsEvent("story_opened", mapOf("source" to "bbc", "slot_index" to 0L)),
                AnalyticsEvent("story_opened", mapOf("source" to "bbc", "slot_index" to 1L)),
                AnalyticsEvent("story_opened", mapOf("source" to "bbc", "slot_index" to 2L)),
                AnalyticsEvent("source_changed", mapOf("source" to "wired")),
                AnalyticsEvent("manual_refresh"),
                AnalyticsEvent("setting_changed", mapOf("setting_name" to "night_dim_enabled", "value" to "true")),
                AnalyticsEvent("widget_story_opened"),
            ),
            events,
        )
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsInvalidStorySlots() {
        EventAnalyticsTracker { error("Invalid slot reached analytics") }.logStoryOpened("bbc", 3)
    }
}
