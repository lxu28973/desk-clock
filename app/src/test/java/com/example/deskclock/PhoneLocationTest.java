package com.example.deskclock;

import android.Manifest;
import android.app.AlertDialog;
import android.app.Application;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.location.Location;
import android.location.LocationManager;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.Settings;
import android.widget.TextView;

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
import org.robolectric.shadows.ShadowToast;

import java.time.Duration;

import static android.location.LocationManager.FUSED_PROVIDER;
import static android.location.LocationManager.GPS_PROVIDER;
import static android.location.LocationManager.NETWORK_PROVIDER;
import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = {26, 28, 35}, qualifiers = "zh-rCN")
public class PhoneLocationTest {
    private final Application app = RuntimeEnvironment.getApplication();
    private final SharedPreferences prefs = app.getSharedPreferences("MainActivity", 0);
    private final LocationManager manager = app.getSystemService(LocationManager.class);

    @Before public void setup() {
        ShadowSystemClock.advanceBy(Duration.ofHours(2));
        shadowOf(app).grantPermissions(Manifest.permission.ACCESS_COARSE_LOCATION);
        shadowOf(manager).setLocationEnabled(true);
        shadowOf(manager).setProviderEnabled(NETWORK_PROVIDER, true);
        for (String cache : new String[]{"weather", "air_quality"}) {
            app.getSharedPreferences(cache, 0).edit()
                .putString("place", "latitude=31.23&longitude=121.47")
                .putLong("fetched", System.currentTimeMillis())
                .putLong("observed", System.currentTimeMillis())
                .putFloat("apparent_temperature", 21f).apply();
        }
    }

    private Location fix(String provider, long ageSeconds) {
        Location result = new Location(provider);
        result.setLatitude(31.23);
        result.setLongitude(121.47);
        result.setAccuracy(2000);
        result.setTime(System.currentTimeMillis() - ageSeconds * 1000);
        result.setElapsedRealtimeNanos(SystemClock.elapsedRealtimeNanos() - ageSeconds * 1_000_000_000);
        return result;
    }

    private ActivityController<MainActivity> launch() {
        return Robolectric.buildActivity(MainActivity.class).setup();
    }

    private void checkSaved(MainActivity activity) {
        shadowOf(Looper.getMainLooper()).idle();
        assertEquals("31.23", prefs.getString("latitude", null));
        assertEquals("121.47", prefs.getString("longitude", null));
        assertTrue(((TextView)activity.findViewById(R.id.sky)).getText().toString().contains("21°C"));
    }

    private AlertDialog dialog() {
        shadowOf(Looper.getMainLooper()).idle();
        AlertDialog dialog = (AlertDialog) ShadowDialog.getLatestDialog();
        assertNotNull(dialog);
        assertTrue(dialog.isShowing());
        return dialog;
    }

    private void assertMessage(int resource) {
        TextView message = dialog().findViewById(android.R.id.message);
        assertEquals(app.getString(resource), message.getText().toString());
    }

    private void useSavedPlace() {
        prefs.edit().putString("latitude", "31.23").putString("longitude", "121.47").apply();
    }

    private void requestSatellite(MainActivity activity) {
        activity.findViewById(R.id.sky).performLongClick();
        dialog().findViewById(R.id.satellite).performClick();
    }

    @Test public void recentNetworkFixSufficesWhenNoNewUpdateArrives() {
        shadowOf(manager).simulateLocation(fix(NETWORK_PROVIDER, 65));
        try (var controller = launch()) {
            checkSaved(controller.get());
        }
    }

    @Test @Config(sdk = 35)
    public void fusedCanSucceedWhileEnabledNetworkIsSilent() {
        shadowOf(manager).setProviderEnabled(FUSED_PROVIDER, true);
        try (var controller = launch()) {
            shadowOf(manager).simulateLocation(fix(FUSED_PROVIDER, 0));
            checkSaved(controller.get());
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(31));
            assertNull(ShadowDialog.getLatestDialog());
        }
    }

    @Test public void fallsBackToTenMinuteWindowOnlyAfterWaitingForANewFix() {
        shadowOf(manager).simulateLocation(fix(NETWORK_PROVIDER, 240));
        try (var controller = launch()) {
            assertFalse(prefs.contains("latitude"));
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(21));
            checkSaved(controller.get());
            assertEquals(app.getString(R.string.recent_location), ShadowToast.getTextOfLatestToast());
        }
    }

    @Test public void timeoutDoesNotUseOldCoordinatesOrAutomaticallyRequestPrecision() {
        shadowOf(manager).simulateLocation(fix(NETWORK_PROVIDER, 900));
        shadowOf(manager).setProviderEnabled(GPS_PROVIDER, true);
        try (var controller = launch()) {
            var activity = controller.get();
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(21));
            assertMessage(R.string.location_timeout);
            assertFalse(prefs.contains("latitude"));
            assertNull(shadowOf(activity).getLastRequestedPermission());
            dialog().getButton(AlertDialog.BUTTON_POSITIVE).performClick();
            shadowOf(Looper.getMainLooper()).idle();
            var request = shadowOf(activity).getLastRequestedPermission();
            assertArrayEquals(new String[]{Manifest.permission.ACCESS_COARSE_LOCATION,
                Manifest.permission.ACCESS_FINE_LOCATION}, request.requestedPermissions);
            shadowOf(app).grantPermissions(Manifest.permission.ACCESS_FINE_LOCATION);
            activity.onRequestPermissionsResult(request.requestCode, request.requestedPermissions,
                new int[]{PackageManager.PERMISSION_GRANTED, PackageManager.PERMISSION_GRANTED});
            shadowOf(manager).simulateLocation(fix(NETWORK_PROVIDER, 0));
            shadowOf(Looper.getMainLooper()).idle();
            assertFalse(prefs.contains("latitude"));
            Location satellite = fix(GPS_PROVIDER, 0);
            satellite.setLatitude(31.22783);
            satellite.setLongitude(121.47328);
            shadowOf(manager).simulateLocation(satellite);
            checkSaved(activity);
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(61));
            assertFalse(ShadowDialog.getLatestDialog().isShowing());
        }
    }

    @Test public void permissionDowngradeKeepsPreviousPlace() {
        useSavedPlace();
        try (var controller = launch()) {
            var activity = controller.get();
            requestSatellite(activity);
            var request = shadowOf(activity).getLastRequestedPermission();
            activity.onRequestPermissionsResult(request.requestCode, request.requestedPermissions,
                new int[]{PackageManager.PERMISSION_GRANTED, PackageManager.PERMISSION_DENIED});
            assertMessage(R.string.satellite_permission);
            checkSaved(activity);
        }
    }

    @Test public void ordinaryRequestNeverStartsGpsEvenWithPrecisePermission() {
        shadowOf(app).grantPermissions(Manifest.permission.ACCESS_FINE_LOCATION);
        shadowOf(manager).setProviderEnabled(GPS_PROVIDER, true);
        try (var controller = launch()) {
            assertTrue(shadowOf(manager).getLegacyLocationRequests(GPS_PROVIDER).isEmpty());
            Location invalid = fix(NETWORK_PROVIDER, 0);
            invalid.setLatitude(91);
            shadowOf(manager).simulateLocation(invalid);
            shadowOf(Looper.getMainLooper()).idle();
            assertFalse(prefs.contains("latitude"));
            // Deliver the next update after the requested one-second interval.
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1));
            Location valid = fix(NETWORK_PROVIDER, 0);
            valid.setLongitude(121.46712);
            shadowOf(manager).simulateLocation(valid);
            checkSaved(controller.get());
        }
    }

    @Test @Config(sdk = 28)
    public void satelliteRequestSurvivesRotation() {
        shadowOf(app).grantPermissions(Manifest.permission.ACCESS_FINE_LOCATION);
        shadowOf(manager).setProviderEnabled(GPS_PROVIDER, true);
        try (var controller = launch()) {
            requestSatellite(controller.get());
            controller.recreate();
            assertEquals(1, shadowOf(manager).getLegacyLocationRequests(GPS_PROVIDER).size());
            shadowOf(manager).simulateLocation(fix(GPS_PROVIDER, 0));
            checkSaved(controller.get());
            assertTrue(shadowOf(manager).getLegacyLocationRequests(GPS_PROVIDER).isEmpty());
        }
    }

    @Test @Config(sdk = 28)
    public void settingsCanReturnWithoutStoppingActivity() {
        shadowOf(manager).setLocationEnabled(false);
        try (var controller = launch()) {
            assertMessage(R.string.location_disabled);
            dialog().getButton(AlertDialog.BUTTON_POSITIVE).performClick();
            shadowOf(Looper.getMainLooper()).idle();
            controller.pause();
            shadowOf(manager).setLocationEnabled(true);
            controller.resume();
            shadowOf(manager).simulateLocation(fix(NETWORK_PROVIDER, 0));
            checkSaved(controller.get());
        }
    }

    @Test public void satelliteTimeoutOrCancelNeverReplacesSavedWeather() {
        useSavedPlace();
        shadowOf(app).grantPermissions(Manifest.permission.ACCESS_FINE_LOCATION);
        shadowOf(manager).setProviderEnabled(GPS_PROVIDER, true);
        try (var controller = launch()) {
            var activity = controller.get();
            requestSatellite(activity);
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(61));
            assertMessage(R.string.satellite_timeout);
            checkSaved(activity);
            dialog().getButton(AlertDialog.BUTTON_NEGATIVE).performClick();
            shadowOf(Looper.getMainLooper()).idle();
            TextView footer = activity.findViewById(R.id.sky);
            assertEquals(app.getString(R.string.locating_satellite), footer.getText().toString());
            footer.performClick();
            Location lateFix = fix(GPS_PROVIDER, 0);
            lateFix.setLatitude(40.5);
            shadowOf(manager).simulateLocation(lateFix);
            checkSaved(activity);
        }
    }

    @Test @Config(sdk = 35)
    public void disabledLocationOffersSettingsAndRetriesWhenReturning() {
        shadowOf(manager).setLocationEnabled(false);
        try (var controller = launch()) {
            var activity = controller.get();
            assertMessage(R.string.location_disabled);
            dialog().getButton(AlertDialog.BUTTON_POSITIVE).performClick();
            shadowOf(Looper.getMainLooper()).idle();
            assertEquals(Settings.ACTION_LOCATION_SOURCE_SETTINGS, shadowOf(activity).getNextStartedActivity().getAction());
            controller.pause().stop();
            shadowOf(manager).setLocationEnabled(true);
            controller.restart().start().resume();
            shadowOf(manager).simulateLocation(fix(NETWORK_PROVIDER, 0));
            checkSaved(activity);
        }
    }

    @Test public void leavingClockCancelsSatelliteRequest() {
        useSavedPlace();
        shadowOf(app).grantPermissions(Manifest.permission.ACCESS_FINE_LOCATION);
        shadowOf(manager).setProviderEnabled(GPS_PROVIDER, true);
        try (var controller = launch()) {
            requestSatellite(controller.get());
            assertFalse(shadowOf(manager).getLegacyLocationRequests(GPS_PROVIDER).isEmpty());
            controller.pause().stop();
            assertTrue(shadowOf(manager).getLegacyLocationRequests(GPS_PROVIDER).isEmpty());
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(61));
            assertFalse(ShadowDialog.getLatestDialog().isShowing());
        }
    }
}
