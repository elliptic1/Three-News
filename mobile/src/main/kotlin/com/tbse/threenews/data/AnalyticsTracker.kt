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

class FirebaseAnalyticsTracker(
    private val context: Context,
) : AnalyticsTracker {

    private val firebaseAnalytics: FirebaseAnalytics? by lazy {
        runCatching {
            val apps = FirebaseApp.getApps(context)
            if (apps.isEmpty()) {
                FirebaseApp.initializeApp(context)
            }
            if (FirebaseApp.getApps(context).isNotEmpty()) {
                FirebaseAnalytics.getInstance(context)
            } else {
                null
            }
        }.getOrNull()
    }

    override fun logScreenView(screenName: String) {
        log(FirebaseAnalytics.Event.SCREEN_VIEW) {
            putString(FirebaseAnalytics.Param.SCREEN_NAME, screenName)
            putString(FirebaseAnalytics.Param.SCREEN_CLASS, screenName)
        }
    }

    override fun logStoryOpened(source: String, slotIndex: Int) {
        log(AnalyticsEvents.EVENT_STORY_OPENED) {
            putString(AnalyticsEvents.PARAM_SOURCE, source)
            putLong(AnalyticsEvents.PARAM_SLOT_INDEX, slotIndex.toLong())
        }
    }

    override fun logSourceChanged(source: String) {
        log(AnalyticsEvents.EVENT_SOURCE_CHANGED) {
            putString(AnalyticsEvents.PARAM_SOURCE, source)
        }
    }

    override fun logManualRefresh() {
        log(AnalyticsEvents.EVENT_MANUAL_REFRESH)
    }

    override fun logSettingChanged(settingName: String, value: String) {
        log(AnalyticsEvents.EVENT_SETTING_CHANGED) {
            putString(AnalyticsEvents.PARAM_SETTING_NAME, settingName)
            putString(AnalyticsEvents.PARAM_VALUE, value.take(100))
        }
    }

    override fun logWidgetStoryOpened() {
        log(AnalyticsEvents.EVENT_WIDGET_STORY_OPENED)
    }

    private inline fun log(eventName: String, buildParams: Bundle.() -> Unit = {}) {
        val analytics = firebaseAnalytics ?: return
        runCatching {
            val bundle = Bundle().apply(buildParams)
            analytics.logEvent(eventName, bundle)
        }
    }
}
