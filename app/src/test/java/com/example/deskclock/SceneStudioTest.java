package com.example.deskclock;

import android.app.Dialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.os.Looper;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.SeekBar;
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

import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;

@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = {26, 35}, qualifiers = "zh-rCN-w360dp-h740dp-port-xhdpi")
public class SceneStudioTest {
    private final Context app = RuntimeEnvironment.getApplication();
    private final SharedPreferences prefs = app.getSharedPreferences("MainActivity", 0);

    @Before public void seed() {
        long now = System.currentTimeMillis();
        prefs.edit().putBoolean("askedLocation", true)
            .putString("latitude", "31.23").putString("longitude", "121.47").apply();
        String place = "latitude=31.23&longitude=121.47";
        app.getSharedPreferences("weather", 0).edit().putString("place", place)
            .putLong("fetched", now).putLong("observed", now).putLong("model_time", now)
            .putInt("code", 61).putFloat("temperature", 18).putFloat("apparent_temperature", 17).apply();
        app.getSharedPreferences("air_quality", 0).edit().putString("place", place)
            .putLong("fetched", now).putLong("observed", now).putInt("aqi", 42).apply();
    }

    private static void idle() { shadowOf(Looper.getMainLooper()).idle(); }

    private static Dialog shown() {
        idle();
        Dialog dialog = ShadowDialog.getLatestDialog();
        assertTrue(dialog.isShowing());
        return dialog;
    }

    private static Dialog open(MainActivity activity) {
        activity.findViewById(R.id.date_row).performClick();
        assertTrue(shown().findViewById(R.id.scenery_button).performClick());
        return shown();
    }

    private static void move(SeekBar bar, int progress) {
        Bundle args = new Bundle();
        args.putFloat(AccessibilityNodeInfo.ACTION_ARGUMENT_PROGRESS_VALUE, progress);
        assertTrue(bar.performAccessibilityAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SET_PROGRESS.getId(), args));
        assertEquals(progress, bar.getProgress());
    }

    @Test public void playbackAndPauseKeepCurrentTimeSeparate() {
        try (var controller = Robolectric.buildActivity(MainActivity.class).setup()) {
            Dialog studio = open(controller.get());
            View preview = studio.findViewById(R.id.scenery_preview);
            SeekBar timeline = studio.findViewById(R.id.scenery_timeline);
            TextView play = studio.findViewById(R.id.scenery_play);
            move(timeline, 400);
            Object root = org.robolectric.util.ReflectionHelpers.callInstanceMethod(preview,"getViewRootImpl");
            org.robolectric.shadows.ShadowViewRootImpl shadow = org.robolectric.shadow.api.Shadow.extract(root);
            shadow.callWindowFocusChanged(true);
            idle();
            assertTrue(preview.hasWindowFocus());
            assertTrue(play.performClick());
            shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(1));
            assertTrue("Progress " + timeline.getProgress(),timeline.getProgress()>=435);
            play.performClick();
            int stopped = timeline.getProgress();
            shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(500));
            assertEquals(stopped,timeline.getProgress());
            assertNull(new DisplayOptions(prefs).getScenery());
        }
    }

    @Test public void shortcutsUseTheSavedLocationAndDoNotChangeTheLiveClock() {
        try (var controller = Robolectric.buildActivity(MainActivity.class).setup()) {
            var activity = controller.get();
            Dialog editor = open(activity);
            SeekBar bar = editor.findViewById(R.id.scenery_timeline);
            SeekBar brightness = editor.findViewById(R.id.backdrop_intensity);
            assertEquals(25, brightness.getMin());
            assertEquals(100, brightness.getMax());
            move(brightness, 25);
            assertEquals("25%", androidx.core.view.ViewCompat.getStateDescription(brightness).toString());
            var now = java.time.ZonedDateTime.now();
            var start = now.toLocalDate().atStartOfDay(now.getZone()).toInstant();
            var sun = new CelestialDay(now, 31.23, 121.47).getSun();
            for (int id : new int[]{R.id.scenery_sunrise, R.id.scenery_sunset}) {
                var event = id == R.id.scenery_sunrise ? sun.getRise() : sun.getSet();
                assertTrue(editor.findViewById(id).performClick());
                assertEquals(java.time.Duration.between(start, event.toInstant()).toMinutes(), bar.getProgress());
            }
            assertEquals(100, new DisplayOptions(prefs).getSceneBrightness());
        }
    }

    @Test public void autoPreviewTracksWeatherChangesWithoutOverridingManualSelection() {
        try (var controller = Robolectric.buildActivity(MainActivity.class).setup()) {
            var activity = controller.get();
            Dialog editor = open(activity);
            var weather = app.getSharedPreferences("weather", 0);
            weather.edit().putLong("model_time", System.currentTimeMillis() - 3_600_000L).apply();
            activity.sendBroadcast(new android.content.Intent(android.content.Intent.ACTION_TIME_CHANGED));
            idle();
            var studio = (SceneStudio) org.robolectric.util.ReflectionHelpers.getField(activity, "studio");
            assertNotNull(studio);
            assertEquals(WeatherIcon.CLEAR, org.robolectric.util.ReflectionHelpers.callInstanceMethod(studio, "getIcon"));
            editor.findViewById(R.id.scene_snow).performClick();
            studio.updateObserved(WeatherIcon.STORM);
            assertEquals(WeatherIcon.SNOW, org.robolectric.util.ReflectionHelpers.callInstanceMethod(studio, "getIcon"));
            editor.findViewById(R.id.scene_auto).performClick();
            assertEquals(WeatherIcon.STORM, org.robolectric.util.ReflectionHelpers.callInstanceMethod(studio, "getIcon"));
        }
    }

    @Test public void previewSurvivesRotationAndCancelsWithoutChangingTheClock() {
        try (var controller = Robolectric.buildActivity(MainActivity.class).setup()) {
            var activity = controller.get();
            TextView hours = activity.findViewById(R.id.hours);
            String realTime = hours.getText().toString();
            var scene = activity.findViewById(R.id.root).getBackground();
            var editor = open(activity);
            editor.findViewById(R.id.scene_snow).performClick();
            move(editor.findViewById(R.id.scenery_timeline), 720);
            move(editor.findViewById(R.id.backdrop_intensity), 50);
            assertEquals(realTime, hours.getText().toString());
            assertSame(scene, activity.findViewById(R.id.root).getBackground());
            assertNull(new DisplayOptions(prefs).getScenery());
            controller.recreate();
            editor = shown();
            assertTrue(editor.findViewById(R.id.scene_snow).isSelected());
            assertEquals(720, ((SeekBar) editor.findViewById(R.id.scenery_timeline)).getProgress());
            assertEquals(50, ((SeekBar) editor.findViewById(R.id.backdrop_intensity)).getProgress());
            editor.findViewById(R.id.panel_close).performClick();
            idle();
            assertNull(new DisplayOptions(prefs).getScenery());
            assertEquals(100, new DisplayOptions(prefs).getSceneBrightness());
        }
    }

    @Test public void fixedSceneWorksOfflineWithoutOverwritingActualWeather() {
        app.getSharedPreferences("weather", 0).edit().putLong("model_time", System.currentTimeMillis() - 3600000).apply();
        try (var controller = Robolectric.buildActivity(MainActivity.class).setup()) {
            var activity = controller.get();
            idle();
            View root = activity.findViewById(R.id.root);
            var night = java.time.ZonedDateTime.parse("2026-09-25T20:36+08:00");
            var scene = (WeatherLandscape) root.getBackground();
            scene.seek(night, 0);
            assertEquals(R.drawable.lake_stars, scene.coverImage());
            var editor = open(activity);
            editor.findViewById(R.id.scene_snow).performClick();
            move(editor.findViewById(R.id.backdrop_intensity), 45);
            editor.findViewById(R.id.scenery_done).performClick();
            idle();
            assertFalse(editor.isShowing());
            assertEquals(45, ((WeatherLandscape) root.getBackground()).getBrightness());
            assertEquals(WeatherIcon.SNOW, new DisplayOptions(prefs).getScenery());
            scene.seek(night, 0);
            assertEquals(R.drawable.lake_winter, scene.coverImage());
            assertTrue(((TextView)activity.findViewById(R.id.sky)).getText().toString().contains("雨"));
            controller.recreate();
            activity = controller.get();
            idle();
            root = activity.findViewById(R.id.root);
            assertEquals(45, ((WeatherLandscape) root.getBackground()).getBrightness());
            editor = open(activity);
            editor.findViewById(R.id.scene_auto).performClick();
            editor.findViewById(R.id.scenery_done).performClick();
            idle();
            scene = (WeatherLandscape) root.getBackground();
            scene.seek(night, 0);
            assertEquals(R.drawable.lake_stars, scene.coverImage());
            assertEquals(45, scene.getBrightness());
            assertNull(new DisplayOptions(prefs).getScenery());
        }
    }

    @Test public void previewWithoutLocationNeverSavesSampleCoordinates() {
        prefs.edit().remove("latitude").remove("longitude").apply();
        try (var controller = Robolectric.buildActivity(MainActivity.class).setup()) {
            var editor = open(controller.get());
            editor.findViewById(R.id.scene_snow).performClick();
            editor.findViewById(R.id.scenery_done).performClick();
            assertNotNull(shown().findViewById(R.id.latitude));
            assertFalse(prefs.contains("latitude"));
            assertFalse(prefs.contains("longitude"));
            assertNull(new DisplayOptions(prefs).getScenery());
        }
    }

    private static void drag(View view, int dx, int dy) {
        long start = SystemClock.uptimeMillis();
        for (int i = 0; i < 3; i++) {
            var e = MotionEvent.obtain(start, start + 80 * i,
                i == 0 ? MotionEvent.ACTION_DOWN : i == 1 ? MotionEvent.ACTION_MOVE : MotionEvent.ACTION_UP,
                340 + dx * i / 2f, 560 + dy * i / 2f, 0);
            view.dispatchTouchEvent(e);
            e.recycle();
        }
        idle();
    }

    @Test public void swipeWrapsAndNeverChangesBrightnessOrProtection() {
        prefs.edit().putBoolean("powerSaving", true).apply();
        try (var controller = Robolectric.buildActivity(MainActivity.class).setup()) {
            idle();
            View root = controller.get().findViewById(R.id.root);
            drag(root, 220, 5);
            assertEquals(ClockFace.ORBIT, new DisplayOptions(prefs).getFace());
            drag(root, -230, 0);
            assertEquals(ClockFace.DIGITAL, new DisplayOptions(prefs).getFace());
            drag(root, 0, 240);
            assertEquals(ClockFace.DIGITAL, new DisplayOptions(prefs).getFace());
            assertEquals(.62f, root.getAlpha(), .001f);
            assertTrue(new DisplayOptions(prefs).getPowerSaving());
        }
    }
}
