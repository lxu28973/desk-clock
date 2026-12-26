package com.example.deskclock;

import org.junit.Test;
import org.shredzone.commons.suncalc.MoonPosition;
import org.shredzone.commons.suncalc.MoonTimes;
import org.shredzone.commons.suncalc.SunPosition;
import org.shredzone.commons.suncalc.SunTimes;

import java.time.Duration;
import java.time.ZonedDateTime;

import static org.junit.Assert.*;

public class SkyMotionTest {
    private static final ZonedDateTime MIDNIGHT =
        ZonedDateTime.parse("2026-05-31T00:00:00+08:00[Asia/Shanghai]");
    private final Site shanghai = new Site(31.23, 121.47);

    private static float[] weights(SkyFrame frame) {
        float[] values = {frame.getDay(), frame.getDusk(), frame.getNight()};
        for (float value : values) assertTrue(value >= 0 && value <= 1);
        assertEquals(1f, values[0] + values[1] + values[2], .00001f);
        return values;
    }

    private static double east(double altitude, double azimuth) {
        return Math.cos(Math.toRadians(altitude)) * Math.sin(Math.toRadians(azimuth));
    }

    private static class Site {
        final double lat, lon;
        final SkyMotion motion;

        Site(double lat, double lon) {
            this.lat = lat;
            this.lon = lon;
            motion = new SkyMotion(lat, lon);
        }

        SkyFrame check(ZonedDateTime time) {
            var frame = motion.sample(time.toInstant().toEpochMilli());
            var sun = SunPosition.compute().on(time).at(lat, lon).execute();
            var moon = MoonPosition.compute().on(time).at(lat, lon).execute();
            assertEquals(sun.getTrueAltitude(), frame.getSunAltitude(), .01);
            assertEquals(moon.getTrueAltitude(), frame.getMoonAltitude(), .01);
            assertEquals(east(sun.getTrueAltitude(), sun.getAzimuth()), frame.getSunEast(), .0002);
            assertEquals(east(moon.getTrueAltitude(), moon.getAzimuth()), frame.getMoonEast(), .0002);
            assertTrue(Math.abs(frame.getSunEast()) <= 1 && Math.abs(frame.getMoonEast()) <= 1);
            weights(frame);
            return frame;
        }
    }

    @Test public void dawnAndDuskBlendThroughBothTwilightThresholds() {
        var sun = SunTimes.compute().on(MIDNIGHT).at(shanghai.lat, shanghai.lon)
            .limit(Duration.ofDays(1)).execute();
        assertTrue(shanghai.check(MIDNIGHT).getNight() > .9f);
        assertTrue(shanghai.check(MIDNIGHT.plusHours(12)).getDay() > .9f);
        assertTrue(shanghai.check(sun.getRise()).getSunEast() > 0);
        assertTrue(shanghai.check(sun.getSet()).getSunEast() < 0);
        for (var event : new ZonedDateTime[]{sun.getRise(), sun.getSet()}) {
            assertTrue(shanghai.check(event).getDusk() > 0);
            var start = event.minusMinutes(75);
            var end = event.plusMinutes(75);
            var frame = shanghai.check(start);
            float first = frame.getSunAltitude();
            float[] previous = weights(frame);
            for (var t = start.plusSeconds(15); !t.isAfter(end); t = t.plusSeconds(15)) {
                var current = weights(shanghai.motion.sample(t.toInstant().toEpochMilli()));
                assertArrayEquals(t.toString(), previous, current, .05f);
                previous = current;
            }
            float last = shanghai.check(end).getSunAltitude();
            assertTrue(Math.min(first, last) < -4 && Math.max(first, last) > 9);
        }
    }

    @Test public void fullMoonCrossesTheEasternAndWesternHorizons() {
        var moon = MoonTimes.compute().on(MIDNIGHT).at(shanghai.lat, shanghai.lon)
            .limit(Duration.ofDays(2)).execute();
        assertTrue(shanghai.check(moon.getRise().minusMinutes(15)).getMoonAltitude() < 0);
        assertTrue(shanghai.check(moon.getRise()).getMoonEast() > 0);
        assertTrue(shanghai.check(moon.getRise().plusMinutes(15)).getMoonAltitude() > 0);
        assertTrue(shanghai.check(moon.getSet().minusMinutes(15)).getMoonAltitude() > 0);
        assertTrue(shanghai.check(moon.getSet()).getMoonEast() < 0);
        assertTrue(shanghai.check(moon.getSet().plusMinutes(15)).getMoonAltitude() < 0);
    }

    private static void checkBoundary(Site site, ZonedDateTime time) {
        var before = site.check(time.minusSeconds(1));
        // The next sample updates the same frame in place.
        float sun = before.getSunAltitude(), moon = before.getMoonAltitude();
        float sunEast = before.getSunEast(), moonEast = before.getMoonEast();
        var colors = weights(before);
        var after = site.check(time.plusSeconds(1));
        assertSame(before, after);
        assertEquals(sun, after.getSunAltitude(), .012f);
        assertEquals(moon, after.getMoonAltitude(), .012f);
        assertEquals(sunEast, after.getSunEast(), .00025f);
        assertEquals(moonEast, after.getMoonEast(), .00025f);
        assertArrayEquals(colors, weights(after), .01f);
    }

    @Test public void minuteMidnightAndDaylightSavingBoundariesStayContinuous() {
        checkBoundary(shanghai, MIDNIGHT);
        checkBoundary(shanghai, MIDNIGHT.plusHours(5).plusMinutes(7));
        var newYork = new Site(40.71, -74.01);
        checkBoundary(newYork, ZonedDateTime.parse("2026-03-08T03:00:00-04:00[America/New_York]"));
        checkBoundary(newYork, ZonedDateTime.parse("2026-11-01T01:00:00-05:00[America/New_York]"));
    }

    @Test public void polarDayAndNightFollowTheHemisphereAndSeason() {
        var june = ZonedDateTime.parse("2026-06-21T12:00:00Z");
        var december = june.plusMonths(6);
        var north = new Site(89.9, 0);
        var south = new Site(-89.9, 0);
        assertTrue(north.check(june).getDay() > .9f);
        assertTrue(north.check(december).getNight() > .9f);
        assertTrue(south.check(june).getNight() > .9f);
        assertTrue(south.check(december).getDay() > .9f);
    }
}
