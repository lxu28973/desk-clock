package com.example.deskclock;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Looper;

import org.junit.After;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowSystemClock;

import java.time.Duration;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

import kotlin.Unit;

import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28, qualifiers = "zh-rCN")
public class LocalConditionsPowerTest {
    private final Context app = RuntimeEnvironment.getApplication();
    private final SharedPreferences cache = app.getSharedPreferences("weather", Context.MODE_PRIVATE);
    private final BlockingQueue<String> requests = new LinkedBlockingQueue<>();
    private volatile Supplier<String> response = () -> "{}";
    private int updates;
    private final Weather weather = new Weather(app, url -> {
        requests.add(url.getQuery());
        return response.get();
    }, () -> {
        updates++;
        return Unit.INSTANCE;
    });

    @After public void close() {
        weather.close();
    }

    private void seed(int fetchedMinutes, int observedMinutes) {
        long now = System.currentTimeMillis();
        cache.edit().putString("place", "latitude=39.90&longitude=116.40")
            .putLong("fetched", now - fetchedMinutes * 60_000L)
            .putLong("observed", now - observedMinutes * 60_000L)
            .putFloat("temperature", 11).putFloat("apparent_temperature", 9).apply();
    }

    private String reading() {
        return "{\"current\":{\"temperature_2m\":18,\"wind_speed_10m\":3.6,\"time\":"
            + System.currentTimeMillis() / 1000 + "}}";
    }

    private ConditionsText current() {
        return weather.current(39.90, 116.40);
    }

    private void awaitFetch() throws InterruptedException {
        int before = updates;
        current();
        assertNotNull(requests.poll(2, TimeUnit.SECONDS));
        long stop = System.nanoTime() + TimeUnit.SECONDS.toNanos(2);
        while (updates == before && System.nanoTime() < stop) {
            shadowOf(Looper.getMainLooper()).idle();
            if (updates == before) Thread.sleep(5);
        }
        assertEquals(before + 1, updates);
    }

    private void expectRetryAfter(int minutes) throws InterruptedException {
        ShadowSystemClock.advanceBy(Duration.ofMinutes(minutes - 1));
        current();
        assertNull(requests.poll(50, TimeUnit.MILLISECONDS));
        ShadowSystemClock.advanceBy(Duration.ofMinutes(1));
        awaitFetch();
    }

    @Test public void saverKeepsObservationWarningsAndRefreshesAtFifteenMinutes() throws Exception {
        weather.setActive(true);
        weather.setPowerSaving(true);
        response = this::reading;
        seed(14, 31);
        assertTrue(current().getHeadline().contains("缓存"));
        assertNull(requests.poll(50, TimeUnit.MILLISECONDS));
        seed(15, 31);
        awaitFetch();
        assertTrue(current().getHeadline().contains("18°C"));
        assertFalse(current().getHeadline().contains("缓存"));
    }

    @Test public void switchingModesRecomputesFreshnessAndPendingRetry() throws Exception {
        weather.setActive(true);
        seed(4, 4);
        cache.edit().putInt("code", 61).apply();
        assertEquals(WeatherIcon.RAIN, current().getCurrentSky());
        assertNull(requests.poll(50, TimeUnit.MILLISECONDS));
        weather.setPowerSaving(true);
        seed(6, 6);
        current();
        assertNull(requests.poll(50, TimeUnit.MILLISECONDS));
        weather.setPowerSaving(false);
        awaitFetch();
        assertTrue(current().getHeadline().contains("缓存"));
        assertEquals(WeatherIcon.RAIN, current().getCurrentSky());
        seed(6, 31);
        assertNull(current().getCurrentSky());
        assertEquals(WeatherIcon.RAIN, current().getIcon());
        weather.setPowerSaving(true);
        ShadowSystemClock.advanceBy(Duration.ofMinutes(6));
        current();
        assertNull(requests.poll(50, TimeUnit.MILLISECONDS));
        weather.setPowerSaving(false);
        awaitFetch();
    }

    @Test public void saverBacksOffForOutagesAndNewPlaceDoesNotWait() throws Exception {
        weather.setPowerSaving(true);
        weather.setActive(true);
        awaitFetch();
        for (int minutes : new int[]{15, 30, 60, 60}) expectRetryAfter(minutes);
        weather.current(40.0, 116.5);
        String query = requests.poll(2, TimeUnit.SECONDS);
        assertNotNull(query);
        assertTrue(query.contains("latitude=40.00&longitude=116.50"));
    }

    @Test public void successfulRequestRestoresNormalRetryInterval() throws Exception {
        weather.setActive(true);
        awaitFetch();
        expectRetryAfter(5);
        response = this::reading;
        expectRetryAfter(10);
        response = () -> "{}";
        seed(6, 6);
        awaitFetch();
        expectRetryAfter(5);
    }

    @Test public void detailsCanRecoverEarlyFromAnUnexpectedFailure() throws Exception {
        weather.setActive(true);
        weather.setPowerSaving(true);
        response = () -> { throw new IllegalArgumentException(); };
        awaitFetch();
        response = this::reading;
        weather.current(39.90, 116.40, true);
        assertNull(requests.poll(50, TimeUnit.MILLISECONDS));
        ShadowSystemClock.advanceBy(Duration.ofSeconds(30));
        current();
        assertNull(requests.poll(50, TimeUnit.MILLISECONDS));
        weather.current(39.90, 116.40, true);
        awaitFetch();
        assertTrue(weather.current(39.90, 116.40, true).getHeadline().contains("18°C"));
        assertNull(requests.poll(50, TimeUnit.MILLISECONDS));
    }

    @Test public void returningAfterAnOutageAllowsOneThrottledRetry() throws Exception {
        weather.setActive(true);
        awaitFetch();
        weather.setActive(false);
        ShadowSystemClock.advanceBy(Duration.ofSeconds(29));
        current();
        weather.setActive(true);
        current();
        assertNull(requests.poll(50, TimeUnit.MILLISECONDS));
        ShadowSystemClock.advanceBy(Duration.ofSeconds(1));
        awaitFetch();
        weather.setActive(true);
        ShadowSystemClock.advanceBy(Duration.ofMinutes(1));
        current();
        assertNull(requests.poll(50, TimeUnit.MILLISECONDS));
        weather.setActive(false);
        response = this::reading;
        weather.setActive(true);
        awaitFetch();
        assertTrue(current().getHeadline().contains("18°C"));
        weather.setActive(false);
        weather.setActive(true);
        current();
        assertNull(requests.poll(50, TimeUnit.MILLISECONDS));
    }

    @Test public void pausingCancelsFetchAndDiscardsLateResults() throws Exception {
        CountDownLatch interrupted = new CountDownLatch(1);
        response = () -> {
            try {
                new CountDownLatch(1).await(5, TimeUnit.SECONDS);
            } catch (InterruptedException expected) {
                interrupted.countDown();
            }
            return reading();
        };
        weather.setActive(true);
        current();
        assertNotNull(requests.poll(2, TimeUnit.SECONDS));
        weather.setActive(false);
        assertTrue(interrupted.await(2, TimeUnit.SECONDS));
        current();
        assertNull(requests.poll(50, TimeUnit.MILLISECONDS));
        shadowOf(Looper.getMainLooper()).idle();
        assertFalse(cache.contains("place"));
        assertEquals(0, updates);
        response = this::reading;
        weather.setActive(true);
        awaitFetch();
    }
}
