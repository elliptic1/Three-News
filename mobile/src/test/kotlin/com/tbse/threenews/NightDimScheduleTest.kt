package com.tbse.threenews

import com.tbse.threenews.domain.NightDimSchedule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NightDimScheduleTest {

    @Test
    fun handlesMidnightWrapAroundSchedule() {
        assertTrue(NightDimSchedule.isNightDimActive(hourOfDay = 22, startHour = 22, endHour = 7))
        assertTrue(NightDimSchedule.isNightDimActive(hourOfDay = 23, startHour = 22, endHour = 7))
        assertTrue(NightDimSchedule.isNightDimActive(hourOfDay = 0, startHour = 22, endHour = 7))
        assertTrue(NightDimSchedule.isNightDimActive(hourOfDay = 6, startHour = 22, endHour = 7))
        assertFalse(NightDimSchedule.isNightDimActive(hourOfDay = 7, startHour = 22, endHour = 7))
        assertFalse(NightDimSchedule.isNightDimActive(hourOfDay = 14, startHour = 22, endHour = 7))
        assertFalse(NightDimSchedule.isNightDimActive(hourOfDay = 21, startHour = 22, endHour = 7))
    }

    @Test
    fun handlesDaytimeScheduleAndEqualHours() {
        assertTrue(NightDimSchedule.isNightDimActive(hourOfDay = 9, startHour = 9, endHour = 17))
        assertTrue(NightDimSchedule.isNightDimActive(hourOfDay = 16, startHour = 9, endHour = 17))
        assertFalse(NightDimSchedule.isNightDimActive(hourOfDay = 17, startHour = 9, endHour = 17))
        assertFalse(NightDimSchedule.isNightDimActive(hourOfDay = 8, startHour = 9, endHour = 17))
        assertFalse(NightDimSchedule.isNightDimActive(hourOfDay = 12, startHour = 22, endHour = 22))
        assertFalse(NightDimSchedule.isNightDimActive(hourOfDay = 22, startHour = 22, endHour = 22))
    }

    @Test
    fun formatsHoursAndRelativeAge() {
        assertEquals("07:00", NightDimSchedule.formatHour(7))
        assertEquals("22:00", NightDimSchedule.formatHour(22))
        val now = 1_700_000_000_000L
        assertEquals("Just now", NightDimSchedule.formatRelativeAge(now - 20_000L, now))
        assertEquals("15m ago", NightDimSchedule.formatRelativeAge(now - 15 * 60_000L, now))
        assertEquals("3h ago", NightDimSchedule.formatRelativeAge(now - 3 * 3_600_000L, now))
        assertEquals("2d ago", NightDimSchedule.formatRelativeAge(now - 2 * 86_400_000L, now))
    }
}
