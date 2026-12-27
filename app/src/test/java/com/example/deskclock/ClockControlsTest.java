package com.example.deskclock;

import android.app.Dialog;
import android.app.TimePickerDialog;
import android.content.Context;
import android.os.Looper;
import android.provider.Settings;
import android.view.View;
import android.widget.TextView;
import android.widget.CompoundButton;

import androidx.core.view.ViewCompat;
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat;

import java.time.ZoneId;
import java.time.ZonedDateTime;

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
@Config(sdk = {26, 35}, qualifiers = "zh-rCN-w360dp-h740dp-port-xhdpi")
public class ClockControlsTest {
    private final Context app = RuntimeEnvironment.getApplication();

    @Before public void setup() {
        app.getSharedPreferences("MainActivity", 0).edit().putBoolean("askedLocation", true).apply();
        Settings.System.putString(app.getContentResolver(), Settings.System.TIME_12_24, "24");
    }

    private static void idle() {
        shadowOf(Looper.getMainLooper()).idle();
    }

    private static Dialog shown() {
        idle();
        var dialog = ShadowDialog.getLatestDialog();
        assertTrue(dialog.isShowing());
        return dialog;
    }

    private static void click(Dialog dialog, int id) {
        View target = dialog.findViewById(id);
        assertTrue(target.isShown());
        if (target instanceof CompoundButton toggle) {
            boolean before = toggle.isChecked();
            toggle.performClick();
            assertNotEquals(before, toggle.isChecked());
        } else assertTrue(target.performClick());
        idle();
    }

    @Test @GraphicsMode(GraphicsMode.Mode.NATIVE)
    public void protectionIsOptInAndRestoresSecondsAndDimming() {
        var prefs = app.getSharedPreferences("MainActivity", 0);
        try (var controller = Robolectric.buildActivity(MainActivity.class).setup()) {
            var activity = controller.get();
            View root = activity.findViewById(R.id.root);
            assertEquals(1_000L, new DisplayOptions(prefs).getTickMillis());
            activity.findViewById(R.id.date_row).performClick();
            Dialog settings = shown();
            assertTrue(root.getKeepScreenOn());
            assertFalse(((SkyView) root.findViewById(R.id.sky_map)).getPowerSaving());
            assertFalse(((CompoundButton)settings.findViewById(R.id.power_saving)).isChecked());
            click(settings, R.id.power_saving);
            assertFalse(root.getKeepScreenOn());
            assertTrue(((SkyView) root.findViewById(R.id.sky_map)).getPowerSaving());
            CompoundButton seconds = settings.findViewById(R.id.show_seconds);
            assertFalse(seconds.isEnabled());
            assertFalse(seconds.isChecked());
            assertTrue(new DisplayOptions(prefs).getSeconds());
            assertEquals(60_000L, new DisplayOptions(prefs).getTickMillis());
            click(settings, R.id.panel_close);
            assertFalse(activity.findViewById(R.id.seconds).isShown());
            assertTrue(activity.findViewById(R.id.sky).isShown());
            assertTrue(activity.findViewById(R.id.date_row).isShown());
            assertTrue(root.getKeepScreenOn());
            assertFalse(((ClockDigits)root.findViewById(R.id.hours)).getShowRim());
            assertEquals(0.88f, root.getScaleX(), .001f);
            assertEquals(0.62f, root.getAlpha(), .001f);
            root.performClick();
            assertEquals(0.4f * 0.62f, root.getAlpha(), .001f);

            controller.recreate();
            activity = controller.get();
            root = activity.findViewById(R.id.root);
            assertEquals(0.4f * 0.62f, root.getAlpha(), .001f);
            root.performLongClick();
            settings = shown();
            assertTrue(((CompoundButton)settings.findViewById(R.id.power_saving)).isChecked());
            click(settings, R.id.power_saving);
            assertTrue(root.getKeepScreenOn());
            seconds = settings.findViewById(R.id.show_seconds);
            assertTrue(seconds.isEnabled() && seconds.isChecked());
            assertTrue(activity.findViewById(R.id.seconds).isShown());
            assertTrue(((ClockDigits)root.findViewById(R.id.minutes)).getShowRim());
            assertFalse(((SkyView) root.findViewById(R.id.sky_map)).getPowerSaving());
            assertEquals(1f, root.getScaleY(), 0f);
            assertEquals(0f, root.getTranslationX(), 0f);
            assertEquals(0f, root.getTranslationY(), 0f);
            assertEquals(0.4f, root.getAlpha(), .001f);
            click(settings, R.id.show_seconds);
            click(settings, R.id.power_saving);
            click(settings, R.id.power_saving);
            assertTrue(seconds.isEnabled());
            assertFalse(seconds.isChecked());
            assertEquals(60_000L, new DisplayOptions(prefs).getTickMillis());
        }
    }

    @Test @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Config(qualifiers = "en-rUS-w740dp-h360dp-land-xhdpi")
    public void protectionKeepsTwelveHourMarkersAndTheChosenFace() {
        Settings.System.putString(app.getContentResolver(), Settings.System.TIME_12_24, "12");
        app.getSharedPreferences("MainActivity", 0).edit()
            .putBoolean("analog", true).putBoolean("powerSaving", true).apply();
        try (var controller = Robolectric.buildActivity(MainActivity.class).setup()) {
            var activity = controller.get();
            idle();
            assertTrue(activity.findViewById(R.id.side_dial).isShown());
            assertTrue(activity.findViewById(R.id.hours).isShown());
            String weekday = ((TextView)activity.findViewById(R.id.weekday)).getText().toString();
            assertTrue(weekday, weekday.contains("AM") || weekday.contains("PM"));
            activity.findViewById(R.id.date_row).performClick();
            var settings = shown();
            click(settings, R.id.face_digital);
            click(settings, R.id.clock_only);
            click(settings, R.id.panel_close);
            assertTrue(activity.findViewById(R.id.period).isShown());
            assertFalse(activity.findViewById(R.id.seconds).isShown());
            assertFalse(activity.findViewById(R.id.sky).isShown());
        }
    }

    @Test public void olderSettingsAndUnknownKeysKeepThePreviousClockType() {
        var prefs = app.getSharedPreferences("MainActivity", 0);
        assertEquals(ClockFace.DIGITAL, new DisplayOptions(prefs).getFace());
        prefs.edit().putBoolean("analog", true).putBoolean("seconds", false).apply();
        assertEquals(ClockFace.ANALOG, new DisplayOptions(prefs).getFace());
        prefs.edit().putString("face", "unknown").apply();
        assertEquals(ClockFace.ANALOG, new DisplayOptions(prefs).getFace());
        for (var face : ClockFace.values()) {
            new DisplayOptions(prefs).setFace(face);
            assertEquals(face, new DisplayOptions(prefs).getFace());
            assertEquals(face.getAnalog(), prefs.getBoolean("analog", !face.getAnalog()));
            assertFalse(new DisplayOptions(prefs).getShowSeconds());
        }
    }

    @Test @GraphicsMode(GraphicsMode.Mode.NATIVE)
    public void eachPreviewSelectsExactlyOneFaceAndPreservesProtection() {
        var prefs = app.getSharedPreferences("MainActivity", 0);
        try (var controller = Robolectric.buildActivity(MainActivity.class).setup()) {
            var activity = controller.get();
            activity.findViewById(R.id.date_row).performClick();
            var settings = shown();
            click(settings, R.id.power_saving);
            for (var face : ClockFace.values()) {
                click(settings, face.getId());
                assertEquals(app.getString(R.string.scene_change, app.getString(face.getLabel())),
                    ViewCompat.getStateDescription(activity.findViewById(R.id.root)).toString());
                for (var tile : ClockFace.values()) {
                    View choice = settings.findViewById(tile.getId());
                    assertEquals(tile == face, choice.isSelected());
                    var node = AccessibilityNodeInfoCompat.wrap(choice.createAccessibilityNodeInfo());
                    assertTrue(node.isCheckable());
                    assertEquals(tile == face ? AccessibilityNodeInfoCompat.CHECKED_STATE_TRUE
                        : AccessibilityNodeInfoCompat.CHECKED_STATE_FALSE, node.getChecked());
                }
                assertEquals(face, new DisplayOptions(prefs).getFace());
                assertEquals(60_000L, new DisplayOptions(prefs).getTickMillis());
                assertFalse(settings.findViewById(R.id.show_seconds).isEnabled());
                assertEquals(face.getAnalog(), activity.findViewById(R.id.analog).isShown());
                assertEquals(face.getCustomDigits(), activity.findViewById(R.id.custom_digits).isShown());
                assertEquals(face == ClockFace.DIGITAL, activity.findViewById(R.id.hours).isShown());
                assertEquals(.88f, activity.findViewById(R.id.root).getScaleX(), .001f);
                assertTrue(((SkyView) activity.findViewById(R.id.sky_map)).getPowerSaving());
            }
            click(settings, R.id.face_flip);
            click(settings, R.id.panel_close);
            controller.recreate();
            activity = controller.get();
            idle();
            assertTrue(activity.findViewById(R.id.custom_digits).isShown());
            activity.findViewById(R.id.root).performLongClick();
            settings = shown();
            assertTrue(settings.findViewById(R.id.face_flip).isSelected());
            click(settings, R.id.power_saving);
            assertEquals(1_000L, new DisplayOptions(prefs).getTickMillis());
            assertEquals(ClockFace.FLIP, new DisplayOptions(prefs).getFace());
        }
    }

    @Test @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Config(qualifiers = "en-rUS-w640dp-h320dp-land-xhdpi")
    public void landscapeSwitchesBetweenSplitAndClockOnlyWithTwelveHourTime() {
        Settings.System.putString(app.getContentResolver(), Settings.System.TIME_12_24, "12");
        try (var controller = Robolectric.buildActivity(MainActivity.class).setup()) {
            var activity = controller.get();
            activity.findViewById(R.id.date_row).performClick();
            var settings = shown();
            click(settings, R.id.power_saving);
            for (var face : ClockFace.values()) {
                click(settings, face.getId());
                assertEquals(face.getAnalog(), activity.findViewById(R.id.side_dial).isShown());
                assertEquals(!face.getCustomDigits(), activity.findViewById(R.id.hours).isShown());
                assertEquals(face.getCustomDigits(), activity.findViewById(R.id.custom_digits).isShown());
                click(settings, R.id.clock_only);
                assertFalse(activity.findViewById(R.id.side_dial).isShown());
                assertEquals(face.getAnalog(), activity.findViewById(R.id.analog).isShown());
                assertEquals(!face.getCustomDigits(), activity.findViewById(R.id.period).isShown());
                if (face.getCustomDigits()) {
                    var time = activity.findViewById(R.id.custom_digits).getContentDescription().toString();
                    assertTrue(time, time.contains("AM") || time.contains("PM"));
                }
                click(settings, R.id.clock_only);
            }
        }
    }

    @Test public void nightOverrideExpiresAtNextBoundaryAndPreservesManualSetting() {
        var prefs = app.getSharedPreferences("MainActivity", 0);
        var display = new DisplayOptions(prefs);
        var evening = ZonedDateTime.of(2026, 2, 15, 21, 59, 0, 0, ZoneId.of("Asia/Shanghai"));
        display.toggle(evening);
        display.setAutomatic(true);
        assertFalse(display.dimmed(evening));
        assertTrue(display.dimmed(evening.plusMinutes(1)));
        display.toggle(evening.plusHours(2));
        assertFalse(new DisplayOptions(prefs).dimmed(evening.plusHours(3)));
        assertFalse(display.dimmed(evening.plusHours(10)));
        assertTrue(display.dimmed(evening.plusHours(25)));
        display.setHours(new NightHours(12 * 60, 15 * 60));
        assertTrue(display.dimmed(evening.withHour(12)));
        assertFalse(display.dimmed(evening.withHour(15)));
        display.setAutomatic(false);
        assertTrue(display.dimmed(evening));
    }

    @Test public void nightHoursFollowLocalTimeThroughSpringForward() {
        var before = ZonedDateTime.of(2026, 3, 7, 23, 0, 0, 0, ZoneId.of("America/New_York"));
        var hours = new NightHours(1320, 420);
        assertEquals(before.plusHours(7).toInstant().toEpochMilli(), hours.nextChange(before));
        assertFalse(hours.contains(420));
        assertTrue(hours.contains(1320));
        assertTrue(hours.contains(0));
    }

    @Test @GraphicsMode(GraphicsMode.Mode.NATIVE)
    public void minimalModeHasAWayBackAndSettingsPersist() {
        try (var controller = Robolectric.buildActivity(MainActivity.class).setup()) {
            var activity = controller.get();
            activity.findViewById(R.id.date_row).performClick();
            Dialog settings = shown();
            click(settings, R.id.face_analog);
            click(settings, R.id.show_seconds);
            click(settings, R.id.clock_only);
            click(settings, R.id.panel_close);
            assertEquals(View.VISIBLE, activity.findViewById(R.id.analog).getVisibility());
            assertEquals(View.GONE, activity.findViewById(R.id.date_row).getVisibility());
            assertEquals(View.GONE, activity.findViewById(R.id.sky).getVisibility());
            controller.recreate();
            activity = controller.get();
            idle();
            assertEquals(View.VISIBLE, activity.findViewById(R.id.analog).getVisibility());
            assertTrue(activity.findViewById(R.id.root).performLongClick());
            settings = shown();
            assertTrue(settings.findViewById(R.id.face_analog).isSelected());
            click(settings, R.id.face_digital);
            click(settings, R.id.clock_only);
            click(settings, R.id.panel_close);
            assertEquals(View.GONE, activity.findViewById(R.id.seconds).getVisibility());
            assertTrue(activity.findViewById(R.id.date_row).isShown());
            assertTrue(activity.findViewById(R.id.hours).isShown());
            assertEquals(app.getString(R.string.set_location), ((TextView) activity.findViewById(R.id.sky)).getText());
        }
    }

    @Test @GraphicsMode(GraphicsMode.Mode.NATIVE)
    public void scheduleCanBeEditedAndRestored() {
        try (var controller = Robolectric.buildActivity(MainActivity.class).setup()) {
            var activity = controller.get();
            activity.findViewById(R.id.date_row).performClick();
            Dialog settings = shown();
            click(settings, R.id.auto_dim);
            click(settings, R.id.dim_start);
            var time = (TimePickerDialog) shown();
            time.updateTime(21, 30);
            time.getButton(TimePickerDialog.BUTTON_POSITIVE).performClick();
            idle();
            assertTrue(((TextView)settings.findViewById(R.id.dim_start)).getText().toString().contains("21:30"));
            controller.recreate();
            assertTrue(((TextView)shown().findViewById(R.id.dim_start)).getText().toString().contains("21:30"));
        }
    }

    @Test @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Config(qualifiers = "en-rUS-w640dp-h320dp-land-xhdpi")
    public void landscapeKeepsTimeAndHandsSeparate() {
        try (var controller = Robolectric.buildActivity(MainActivity.class).setup()) {
            var activity = controller.get();
            activity.findViewById(R.id.date_row).performClick();
            var settings = shown();
            click(settings, R.id.face_analog);
            click(settings, R.id.panel_close);
            View dial = activity.findViewById(R.id.side_dial);
            View digital = activity.findViewById(R.id.hours);
            int[] a = new int[2], b = new int[2];
            dial.getLocationInWindow(a);
            digital.getLocationInWindow(b);
            assertTrue(dial.isShown() && digital.isShown());
            assertTrue(dial.getWidth() > 0 && a[0] + dial.getWidth() < b[0]);
            assertFalse(activity.findViewById(R.id.seconds).isShown());
        }
    }
}
