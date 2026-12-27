package com.example.deskclock;

import org.junit.Test;

import java.time.ZonedDateTime;

import static org.junit.Assert.*;

public class NightHoursTest {
    private static void check(NightHours hours, String now, String expected) {
        var from = ZonedDateTime.parse(now + "[America/New_York]");
        var until = ZonedDateTime.parse(expected + "[America/New_York]");
        assertEquals(until.toInstant().toEpochMilli(), hours.nextChange(from));
    }

    @Test public void secondOccurrenceUsesTheCurrentOffset() {
        var hours = new NightHours(22 * 60, 90);
        check(hours, "2026-11-01T01:15-04:00", "2026-11-01T01:30-04:00");
        check(hours, "2026-11-01T01:15-05:00", "2026-11-01T01:30-05:00");
    }

    @Test public void rollingBackCanRestartTheNightOrExtendIt() {
        check(new NightHours(22 * 60, 90), "2026-11-01T01:45-04:00", "2026-11-01T01:00-05:00");
        check(new NightHours(22 * 60, 120), "2026-11-01T01:45-04:00", "2026-11-01T02:00-05:00");
    }

    @Test public void skippedBoundaryTakesEffectAtTheClockJump() {
        check(new NightHours(22 * 60, 150), "2026-03-08T01:45-05:00", "2026-03-08T03:00-04:00");
        check(new NightHours(150, 240), "2026-03-08T01:45-05:00", "2026-03-08T03:00-04:00");
    }

    @Test public void skippedEntireIntervalWaitsUntilTomorrow() {
        check(new NightHours(135, 165), "2026-03-08T01:45-05:00", "2026-03-09T02:15-04:00");
    }

    @Test public void equalBoundsKeepTheDailyOverrideExpiry() {
        var hours = new NightHours(420, 420);
        assertTrue(hours.contains(0));
        assertTrue(hours.contains(420));
        check(hours, "2026-03-07T22:00-05:00", "2026-03-08T07:00-04:00");
    }
}
