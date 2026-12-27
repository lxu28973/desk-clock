package com.example.deskclock;

import android.Manifest;
import android.app.Dialog;
import android.content.Context;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Rect;
import android.os.Looper;
import android.provider.Settings;
import android.text.Spanned;
import android.view.View;
import android.widget.TextView;

import java.time.ZoneId;
import java.time.ZonedDateTime;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowDialog;

import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35)
public class MainActivityTest {
    @Test public void denyingCoarseLocationKeepsClockAndDoesNotRepeatPrompt() {
        try (var controller = Robolectric.buildActivity(MainActivity.class).setup()) {
            MainActivity activity = controller.get();
            var request = shadowOf(activity).getLastRequestedPermission();
            assertArrayEquals(new String[]{Manifest.permission.ACCESS_COARSE_LOCATION}, request.requestedPermissions);
            activity.onRequestPermissionsResult(request.requestCode, request.requestedPermissions,
                new int[]{PackageManager.PERMISSION_DENIED});
            ShadowDialog.getLatestDialog().cancel();
            TextView hours = activity.findViewById(R.id.hours);
            assertTrue(hours.length() > 0);
        }
        try (var controller = Robolectric.buildActivity(MainActivity.class).setup()) {
            assertNull(shadowOf(controller.get()).getLastRequestedPermission());
            assertEquals(View.GONE, controller.get().findViewById(R.id.sky_map).getVisibility());
        }
    }

    @Test public void dimModeSurvivesReopeningAndCanBeTurnedOff() {
        Context app = RuntimeEnvironment.getApplication();
        app.getSharedPreferences("MainActivity", 0).edit().putBoolean("askedLocation", true).apply();
        try (var controller = Robolectric.buildActivity(MainActivity.class).setup()) {
            View root = controller.get().findViewById(R.id.root);
            assertEquals(1f, root.getAlpha(), 0.001f);
            root.performClick();
            assertEquals(0.4f, root.getAlpha(), 0.001f);
        }
        try (var controller = Robolectric.buildActivity(MainActivity.class).setup()) {
            View root = controller.get().findViewById(R.id.root);
            assertEquals(0.4f, root.getAlpha(), 0.001f);
            root.performClick();
            assertEquals(1f, root.getAlpha(), 0.001f);
        }
    }

    @Test @GraphicsMode(GraphicsMode.Mode.NATIVE) @Config(qualifiers = "mdpi")
    public void daylightFillFollowsTimeAndNeverSpillsBelowTheHorizon() {
        SkyView sky = new SkyView(RuntimeEnvironment.getApplication(), null);
        sky.setHasLandscape(true);
        sky.layout(0, 0, 740, 72);
        Bitmap image = Bitmap.createBitmap(740, 72, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(image);
        var noon = ZonedDateTime.of(2026, 9, 25, 12, 0, 0, 0, ZoneId.of("Asia/Shanghai"));
        sky.update(noon, 31.23, 121.47);
        sky.draw(canvas);
        // Sample inside the solar arc, clear of the ticks, curve and moving sun.
        assertTrue(Color.alpha(image.getPixel(330, 29)) > 0);
        assertEquals(0, Color.alpha(image.getPixel(410, 29)));
        assertEquals(0, Color.alpha(image.getPixel(330, 43)));
        image.eraseColor(Color.TRANSPARENT);
        sky.update(noon.plusHours(4), 31.23, 121.47);
        sky.draw(canvas);
        assertTrue(Color.alpha(image.getPixel(410, 29)) > 0);
        sky.setPowerSaving(true);
        image.eraseColor(Color.TRANSPARENT);
        sky.draw(canvas);
        assertEquals(0, Color.alpha(image.getPixel(410, 29)));
    }

    @Test @Config(qualifiers = "en-rUS")
    public void sunLabelsFollowTimeFormatChangesOnTheSameDay() {
        Context app = RuntimeEnvironment.getApplication();
        SkyView sky = new SkyView(app, null);
        var now = ZonedDateTime.of(2026, 5, 21, 16, 48, 0, 0, ZoneId.systemDefault());
        Settings.System.putString(app.getContentResolver(), Settings.System.TIME_12_24, "24");
        sky.update(now, 31.23, 121.47);
        String first = sky.getContentDescription().toString();
        assertTrue(first.contains("Sunrise") && first.contains("Sunset"));
        Settings.System.putString(app.getContentResolver(), Settings.System.TIME_12_24, "12");
        sky.update(now.plusMinutes(1), 31.23, 121.47);
        assertNotEquals(first, sky.getContentDescription().toString());
    }

    @Test @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Config(qualifiers = "zh-rCN-w360dp-h740dp-port-xhdpi")
    public void portraitKeepsBothWeatherRowsBelowWeekday() {
        checkLayout(2, "24");
    }

    @Test @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Config(qualifiers = "zh-rCN-w360dp-h740dp-port-xhdpi")
    public void portraitFitsChineseDayPeriodInsideDial() {
        checkLayout(2, "12");
    }

    @Test @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Config(qualifiers = "zh-rCN-w740dp-h360dp-land-xhdpi")
    public void landscapeFitsWeatherOnOneRow() {
        checkLayout(1, "24");
    }

    private void checkLayout(int expectedLines, String timeFormat) {
        Context app = RuntimeEnvironment.getApplication();
        Settings.System.putString(app.getContentResolver(), Settings.System.TIME_12_24, timeFormat);
        app.getSharedPreferences("MainActivity", 0).edit()
            .putString("latitude", "31.23").putString("longitude", "121.47").apply();
        long now = System.currentTimeMillis();
        String place = "latitude=31.23&longitude=121.47";
        app.getSharedPreferences("weather", 0).edit()
            .putString("place", place).putLong("fetched", now).putLong("observed", now)
            .putFloat("temperature", 26).putFloat("apparent_temperature", 29)
            .putInt("code", 2).putFloat("wind_mps", 3.1f).putFloat("uv_index", 1.2f).apply();
        app.getSharedPreferences("air_quality", 0).edit()
            .putString("place", place).putLong("fetched", now).putLong("observed", now)
            .putInt("aqi", 42).apply();
        try (var controller = Robolectric.buildActivity(MainActivity.class).setup()) {
            MainActivity activity = controller.get();
            shadowOf(Looper.getMainLooper()).idle();
            assertNull(shadowOf(activity).getLastRequestedPermission());
            TextView footer = activity.findViewById(R.id.sky);
            View sun = activity.findViewById(R.id.sky_map);
            View clock = activity.findViewById(R.id.content);
            View dateRow = activity.findViewById(R.id.date_row);
            assertTrue(sun.getHeight() > 0 && sun.getBottom() <= clock.getTop());
            assertTrue(clock.getHeight() > 0 && clock.getBottom() <= dateRow.getTop());
            assertTrue(dateRow.getBottom() <= footer.getTop());
            SecondsView seconds = activity.findViewById(R.id.seconds);
            assertEquals(seconds.getWidth(), seconds.getHeight());
            if (timeFormat.equals("12")) {
                assertEquals(2, seconds.getLineCount());
                assertTrue(seconds.getText().toString().matches("[0-5][0-9]\\n[上下]午"));
            } else {
                assertEquals(1, seconds.getLineCount());
            }
            TextView date = activity.findViewById(R.id.date);
            TextView weekday = activity.findViewById(R.id.weekday);
            assertEquals(date.getTop(), weekday.getTop());
            assertTrue(date.getRight() <= weekday.getLeft());
            TextView minutes = activity.findViewById(R.id.minutes);
            View colon = activity.findViewById(R.id.colon);
            assertNotNull(colon);
            boolean landscape = activity.getResources().getConfiguration().orientation
                == android.content.res.Configuration.ORIENTATION_LANDSCAPE;
            assertEquals(landscape, colon.isShown());
            if (landscape) {
                assertTrue(activity.findViewById(R.id.hours).getRight() <= colon.getLeft());
                assertTrue(colon.getRight() <= minutes.getLeft());
                Rect bounds = new Rect();
                minutes.getPaint().getTextBounds("00", 0, 2, bounds);
                float center = minutes.getY() + minutes.getBaseline() + bounds.exactCenterY();
                assertEquals(center, seconds.getY() + seconds.getHeight() / 2f, 2f);
                assertTrue(minutes.getRight() < seconds.getLeft());
            } else {
                assertTrue(minutes.getY() + minutes.getHeight() <= seconds.getY());
            }
            assertEquals(expectedLines, footer.getLineCount());
            assertTrue(footer.getText().toString().contains("29°C"));
            Spanned weather = (Spanned) footer.getText();
            assertEquals(1, weather.getSpans(0, weather.length(), WeatherIconSpan.class).length);
            assertEquals(3, weather.getSpans(0, weather.length(), MetricIconSpan.class).length);
            int apparent = weather.toString().indexOf("29°C");
            var colors = weather.getSpans(apparent, apparent + 1, android.text.style.ForegroundColorSpan.class);
            assertTrue(java.util.Arrays.stream(colors)
                .anyMatch(span -> span.getForegroundColor() == app.getColor(R.color.accent)));
            for (int id : new int[]{R.id.hours, R.id.minutes, R.id.seconds, R.id.date, R.id.weekday, R.id.sky}) {
                TextView label = activity.findViewById(id);
                assertTrue(label.getText() + " needs " + label.getLayout().getHeight() + "px, has " + label.getHeight(),
                    label.getLayout().getHeight() <= label.getHeight());
                assertEquals(label.length(), label.getLayout().getLineEnd(label.getLineCount() - 1));
            }
            footer.performClick();
            Dialog dialog = ShadowDialog.getLatestDialog();
            TextView details = dialog.findViewById(android.R.id.message);
            assertTrue(details.getText().toString().contains("Open-Meteo"));
            assertTrue(details.getText().toString().contains("29°C"));
            assertTrue(details.getText().toString().contains("美标 AQI 42"));
            CharSequence original = details.getText();
            controller.pause().resume();
            assertSame(original, details.getText());
            app.getSharedPreferences("weather", 0).edit().putLong("observed", now - 120_000L).apply();
            controller.pause().resume();
            assertNotEquals(original.toString(), details.getText().toString());
            dialog.dismiss();
        }
    }
}
