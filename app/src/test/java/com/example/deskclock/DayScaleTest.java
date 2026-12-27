package com.example.deskclock;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;

import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;

import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 35)
public class DayScaleTest {
    @Test public void shortcutsAgreeWithTheSunPanelOnShortAndLongLocalDays() {
        var zone = ZoneId.of("America/New_York");
        for (var date : new String[]{"2026-03-08", "2026-11-01"}) {
            var start = LocalDate.parse(date).atStartOfDay(zone);
            var finish = start.plusDays(1);
            var scale = new DayScale(2f, start.toInstant().toEpochMilli(), finish.toInstant().toEpochMilli(),
                40.71, -74.01);
            var events = new CelestialDay(start, 40.71, -74.01).getSun();
            assertEquals(events.getRise().toInstant().toEpochMilli(), scale.getSunrise().longValue());
            assertEquals(events.getSet().toInstant().toEpochMilli(), scale.getSunset().longValue());
        }
    }

    @Test public void polarDayAndNightHaveNoInventedShortcutTimes() {
        for (var date : new String[]{"2026-06-21", "2026-12-21"}) {
            var start = LocalDate.parse(date).atStartOfDay(ZoneOffset.UTC);
            var scale = new DayScale(2f, start.toInstant().toEpochMilli(), start.plusDays(1).toInstant().toEpochMilli(),
                78.22, 15.65);
            assertNull(scale.getSunrise());
            assertNull(scale.getSunset());
        }
    }
}
