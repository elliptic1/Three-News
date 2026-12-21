package com.tbse.threenews.domain

enum class ImageFraming(val id: String, val label: String) {
    FILL("fill", "Fill"),
    FIT("fit", "Fit");

    companion object {
        fun fromId(id: String?): ImageFraming = entries.firstOrNull { it.id == id } ?: FILL
    }
}

enum class TransitionStyle(val id: String, val label: String) {
    CROSSFADE("crossfade", "Crossfade"),
    INSTANT("instant", "Instant");

    companion object {
        fun fromId(id: String?): TransitionStyle = entries.firstOrNull { it.id == id } ?: CROSSFADE
    }
}

enum class CaptionDetail(val id: String, val label: String) {
    HEADLINE_AND_SOURCE("headline_and_source", "Headline + source"),
    HEADLINE_ONLY("headline_only", "Headline only"),
    MINIMAL("minimal", "Minimal");

    companion object {
        fun fromId(id: String?): CaptionDetail =
            entries.firstOrNull { it.id == id } ?: HEADLINE_AND_SOURCE
    }
}

enum class TextSize(val id: String, val label: String, val scale: Float) {
    SMALL("small", "Small", 0.88f),
    MEDIUM("medium", "Medium", 1.0f),
    LARGE("large", "Large", 1.18f);

    companion object {
        fun fromId(id: String?): TextSize = entries.firstOrNull { it.id == id } ?: MEDIUM
    }
}

enum class ScrimStrength(val id: String, val label: String, val alpha: Float) {
    LIGHT("light", "Light", 0.55f),
    MEDIUM("medium", "Medium", 0.78f),
    STRONG("strong", "Strong", 0.92f);

    companion object {
        fun fromId(id: String?): ScrimStrength = entries.firstOrNull { it.id == id } ?: MEDIUM
    }
}

enum class ClockOverlay(val id: String, val label: String) {
    OFF("off", "Off"),
    TOP_RIGHT("top_right", "Top-right"),
    BOTTOM_RIGHT("bottom_right", "Bottom-right");

    companion object {
        fun fromId(id: String?): ClockOverlay = entries.firstOrNull { it.id == id } ?: OFF
    }
}

data class AmbientSettings(
    val source: NewsSource = NewsSource.BBC_NEWS,
    val keepScreenOn: Boolean = true,
    val immersiveMode: Boolean = true,
    val imageFraming: ImageFraming = ImageFraming.FILL,
    val kenBurnsEnabled: Boolean = true,
    val transitionStyle: TransitionStyle = TransitionStyle.CROSSFADE,
    val captionDetail: CaptionDetail = CaptionDetail.HEADLINE_AND_SOURCE,
    val textSize: TextSize = TextSize.MEDIUM,
    val scrimStrength: ScrimStrength = ScrimStrength.MEDIUM,
    val showPublishedTime: Boolean = true,
    val clockOverlay: ClockOverlay = ClockOverlay.OFF,
    val refreshIntervalMinutes: Int = DEFAULT_REFRESH_MINUTES,
    val allowMobileData: Boolean = true,
    val nightDimEnabled: Boolean = false,
    val nightDimStartHour: Int = DEFAULT_NIGHT_START_HOUR,
    val nightDimEndHour: Int = DEFAULT_NIGHT_END_HOUR,
    val nightDimOpacity: Float = DEFAULT_NIGHT_OPACITY,
) {
    companion object {
        const val DEFAULT_REFRESH_MINUTES = 5
        const val DEFAULT_NIGHT_START_HOUR = 22
        const val DEFAULT_NIGHT_END_HOUR = 7
        const val DEFAULT_NIGHT_OPACITY = 0.55f
        const val MIN_NIGHT_OPACITY = 0.15f
        const val MAX_NIGHT_OPACITY = 0.85f
        val VALID_REFRESH_INTERVALS = listOf(2, 5, 10, 15, 30)

        fun normalizeRefreshInterval(minutes: Int?): Int =
            if (minutes != null && minutes in VALID_REFRESH_INTERVALS) minutes else DEFAULT_REFRESH_MINUTES

        fun normalizeHour(hour: Int?): Int =
            (hour ?: 0).coerceIn(0, 23)

        fun normalizeNightOpacity(opacity: Float?): Float =
            (opacity ?: DEFAULT_NIGHT_OPACITY).coerceIn(MIN_NIGHT_OPACITY, MAX_NIGHT_OPACITY)
    }
}
