package com.tbse.threenews;

import org.junit.Test;

import java.util.concurrent.TimeUnit;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class NewsSettingsTest {
    @Test
    public void refreshIntervalUsesOnlySupportedValues() {
        for (int minutes : new int[]{5, 15, 30, 60}) {
            assertEquals(TimeUnit.MINUTES.toMillis(minutes),
                    NewsSettings.refreshIntervalMillis(Integer.toString(minutes)));
        }
        for (String invalid : new String[]{null, "", "unlimited", "-1", "10", "1000"}) {
            assertEquals(TimeUnit.MINUTES.toMillis(5), NewsSettings.refreshIntervalMillis(invalid));
        }
    }

    @Test
    public void nightHoursWrapAcrossMidnight() {
        assertFalse(NewsSettings.isNightHour(21, 22, 7));
        assertTrue(NewsSettings.isNightHour(22, 22, 7));
        assertTrue(NewsSettings.isNightHour(23, 22, 7));
        assertTrue(NewsSettings.isNightHour(0, 22, 7));
        assertTrue(NewsSettings.isNightHour(6, 22, 7));
        assertFalse(NewsSettings.isNightHour(7, 22, 7));
    }

    @Test
    public void sameDayAndMatchingHours() {
        assertFalse(NewsSettings.isNightHour(8, 9, 17));
        assertTrue(NewsSettings.isNightHour(9, 9, 17));
        assertTrue(NewsSettings.isNightHour(16, 9, 17));
        assertFalse(NewsSettings.isNightHour(17, 9, 17));
        assertFalse(NewsSettings.isNightHour(9, 9, 9));
        assertFalse(NewsSettings.isNightHour(23, 9, 9));
    }

    @Test
    public void hourParsingAcceptsMidnightAndRejectsInvalidHours() {
        assertEquals(0, NewsSettings.hour("0", 22));
        assertEquals(23, NewsSettings.hour("23", 22));
        for (String invalid : new String[]{null, "noon", "-1", "24"}) {
            assertEquals(22, NewsSettings.hour(invalid, 22));
        }
    }
}
