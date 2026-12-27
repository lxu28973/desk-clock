package com.example.deskclock;

import android.content.Intent;
import android.os.Looper;
import android.widget.TextView;

import java.time.Duration;
import java.util.TimeZone;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.util.ReflectionHelpers;

import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28)
public class VisibleClockTest {
    @Before public void setup() {
        RuntimeEnvironment.getApplication().getSharedPreferences("MainActivity", 0).edit()
            .putBoolean("askedLocation", true).putBoolean("seconds", false).apply();
    }

    // Robolectric advances the handler's clock independently of the app's wall clock.
    private static String showPreviousMinute(MainActivity activity, TextView minutes) {
        ReflectionHelpers.callInstanceMethod(activity, "updateClock",
            ReflectionHelpers.ClassParameter.from(long.class, System.currentTimeMillis() - 60_000L));
        return minutes.getText().toString();
    }

    @Test public void visiblePausedClockTicksUntilStoppedAndResyncsOnReturn() {
        try (var controller = Robolectric.buildActivity(MainActivity.class).setup()) {
            var activity = controller.get();
            TextView minutes = activity.findViewById(R.id.minutes);
            controller.pause();
            String previous = showPreviousMinute(activity, minutes);
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(61));
            assertNotEquals(previous, minutes.getText().toString());

            controller.stop();
            String stopped = showPreviousMinute(activity, minutes);
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(61));
            assertEquals(stopped, minutes.getText().toString());
            controller.restart().start().resume();
            assertNotEquals(stopped, minutes.getText().toString());
        }
    }

    @Test public void timeZoneChangeRefreshesVisibleClockOnly() {
        TimeZone original = TimeZone.getDefault();
        TimeZone.setDefault(TimeZone.getTimeZone("UTC"));
        try (var controller = Robolectric.buildActivity(MainActivity.class).setup()) {
            var activity = controller.get();
            TextView hours = activity.findViewById(R.id.hours);
            String utc = hours.getText().toString();
            controller.pause().resume().pause();
            TimeZone.setDefault(TimeZone.getTimeZone("GMT+06:00"));
            activity.sendBroadcast(new Intent(Intent.ACTION_TIMEZONE_CHANGED));
            shadowOf(Looper.getMainLooper()).idle();
            String shifted = hours.getText().toString();
            assertNotEquals(utc, shifted);

            controller.stop();
            TimeZone.setDefault(TimeZone.getTimeZone("UTC"));
            activity.sendBroadcast(new Intent(Intent.ACTION_TIMEZONE_CHANGED));
            shadowOf(Looper.getMainLooper()).idle();
            assertEquals(shifted, hours.getText().toString());
        } finally {
            TimeZone.setDefault(original);
        }
    }
}
