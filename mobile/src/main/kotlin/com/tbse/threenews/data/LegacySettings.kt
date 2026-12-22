package com.tbse.threenews.data

import com.tbse.threenews.domain.AmbientSettings
import com.tbse.threenews.domain.CaptionDetail
import com.tbse.threenews.domain.ImageFraming
import com.tbse.threenews.domain.NewsSource
import com.tbse.threenews.domain.ScrimStrength
import com.tbse.threenews.domain.TextSize
import com.tbse.threenews.domain.TransitionStyle

/** Imports 1.x preferences into DataStore while preserving the 2.0 defaults for new controls. */
internal object LegacySettings {
    val keys = setOf(
        "news_source", "keep_screen_on", "immersive", "photo_scale", "photo_motion",
        "photo_transition", "show_outlet", "headline_size", "caption_scrim", "show_story_age",
        "foreground_refresh_interval", "allow-mobile-data", "night_dim", "night_start", "night_end",
    )

    fun decode(values: Map<String, Any?>): AmbientSettings {
        val defaults = AmbientSettings()
        fun flag(key: String, default: Boolean) = values[key] as? Boolean ?: default
        fun hour(key: String, default: Int) =
            (values[key] as? String)?.toIntOrNull()?.takeIf { it in 0..23 } ?: default

        val source = when (values["news_source"]) {
            "skynews" -> NewsSource.SKY_NEWS
            "arstechnica" -> NewsSource.ARS_TECHNICA
            else -> NewsSource.fromId(values["news_source"] as? String)
        }
        val interval = (values["foreground_refresh_interval"] as? String)?.toIntOrNull()
        val scrim = values["caption_scrim"] as? String
        return defaults.copy(
            source = source,
            keepScreenOn = flag("keep_screen_on", defaults.keepScreenOn),
            immersiveMode = flag("immersive", defaults.immersiveMode),
            imageFraming = ImageFraming.fromId(values["photo_scale"] as? String),
            kenBurnsEnabled = flag("photo_motion", defaults.kenBurnsEnabled),
            transitionStyle = TransitionStyle.fromId(values["photo_transition"] as? String),
            captionDetail = if (values["show_outlet"] == false) CaptionDetail.HEADLINE_ONLY else defaults.captionDetail,
            textSize = TextSize.fromId(values["headline_size"] as? String),
            scrimStrength = if (scrim == "none") ScrimStrength.LIGHT else ScrimStrength.fromId(scrim),
            showPublishedTime = flag("show_story_age", defaults.showPublishedTime),
            refreshIntervalMinutes = AmbientSettings.normalizeRefreshInterval(if (interval == 60) 30 else interval),
            allowMobileData = flag("allow-mobile-data", defaults.allowMobileData),
            nightDimEnabled = flag("night_dim", defaults.nightDimEnabled),
            nightDimStartHour = hour("night_start", defaults.nightDimStartHour),
            nightDimEndHour = hour("night_end", defaults.nightDimEndHour),
        )
    }
}
