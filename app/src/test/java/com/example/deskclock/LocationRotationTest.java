package com.example.deskclock;

import android.Manifest;
import android.app.AlertDialog;
import android.app.Application;
import android.app.Dialog;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.location.LocationManager;
import android.os.Looper;
import android.widget.EditText;
import android.widget.TextView;

import java.time.Duration;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowDialog;
import org.robolectric.shadows.ShadowSystemClock;

import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = {26, 28, 35}, qualifiers = "zh-rCN")
public class LocationRotationTest {
    private final Application app = RuntimeEnvironment.getApplication();
    private final SharedPreferences prefs = app.getSharedPreferences("MainActivity", 0);
    private final LocationManager manager = app.getSystemService(LocationManager.class);

    @Before public void setup() {
        ShadowSystemClock.advanceBy(Duration.ofHours(2));
        shadowOf(app).grantPermissions(Manifest.permission.ACCESS_COARSE_LOCATION);
        shadowOf(manager).setLocationEnabled(true);
        shadowOf(manager).setProviderEnabled(LocationManager.NETWORK_PROVIDER, true);
    }

    private ActivityController<MainActivity> launch() {
        return Robolectric.buildActivity(MainActivity.class).setup();
    }

    private static void waitSeconds(int n) {
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(n));
    }

    private static AlertDialog currentDialog() {
        shadowOf(Looper.getMainLooper()).idle();
        AlertDialog dialog = (AlertDialog) ShadowDialog.getLatestDialog();
        assertNotNull("expected location dialog", dialog);
        assertTrue("expected location dialog to still be visible", dialog.isShowing());
        assertEquals(1, ShadowDialog.getShownDialogs().stream().filter(Dialog::isShowing).count());
        return dialog;
    }

    private void assertMessage(int res) {
        TextView message = currentDialog().findViewById(android.R.id.message);
        assertNotNull(message);
        assertEquals(app.getString(res), message.getText().toString());
    }

    @Test public void unsavedDraftSurvivesRecreation() {
        prefs.edit().putBoolean("askedLocation", true).apply();
        try (var controller = launch()) {
            controller.get().findViewById(R.id.sky).performLongClick();
            var first = currentDialog();
            ((EditText) first.findViewById(R.id.latitude)).setText("-23.5");
            ((EditText) first.findViewById(R.id.longitude)).setText("121.");
            controller.recreate();
            var second = currentDialog();
            assertFalse(first.isShowing());
            assertEquals("-23.5", ((EditText) second.findViewById(R.id.latitude)).getText().toString());
            assertEquals("121.", ((EditText) second.findViewById(R.id.longitude)).getText().toString());
            assertFalse(prefs.contains("latitude"));
            assertFalse(prefs.contains("longitude"));
        }
    }

    @Test public void restoredDraftIsValidatedBeforeSaving() {
        prefs.edit().putBoolean("askedLocation", true).apply();
        long now = System.currentTimeMillis();
        for (String store : new String[]{"weather", "air_quality"}) {
            app.getSharedPreferences(store, 0).edit().putString("place", "latitude=31.23&longitude=121.47")
                    .putLong("fetched", now).putLong("observed", now).putFloat("apparent_temperature", 17).apply();
        }
        try (var controller = launch()) {
            controller.get().findViewById(R.id.sky).performLongClick();
            var first = currentDialog();
            ((EditText) first.findViewById(R.id.latitude)).setText("31.23");
            ((EditText) first.findViewById(R.id.longitude)).setText("181");
            controller.recreate();
            var restored = currentDialog();
            restored.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
            assertSame(restored, currentDialog());
            assertFalse(prefs.contains("latitude"));
            EditText longitude = restored.findViewById(R.id.longitude);
            assertNotNull(longitude.getError());
            longitude.setText("121.47");
            restored.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
            assertFalse(restored.isShowing());
            assertEquals("31.23", prefs.getString("latitude", null));
            assertEquals("121.47", prefs.getString("longitude", null));
        }
    }

    @Test public void newFixKeepsTheSavedLakeThroughRotationAndCancellation() {
        prefs.edit().putBoolean("askedLocation", true)
            .putString("latitude", "31.23").putString("longitude", "121.47").apply();
        long now = System.currentTimeMillis();
        for (String store : new String[]{"weather", "air_quality"}) {
            app.getSharedPreferences(store, 0).edit().putString("place", "latitude=31.23&longitude=121.47")
                .putLong("fetched", now).putLong("observed", now).putInt("code", 61)
                .putFloat("apparent_temperature", 17).apply();
        }
        try (var controller = launch()) {
            var root = controller.get().findViewById(R.id.root);
            var first = root.getBackground();
            assertTrue(first instanceof WeatherLandscape);
            controller.get().findViewById(R.id.sky).performLongClick();
            currentDialog().getButton(AlertDialog.BUTTON_NEUTRAL).performClick();
            waitSeconds(1);
            assertSame(first, root.getBackground());
            controller.recreate();
            waitSeconds(1);
            var next = (WeatherLandscape) controller.get().findViewById(R.id.root).getBackground();
            assertNotNull(next);
            next.seek(java.time.ZonedDateTime.parse("2026-09-25T22:00+08:00"), 0);
            assertEquals(R.drawable.lake_shower, next.coverImage());
            controller.get().findViewById(R.id.sky).performClick();
            assertSame(next, controller.get().findViewById(R.id.root).getBackground());
            assertTrue(shadowOf(manager).getLegacyLocationRequests(LocationManager.NETWORK_PROVIDER).isEmpty());
        }
    }

    @Test public void approximateDeadlineSpansRecreation() {
        try (var controller = launch()) {
            waitSeconds(18);
            controller.recreate();
            waitSeconds(3);
            assertMessage(R.string.location_timeout);
            assertTrue(shadowOf(manager).getLegacyLocationRequests(LocationManager.NETWORK_PROVIDER).isEmpty());
            currentDialog().getButton(AlertDialog.BUTTON_NEGATIVE).performClick();
            waitSeconds(18);
            assertEquals(1, shadowOf(manager).getLegacyLocationRequests(LocationManager.NETWORK_PROVIDER).size());
            waitSeconds(3);
            assertMessage(R.string.location_timeout);
        }
    }

    @Test public void satelliteDeadlineSpansRecreation() {
        prefs.edit().putBoolean("askedLocation", true).apply();
        shadowOf(app).grantPermissions(Manifest.permission.ACCESS_FINE_LOCATION);
        shadowOf(manager).setProviderEnabled(LocationManager.GPS_PROVIDER, true);
        try (var controller = launch()) {
            controller.get().findViewById(R.id.sky).performLongClick();
            currentDialog().findViewById(R.id.satellite).performClick();
            waitSeconds(58);
            controller.recreate();
            waitSeconds(3);
            assertMessage(R.string.satellite_timeout);
            assertTrue(shadowOf(manager).getLegacyLocationRequests(LocationManager.GPS_PROVIDER).isEmpty());
        }
    }

    @Test public void timeSpentGrantingPermissionDoesNotConsumeSatelliteTimeout() {
        prefs.edit().putBoolean("askedLocation", true).apply();
        shadowOf(manager).setProviderEnabled(LocationManager.GPS_PROVIDER, true);
        try (var controller = launch()) {
            controller.get().findViewById(R.id.sky).performLongClick();
            currentDialog().findViewById(R.id.satellite).performClick();
            var permission = shadowOf(controller.get()).getLastRequestedPermission();
            assertNotNull(permission);
            controller.recreate();
            waitSeconds(65);
            assertNull(shadowOf(controller.get()).getLastRequestedPermission());
            assertTrue(shadowOf(manager).getLegacyLocationRequests(LocationManager.GPS_PROVIDER).isEmpty());
            shadowOf(app).grantPermissions(Manifest.permission.ACCESS_FINE_LOCATION);
            controller.get().onRequestPermissionsResult(permission.requestCode, permission.requestedPermissions,
                    new int[]{PackageManager.PERMISSION_GRANTED, PackageManager.PERMISSION_GRANTED});
            waitSeconds(58);
            assertEquals(1, shadowOf(manager).getLegacyLocationRequests(LocationManager.GPS_PROVIDER).size());
            waitSeconds(3);
            assertMessage(R.string.satellite_timeout);
        }
    }

    @Test public void failedLocationDialogSurvivesRecreation() {
        try (var controller = launch()) {
            waitSeconds(21);
            assertMessage(R.string.location_timeout);
            controller.recreate();
            assertMessage(R.string.location_timeout);
            currentDialog().getButton(AlertDialog.BUTTON_NEUTRAL).performClick();
            assertNotNull(currentDialog().findViewById(R.id.latitude));
        }
    }
}
