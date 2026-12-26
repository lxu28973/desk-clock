package com.example.deskclock;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.provider.Settings;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.shredzone.commons.suncalc.MoonPhase;

import java.time.ZoneId;
import java.time.ZonedDateTime;

import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35, qualifiers = "zh-rCN")
public class CelestialTest {
    private static final ZonedDateTime NOW = ZonedDateTime.of(2026, 5, 21, 16, 48, 0, 0,
        ZoneId.of("Asia/Shanghai"));

    @Test public void nextEventRollsIntoTomorrowAfterSunset() {
        var day = new CelestialDay(NOW, 31.23, 121.47);
        assertFalse(day.nextEvent(NOW).getRising());
        assertEquals(day.getSun().getSet(), day.nextEvent(NOW).getTime());
        var morning = day.nextEvent(NOW.withHour(23));
        assertTrue(morning.getRising());
        assertEquals(NOW.toLocalDate().plusDays(1), morning.getTime().toLocalDate());
        assertEquals(13 * 60 + 51, day.getDaylightMinutes());
        assertEquals(118, day.nextEvent(NOW).minutesFrom(NOW.withSecond(58)));
    }

    @Test public void daylightCanSpanBothEndsOfDeviceDay() {
        var day = new CelestialDay(NOW, 0, 0);
        assertTrue(day.getSun().getSet().isBefore(day.getSun().getRise()));
        assertEquals(2, day.getDaylight().size());
        assertEquals(12, day.getDaylightMinutes() / 60);
        assertFalse(day.contains(NOW.withZoneSameInstant(ZoneId.of("Europe/London"))));
    }

    @Test public void usesTrueDayDurationAcrossClockChanges() {
        var start = ZonedDateTime.of(2026, 3, 8, 0, 0, 0, 0, ZoneId.of("America/New_York"));
        var day = new CelestialDay(start, 40.71, -74.01);
        assertEquals(11 / 23f, day.progress(start.withHour(12)), .0001f);
        assertEquals(1f, day.progress(start.plusDays(1)), .0001f);
    }

    @Test public void polarRegionsCanHaveNoRiseOrSet() {
        var north = new CelestialDay(NOW, 90, 0);
        var south = new CelestialDay(NOW, -90, 0);
        assertNull(north.nextEvent(NOW));
        assertNull(south.nextEvent(NOW));
        assertEquals(1440, north.getDaylightMinutes());
        assertEquals(0, south.getDaylightMinutes());
    }

    @Test @GraphicsMode(GraphicsMode.Mode.NATIVE)
    public void waxingAndWaningDisksMatchTheirPhaseAndHemisphere() {
        var moon = new CelestialMoon();
        var bitmap = Bitmap.createBitmap(240, 240, Bitmap.Config.ARGB_8888);
        int[] pixels = new int[240 * 240];
        for (int i : new int[]{0, 2, 4, 10, 14, 18, 21, 24}) {
            moon.update(NOW.plusDays(i), 31.23);
            bitmap.eraseColor(Color.BLACK);
            moon.draw(new Canvas(bitmap), 120, 120, 100);
            bitmap.getPixels(pixels, 0, 240, 0, 0, 240, 240);
            int count = 0;
            for (int pixel : pixels) if (Color.red(pixel) > 150) count++;
            assertEquals(moon.getFraction(), count / (Math.PI * 10000), .04);
        }
        moon.update(NOW, -31.23);
        assertEquals(MoonPhase.Phase.WAXING_CRESCENT, moon.getPhase());
        moon.draw(new Canvas(bitmap), 120, 120, 100);
        assertTrue(Color.red(bitmap.getPixel(40, 120)) > Color.red(bitmap.getPixel(200, 120)));
    }

    @Test @Config(sdk = {26, 35}, qualifiers = "zh-rCN")
    public void panelUsesTheRequestedTimeZoneAndClockFormat() {
        Context context = RuntimeEnvironment.getApplication();
        Settings.System.putString(context.getContentResolver(), Settings.System.TIME_12_24, "24");
        var view = new CelestialPanel(context, 31.23, 121.47, NOW);
        String text = labels(view);
        assertTrue(text, text.contains("娥眉月"));
        assertTrue(text, text.contains("距日落"));
        assertTrue(text, text.contains("09:06") && text.contains("23:31"));
        assertTrue(text, text.contains("04:55") && text.contains("18:46"));
        var polar = labels(new CelestialPanel(context, 90, 0, NOW));
        assertTrue(polar, polar.contains("极昼"));
    }

    private String labels(View view) {
        if (view instanceof TextView) return ((TextView) view).getText().toString();
        StringBuilder result = new StringBuilder();
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) result.append(labels(group.getChildAt(i)));
        }
        return result.toString();
    }
}
