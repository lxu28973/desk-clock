package com.example.deskclock;

import android.graphics.Bitmap;
import android.graphics.Canvas;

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
    @Test public void ticksRepresentElapsedHoursEvenWhenClockChangesByHalfAnHour() {
        for (double hours : new double[]{23, 23.5, 24, 24.5, 25}) {
            int width = (int) (hours * 24);
            var pixels = Bitmap.createBitmap(width, 64, Bitmap.Config.ARGB_8888);
            var scale = new DayScale(2f, 0, (long) (hours * 3_600_000), 31.23, 121.47);
            scale.setBounds(0, 0, width, 64);
            scale.draw(new Canvas(pixels));
            for (int hour = 0; hour < hours; hour++) {
                assertNotEquals(0, pixels.getPixel(hour * 24, 46));
            }
            assertNotEquals(0, pixels.getPixel(width - 1, 46));
            pixels.recycle();
        }
    }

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
