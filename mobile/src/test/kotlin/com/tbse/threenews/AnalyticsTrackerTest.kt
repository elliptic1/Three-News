package com.tbse.threenews

import com.tbse.threenews.data.AnalyticsEvents
import com.tbse.threenews.data.AnalyticsTracker
import org.junit.Assert.assertEquals
import org.junit.Test

private class FakeAnalyticsTracker : AnalyticsTracker {
    val events = mutableListOf<Pair<String, Map<String, String>>>()

    override fun logScreenView(screenName: String) {
        events += "screen_view" to mapOf("screen_name" to screenName)
    }

    override fun logStoryOpened(source: String, slotIndex: Int) {
        events += AnalyticsEvents.EVENT_STORY_OPENED to mapOf(
            AnalyticsEvents.PARAM_SOURCE to source,
            AnalyticsEvents.PARAM_SLOT_INDEX to slotIndex.toString(),
        )
    }

    override fun logSourceChanged(source: String) {
        events += AnalyticsEvents.EVENT_SOURCE_CHANGED to mapOf(
            AnalyticsEvents.PARAM_SOURCE to source,
        )
    }

    override fun logManualRefresh() {
        events += AnalyticsEvents.EVENT_MANUAL_REFRESH to emptyMap()
    }

    override fun logSettingChanged(settingName: String, value: String) {
        events += AnalyticsEvents.EVENT_SETTING_CHANGED to mapOf(
            AnalyticsEvents.PARAM_SETTING_NAME to settingName,
            AnalyticsEvents.PARAM_VALUE to value,
        )
    }

    override fun logWidgetStoryOpened() {
        events += AnalyticsEvents.EVENT_WIDGET_STORY_OPENED to emptyMap()
    }
}

class AnalyticsTrackerTest {

    @Test
    fun recordsAllExpectedThreeNewsEvents() {
        val tracker = FakeAnalyticsTracker()
        tracker.logScreenView(AnalyticsEvents.SCREEN_AMBIENT_DISPLAY)
        tracker.logScreenView(AnalyticsEvents.SCREEN_SETTINGS)
        tracker.logStoryOpened("bbc", 0)
        tracker.logSourceChanged("wired")
        tracker.logManualRefresh()
        tracker.logSettingChanged("night_dim_enabled", "true")
        tracker.logWidgetStoryOpened()

        assertEquals(7, tracker.events.size)
        assertEquals("screen_view" to mapOf("screen_name" to "ambient_display"), tracker.events[0])
        assertEquals("screen_view" to mapOf("screen_name" to "settings"), tracker.events[1])
        assertEquals("story_opened" to mapOf("source" to "bbc", "slot_index" to "0"), tracker.events[2])
        assertEquals("source_changed" to mapOf("source" to "wired"), tracker.events[3])
        assertEquals("manual_refresh" to emptyMap<String, String>(), tracker.events[4])
        assertEquals(
            "setting_changed" to mapOf("setting_name" to "night_dim_enabled", "value" to "true"),
            tracker.events[5],
        )
        assertEquals("widget_story_opened" to emptyMap<String, String>(), tracker.events[6])
    }
}
