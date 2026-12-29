package com.example.deskclock;

import android.app.Dialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.ColorDrawable;
import android.os.Looper;
import android.widget.CompoundButton;
import android.widget.TextView;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowDialog;

import java.time.Duration;
import java.time.ZonedDateTime;

import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;

@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 35, qualifiers = "zh-rCN-w360dp-h740dp-port-xhdpi")
public class WeatherBackgroundTest {
    private final Context app = RuntimeEnvironment.getApplication();
    private final SharedPreferences prefs = app.getSharedPreferences("MainActivity", 0);
    private final SharedPreferences weather = app.getSharedPreferences("weather", 0);

    @Before public void seed() {
        long now = System.currentTimeMillis();
        String place = "latitude=31.23&longitude=121.47";
        prefs.edit().putBoolean("askedLocation", true)
            .putString("latitude", "31.23").putString("longitude", "121.47").apply();
        weather.edit().putString("place", place).putLong("fetched", now)
            .putLong("observed", now).putLong("model_time", now).putInt("code", 61)
            .putFloat("temperature", 18).putFloat("apparent_temperature", 17).apply();
        app.getSharedPreferences("air_quality", 0).edit().putString("place", place)
            .putLong("fetched", now).putLong("observed", now).putInt("aqi", 40).apply();
    }

    private static boolean hasScene(MainActivity activity) {
        shadowOf(Looper.getMainLooper()).idle();
        var background = activity.findViewById(R.id.root).getBackground();
        return background != null &&
            !(background instanceof ColorDrawable color && color.getColor() == Color.BLACK);
    }

    private static WeatherLandscape expectNight(MainActivity activity, int image) {
        shadowOf(Looper.getMainLooper()).idle();
        var scene = (WeatherLandscape) activity.findViewById(R.id.root).getBackground();
        assertNotNull(scene);
        scene.seek(ZonedDateTime.parse("2026-09-25T20:36+08:00"), 0);
        assertEquals(image, scene.coverImage());
        return scene;
    }

    private static Dialog settings(MainActivity activity) {
        activity.findViewById(R.id.root).performLongClick();
        shadowOf(Looper.getMainLooper()).idle();
        return ShadowDialog.getLatestDialog();
    }

    @Test public void weatherFadesTogetherAndCanChangeDirectionWithoutJumping() {
        var lake = new LakeScenery(app.getResources(), WeatherIcon.CLEAR);
        lake.change(WeatherIcon.RAIN, 100, true);
        lake.advance(101);
        assertEquals(1f, lake.get(WeatherIcon.CLEAR), .001f);
        assertEquals(0f, lake.getWet(), .001f);
        lake.advance(4100);
        assertEquals(.5f, lake.get(WeatherIcon.RAIN), .001f);
        lake.change(WeatherIcon.SNOW, 4100, true);
        lake.advance(4100);
        assertEquals(.5f, lake.get(WeatherIcon.CLEAR), .001f);
        assertEquals(.5f, lake.get(WeatherIcon.RAIN), .001f);
        for (int t = 4100; t <= 12100; t += 50) {
            lake.advance(t);
            float sum = 0;
            for (WeatherIcon icon : WeatherIcon.values()) sum += lake.get(icon);
            assertEquals(1f, sum, .0001f);
        }
        assertEquals(1f, lake.get(WeatherIcon.SNOW), .001f);
        lake.change(WeatherIcon.FOG, 15000, false);
        assertEquals(1f, lake.get(WeatherIcon.FOG), 0f);
    }

    @Test public void weatherChangesReuseTheSameLandscape() {
        try (var controller = Robolectric.buildActivity(MainActivity.class).setup()) {
            var activity = controller.get();
            assertTrue(hasScene(activity));
            var scene = activity.findViewById(R.id.root).getBackground();
            TextView footer = activity.findViewById(R.id.sky);
            assertTrue(footer.getText().toString().contains(app.getString(R.string.weather_rain)));
            controller.pause();
            weather.edit().putInt("code", 73).apply();
            controller.resume();
            shadowOf(Looper.getMainLooper()).idle();
            assertTrue(footer.getText().toString().contains(app.getString(R.string.weather_snow)));
            assertSame(scene, activity.findViewById(R.id.root).getBackground());
        }
    }

    private static Bitmap frame(Drawable scene) {
        var image = Bitmap.createBitmap(180, 370, Bitmap.Config.ARGB_8888);
        var canvas = new Canvas(image);
        canvas.scale(180f / scene.getBounds().width(), 370f / scene.getBounds().height());
        scene.draw(canvas);
        return image;
    }

    @Test public void rainMovesWhileFocusedAndStopsWhenPaused() {
        try (var controller = Robolectric.buildActivity(MainActivity.class).setup()) {
            var activity = controller.get();
            assertTrue(hasScene(activity));
            var scene = activity.findViewById(R.id.root).getBackground();
            scene.setBounds(0, 0, 720, 1480);
            activity.onWindowFocusChanged(true);
            var first = frame(scene);
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(240));
            var moving = frame(scene);
            assertFalse(first.sameAs(moving));
            controller.pause();
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(240));
            assertTrue(moving.sameAs(frame(scene)));
            controller.resume();
            activity.onWindowFocusChanged(true);
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(240));
            assertSame(scene, activity.findViewById(R.id.root).getBackground());
            assertFalse(moving.sameAs(frame(scene)));
        }
    }

    @Test public void staleModelDoesNotBorrowFreshnessFromStation() {
        weather.edit().putFloat("station_km", 3f)
            .putLong("model_time", System.currentTimeMillis() - 3_600_000L).apply();
        try (var controller = Robolectric.buildActivity(MainActivity.class).setup()) {
            expectNight(controller.get(), R.drawable.lake_stars);
            TextView footer = controller.get().findViewById(R.id.sky);
            assertTrue(footer.getText().toString().contains("缓存"));
        }
    }

    @Test public void olderStationDoesNotHideFreshWeather() {
        long now = System.currentTimeMillis();
        weather.edit().putFloat("station_km", 13f)
            .putLong("observed", now - 32 * 60_000L)
            .putLong("model_time", now - 2 * 60_000L).apply();
        try (var controller = Robolectric.buildActivity(MainActivity.class).setup()) {
            expectNight(controller.get(), R.drawable.lake_shower);
            TextView footer = controller.get().findViewById(R.id.sky);
            assertTrue(footer.getText().toString().contains("缓存"));
        }
    }

    @Test public void toggleTakesEffectImmediatelyAndSurvivesRecreation() {
        try (var controller = Robolectric.buildActivity(MainActivity.class).setup()) {
            var activity = controller.get();
            assertTrue(hasScene(activity));
            var panel = settings(activity);
            CompoundButton toggle = panel.findViewById(R.id.weather_background);
            assertTrue(toggle.isChecked());
            toggle.performClick();
            assertFalse(hasScene(activity));
            panel.dismiss();
            controller.recreate();
            activity = controller.get();
            assertFalse(hasScene(activity));
            toggle = settings(activity).findViewById(R.id.weather_background);
            assertFalse(toggle.isChecked());
            toggle.performClick();
            assertTrue(hasScene(activity));
        }
    }

    @Test @Config(qualifiers = "en-rUS-w740dp-h360dp-land-xhdpi")
    public void protectionAndClockOnlyTemporarilySuspendTheScene() {
        try (var controller = Robolectric.buildActivity(MainActivity.class).setup()) {
            var activity = controller.get();
            var panel = settings(activity);
            for (int id : new int[]{R.id.power_saving, R.id.clock_only}) {
                panel.findViewById(id).performClick();
                assertFalse(hasScene(activity));
                assertTrue(new DisplayOptions(prefs).getWeatherBackground());
                panel.findViewById(id).performClick();
                assertTrue(hasScene(activity));
            }
        }
    }

    @Test public void autoKeepsLocalSkyUntilWeatherRecoversAndStillRequiresLocation() {
        try (var controller = Robolectric.buildActivity(MainActivity.class).setup()) {
            var activity = controller.get();
            var lake = expectNight(activity, R.drawable.lake_shower);
            // Keep the fetch timestamp fresh so this exercises only the cached observation.
            controller.pause();
            long now = System.currentTimeMillis();
            weather.edit().putLong("observed", now - 3_600_000L).apply();
            controller.resume();
            assertSame(lake, expectNight(activity, R.drawable.lake_stars));
            controller.pause();
            weather.edit().putLong("observed", now).putInt("code", 999).apply();
            controller.resume();
            assertSame(lake, expectNight(activity, R.drawable.lake_stars));
            TextView footer = activity.findViewById(R.id.sky);
            assertTrue(footer.getText().toString().contains("体感"));
            assertFalse(footer.getText().toString().contains("晴"));
            assertFalse(footer.getText().toString().contains("缓存"));
            controller.pause();
            weather.edit().putInt("code", 73).apply();
            controller.resume();
            assertSame(lake, expectNight(activity, R.drawable.lake_winter));
            controller.pause();
            prefs.edit().remove("latitude").remove("longitude").apply();
            controller.resume();
            assertFalse(hasScene(activity));
        }
    }

    @Test public void missingSkyTimestampStillMatchesTheFreshReportAtNight() {
        weather.edit().putFloat("station_km", 3f).remove("model_time").apply();
        try (var controller = Robolectric.buildActivity(MainActivity.class).setup()) {
            expectNight(controller.get(), R.drawable.lake_shower);
            TextView footer = controller.get().findViewById(R.id.sky);
            String report = footer.getText().toString();
            assertTrue(report.contains("雨"));
            assertTrue(report.contains("体感"));
            assertNull(new DisplayOptions(prefs).getScenery());
        }
    }

    @Test public void stationWithoutConditionStillHasASkyButDoesNotReportClearWeather() {
        weather.edit().putFloat("station_km", 3f).putLong("model_time", 0L)
            .putInt("code", -1).putFloat("apparent_temperature", Float.NaN).apply();
        try (var controller = Robolectric.buildActivity(MainActivity.class).setup()) {
            expectNight(controller.get(), R.drawable.lake_stars);
            TextView footer = controller.get().findViewById(R.id.sky);
            String report = footer.getText().toString();
            assertTrue(report.contains("18°C"));
            assertFalse(report.contains("晴"));
            assertFalse(report.contains("体感"));
        }
    }
}
