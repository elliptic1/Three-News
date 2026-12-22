package com.tbse.threenews.data

import android.content.Context
import android.os.Bundle
import com.google.firebase.FirebaseApp
import com.google.firebase.analytics.FirebaseAnalytics

object AnalyticsEvents {
    const val SCREEN_AMBIENT_DISPLAY = "ambient_display"
    const val SCREEN_SETTINGS = "settings"

    const val EVENT_STORY_OPENED = "story_opened"
    const val EVENT_SOURCE_CHANGED = "source_changed"
    const val EVENT_MANUAL_REFRESH = "manual_refresh"
    const val EVENT_SETTING_CHANGED = "setting_changed"
    const val EVENT_WIDGET_STORY_OPENED = "widget_story_opened"

    const val PARAM_SOURCE = "source"
    const val PARAM_SLOT_INDEX = "slot_index"
    const val PARAM_SETTING_NAME = "setting_name"
    const val PARAM_VALUE = "value"
}

interface AnalyticsTracker {
    fun logScreenView(screenName: String)
    fun logStoryOpened(source: String, slotIndex: Int)
    fun logSourceChanged(source: String)
    fun logManualRefresh()
    fun logSettingChanged(settingName: String, value: String)
    fun logWidgetStoryOpened()
}

object NoOpAnalyticsTracker : AnalyticsTracker {
    override fun logScreenView(screenName: String) = Unit
    override fun logStoryOpened(source: String, slotIndex: Int) = Unit
    override fun logSourceChanged(source: String) = Unit
    override fun logManualRefresh() = Unit
    override fun logSettingChanged(settingName: String, value: String) = Unit
    override fun logWidgetStoryOpened() = Unit
}

internal data class AnalyticsEvent(val name: String, val parameters: Map<String, Any> = emptyMap())

internal class EventAnalyticsTracker(private val send: (AnalyticsEvent) -> Unit) : AnalyticsTracker {
    override fun logScreenView(screenName: String) {
        send(AnalyticsEvent(FirebaseAnalytics.Event.SCREEN_VIEW, mapOf(
            FirebaseAnalytics.Param.SCREEN_NAME to screenName,
            FirebaseAnalytics.Param.SCREEN_CLASS to screenName,
        )))
    }

    override fun logStoryOpened(source: String, slotIndex: Int) {
        require(slotIndex in 0..2)
        send(AnalyticsEvent(AnalyticsEvents.EVENT_STORY_OPENED, mapOf(
            AnalyticsEvents.PARAM_SOURCE to source,
            AnalyticsEvents.PARAM_SLOT_INDEX to slotIndex.toLong(),
        )))
    }

    override fun logSourceChanged(source: String) {
        send(AnalyticsEvent(AnalyticsEvents.EVENT_SOURCE_CHANGED, mapOf(AnalyticsEvents.PARAM_SOURCE to source)))
    }

    override fun logManualRefresh() {
        send(AnalyticsEvent(AnalyticsEvents.EVENT_MANUAL_REFRESH))
    }

    override fun logSettingChanged(settingName: String, value: String) {
        send(AnalyticsEvent(AnalyticsEvents.EVENT_SETTING_CHANGED, mapOf(
            AnalyticsEvents.PARAM_SETTING_NAME to settingName,
            AnalyticsEvents.PARAM_VALUE to value.take(100),
        )))
    }

    override fun logWidgetStoryOpened() {
        send(AnalyticsEvent(AnalyticsEvents.EVENT_WIDGET_STORY_OPENED))
    }
}

internal fun firebaseAnalyticsTracker(context: Context): AnalyticsTracker {
    val hasDefaultApp = FirebaseApp.getApps(context).any { it.name == FirebaseApp.DEFAULT_APP_NAME }
    if (!hasDefaultApp) return NoOpAnalyticsTracker
    val firebase = FirebaseAnalytics.getInstance(context)
    return EventAnalyticsTracker { event ->
        val bundle = Bundle()
        for ((key, value) in event.parameters) {
            when (value) {
                is String -> bundle.putString(key, value)
                is Long -> bundle.putLong(key, value)
            }
        }
        firebase.logEvent(event.name, bundle)
    }
}
