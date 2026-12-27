package com.example.deskclock;

import org.junit.Test;

import java.time.ZonedDateTime;

import static org.junit.Assert.*;

public class CelestialDayTest {
    private static final ZonedDateTime ROLLBACK =
        ZonedDateTime.parse("2026-11-01T23:00-05:00[America/New_York]");

    @Test public void longDeviceDayIncludesBothSunrises() {
        var day = new CelestialDay(ROLLBACK, 0, 20);
        var rise = day.nextEvent(ROLLBACK);
        assertTrue(rise.getRising());
        assertEquals(20, rise.minutesFrom(ROLLBACK));
        assertEquals(2, day.getDaylight().size());
        assertEquals(rise.getTime(), day.getDaylight().get(1).getFirst());
        assertEquals(12 * 60 + 7 + 40, day.getDaylightMinutes());
        assertFalse(day.nextEvent(rise.getTime()).getRising());
    }

    @Test public void longDeviceDayIncludesBothSunsets() {
        var day = new CelestialDay(ROLLBACK, 0, -160);
        var set = day.nextEvent(ROLLBACK);
        assertFalse(set.getRising());
        assertEquals(27, set.minutesFrom(ROLLBACK));
        assertEquals(2, day.getDaylight().size());
        assertEquals(set.getTime(), day.getDaylight().get(1).getSecond());
        assertEquals(27 + 12 * 60 + 7, day.getDaylightMinutes());
        assertTrue(day.nextEvent(set.getTime()).getRising());
    }

    @Test public void seasonalShiftCanRepeatASunriseEvenWithoutAClockChange() {
        var now = ZonedDateTime.parse("2026-05-21T23:00Z");
        var day = new CelestialDay(now, 68, 17);
        var rise = day.nextEvent(now);
        assertTrue(rise.getRising());
        assertEquals(54, rise.minutesFrom(now));
        assertEquals(2, day.getDaylight().size());
        assertEquals(21 * 60 + 41 + 6, day.getDaylightMinutes());
    }
}
