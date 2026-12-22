package com.tbse.threenews.domain

import kotlin.math.max

object NightDimSchedule {
    /** Start inclusive, end exclusive. Matching hours define an empty window. */
    fun isNightDimActive(hourOfDay: Int, startHour: Int, endHour: Int): Boolean {
        val hour = hourOfDay.coerceIn(0, 23)
        val start = startHour.coerceIn(0, 23)
        val end = endHour.coerceIn(0, 23)
        return when {
            start <= end -> hour in start until end
            else -> hour >= start || hour < end
        }
    }

    fun formatHour(hour: Int): String {
        val h = hour.coerceIn(0, 23)
        return String.format("%02d:00", h)
    }

    fun formatRelativeAge(publishedAtEpochMs: Long, nowEpochMs: Long): String {
        val diffSeconds = max(0L, (nowEpochMs - publishedAtEpochMs) / 1000L)
        return when {
            diffSeconds < 60L -> "Just now"
            diffSeconds < 3600L -> "${diffSeconds / 60L}m ago"
            diffSeconds < 86_400L -> "${diffSeconds / 3600L}h ago"
            else -> "${diffSeconds / 86_400L}d ago"
        }
    }
}
