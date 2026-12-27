package com.example.deskclock;

import android.content.SharedPreferences;
import android.graphics.Rect;
import android.os.Looper;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.accessibility.AccessibilityNodeInfo;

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

import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;

@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = {26, 35}, qualifiers = "zh-rCN-w360dp-h740dp-port-xhdpi")
public class ClockLayoutTest {
    private final SharedPreferences prefs = RuntimeEnvironment.getApplication()
        .getSharedPreferences("MainActivity", 0);

    @Before public void setup() {
        prefs.edit().putBoolean("askedLocation", true).apply();
    }

    private static class Touch {
        final ClockLayout root;
        final long down;
        final float x, y;

        Touch(MainActivity activity, int targetId) {
            shadowOf(Looper.getMainLooper()).idle();
            root = activity.findViewById(R.id.root);
            View target = root.findViewById(targetId);
            assertTrue(target.isShown());
            Rect bounds = new Rect();
            target.getDrawingRect(bounds);
            root.offsetDescendantRectToMyCoords(target, bounds);
            x = bounds.centerX() - root.getScrollX();
            y = bounds.centerY() - root.getScrollY();
            down = SystemClock.uptimeMillis();
            send(MotionEvent.ACTION_DOWN, 0, 0);
        }

        void send(int action, float dx, float dy) {
            MotionEvent e = MotionEvent.obtain(down, SystemClock.uptimeMillis(), action, x + dx, y + dy, 0);
            root.dispatchTouchEvent(e);
            e.recycle();
        }

        void release(int dx, int dy) {
            send(MotionEvent.ACTION_UP, dx, dy);
            shadowOf(Looper.getMainLooper()).idle();
        }
    }

    @Test public void settingsHeaderOpensLocationAndLeavesSystemRotationAlone() throws Exception {
        try (var controller = Robolectric.buildActivity(MainActivity.class).setup()) {
            var activity = controller.get();
            var info = activity.getPackageManager().getActivityInfo(activity.getComponentName(), 0);
            assertEquals(android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED, info.screenOrientation);
            new Touch(activity, R.id.date_row).release(0, 0);
            var settings = ShadowDialog.getLatestDialog();
            View pin = settings.findViewById(R.id.change_place);
            assertTrue(pin.isShown());
            assertEquals(activity.getString(R.string.place_option), pin.getContentDescription());
            assertTrue(pin.performClick());
            shadowOf(Looper.getMainLooper()).idle();
            assertFalse(settings.isShowing());
            assertNotNull(ShadowDialog.getLatestDialog().findViewById(R.id.latitude));
        }
    }

    @Test public void tapAndAccessibilityClickEachToggleBrightnessOnce() {
        try (var controller = Robolectric.buildActivity(MainActivity.class).setup()) {
            Touch tap = new Touch(controller.get(), R.id.content);
            tap.release(1, 2);
            assertEquals(.4f, tap.root.getAlpha(), .001f);
            assertTrue(tap.root.performAccessibilityAction(AccessibilityNodeInfo.ACTION_CLICK, null));
            assertEquals(1f, tap.root.getAlpha(), .001f);
            assertEquals(ClockFace.DIGITAL, new DisplayOptions(prefs).getFace());
        }
    }

    @Test public void longPressAndDateTapOpenSettingsWithoutDimming() {
        try (var controller = Robolectric.buildActivity(MainActivity.class).setup()) {
            Touch hold = new Touch(controller.get(), R.id.content);
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ViewConfiguration.getLongPressTimeout() + 150L));
            hold.release(0, 0);
            assertTrue(ShadowDialog.getLatestDialog().isShowing());
            ShadowDialog.getLatestDialog().dismiss();
            new Touch(controller.get(), R.id.date_row).release(0, 0);
            assertTrue(ShadowDialog.getLatestDialog().isShowing());
            assertEquals(1f, hold.root.getAlpha(), .001f);
        }
    }

    @Test public void canceledAndMultiFingerDragsLeaveTheClockUnchanged() {
        try (var controller = Robolectric.buildActivity(MainActivity.class).setup()) {
            Touch one = new Touch(controller.get(), R.id.content);
            one.send(MotionEvent.ACTION_MOVE, -140, 0);
            one.send(MotionEvent.ACTION_CANCEL, -180, 0);

            Touch two = new Touch(controller.get(), R.id.content);
            var ids = new MotionEvent.PointerProperties[2];
            var points = new MotionEvent.PointerCoords[2];
            for (int i = 0; i < 2; i++) {
                ids[i] = new MotionEvent.PointerProperties();
                ids[i].id = i;
                points[i] = new MotionEvent.PointerCoords();
                points[i].x = two.x + 100 * i;
                points[i].y = two.y;
            }
            for (int action : new int[]{MotionEvent.ACTION_POINTER_DOWN, MotionEvent.ACTION_POINTER_UP}) {
                MotionEvent e = MotionEvent.obtain(two.down, SystemClock.uptimeMillis(),
                    action | (1 << MotionEvent.ACTION_POINTER_INDEX_SHIFT), 2, ids, points,
                    0, 0, 1f, 1f, 0, 0, 0, 0);
                two.root.dispatchTouchEvent(e);
                e.recycle();
            }
            two.release(-190, 0);
            assertEquals(ClockFace.DIGITAL, new DisplayOptions(prefs).getFace());
            assertEquals(1f, two.root.getAlpha(), .001f);
            assertFalse(two.root.isPressed());
        }
    }

    @Test @Config(qualifiers = "zh-rCN-w740dp-h360dp-land-xhdpi")
    public void landscapeSideDialAcceptsSwipesAndDoesNotDim() {
        prefs.edit().putString("face", "analog").apply();
        try (var controller = Robolectric.buildActivity(MainActivity.class).setup()) {
            Touch drag = new Touch(controller.get(), R.id.side_dial);
            drag.send(MotionEvent.ACTION_MOVE, -130, 0);
            drag.release(-200, 0);
            assertEquals(ClockFace.STAR, new DisplayOptions(prefs).getFace());
            assertEquals(1f, drag.root.getAlpha(), .001f);
        }
    }
}
