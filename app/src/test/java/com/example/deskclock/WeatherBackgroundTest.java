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
import java.util.HashSet;
import java.util.Set;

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

    private static Dialog settings(MainActivity activity) {
        activity.findViewById(R.id.root).performLongClick();
        shadowOf(Looper.getMainLooper()).idle();
        return ShadowDialog.getLatestDialog();
    }

    @Test public void twilightOnlyOverridesClearOrPartlyCloudySkies() {
        var scenes = WeatherLandscape.Companion;
        Set<Integer> pictures = new HashSet<>();
        for (var icon : WeatherIcon.values()) {
            for (boolean day : new boolean[]{false, true}) {
                int regular = scenes.pictureFor(icon, day, false);
                assertTrue(pictures.add(regular));
                int lowSun = scenes.pictureFor(icon, day, true);
                assertEquals(icon == WeatherIcon.CLEAR || icon == WeatherIcon.PARTLY_CLOUDY
                    ? R.drawable.lake_dusk : regular, lowSun);
            }
        }
        assertFalse(pictures.contains(R.drawable.lake_dusk));
        assertEquals(R.drawable.lake_snow, scenes.pictureFor(WeatherIcon.SNOW, true, false));
        assertEquals(R.drawable.lake_stars, scenes.pictureFor(WeatherIcon.CLEAR, false, false));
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
            assertFalse(hasScene(controller.get()));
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

    @Test public void staleUnknownOrMissingWeatherClearsThePreviousScene() {
        try (var controller = Robolectric.buildActivity(MainActivity.class).setup()) {
            var activity = controller.get();
            assertTrue(hasScene(activity));
            // Keep the fetch timestamp fresh so this exercises only the cached observation.
            controller.pause();
            long now = System.currentTimeMillis();
            weather.edit().putLong("observed", now - 3_600_000L).apply();
            controller.resume();
            assertFalse(hasScene(activity));
            controller.pause();
            weather.edit().putLong("observed", now).putInt("code", 999).apply();
            controller.resume();
            assertFalse(hasScene(activity));
            controller.pause();
            weather.edit().putInt("code", 73).apply();
            controller.resume();
            assertTrue(hasScene(activity));
            controller.pause();
            prefs.edit().remove("latitude").remove("longitude").apply();
            controller.resume();
            assertFalse(hasScene(activity));
        }
    }
}
