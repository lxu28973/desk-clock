package com.example.deskclock;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.os.Looper;
import android.view.View;
import android.widget.TextView;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowSystemClock;

import java.time.Duration;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.util.StringJoiner;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28, qualifiers = "zh-rCN-mdpi")
public class ForecastTest {
    private final Context context = RuntimeEnvironment.getApplication();
    private final ZonedDateTime now = ZonedDateTime.parse("2026-12-31T22:45:00+08:00");
    private final ForecastSource source = new ForecastSource(context, 31.22894, 121.46741, url -> {
        assertEquals("api.open-meteo.com", url.getHost());
        assertTrue(url.getQuery().startsWith("latitude=31.23&longitude=121.47&"));
        assertTrue(url.getQuery().contains("timeformat=unixtime"));
        return "{\"hourly\":" + hourly() + "}";
    });

    private String hourly() {
        return hourly(now);
    }

    private String hourly(ZonedDateTime time) {
        StringJoiner times = new StringJoiner(",", "[", "]");
        for (int i = 0; i <= 7; i++) {
            times.add(String.valueOf(time.withMinute(0).withSecond(0).plusHours(i).toEpochSecond()));
        }
        return "{\"time\":" + times + ",\"temperature_2m\":[1,0.2,-1.6,-4,-4,-4,-3,-3],"
            + "\"precipitation_probability\":[0,10,90,100,null,-1,101,0],"
            + "\"weather_code\":[0,2,61,71,3,45,0,0],\"is_day\":[0,0,0,0,0,0,0,0]}";
    }

    @Test public void forecastStartsAtNextHourAndCrossesMidnight() {
        var hours = source.accept(source.fetch(), now).getHours();
        assertEquals(6, hours.size());
        assertEquals(23, hours.get(0).getTime().getHour());
        assertEquals(2027, hours.get(1).getTime().getYear());
        assertEquals(-2, hours.get(1).getTemperature());
        assertEquals(Integer.valueOf(100), hours.get(2).getProbability());
        assertFalse(hours.get(0).getDaylight());
        for (int i = 3; i < 6; i++) assertNull(hours.get(i).getProbability());
    }

    @Test public void brokenOrIncompleteUpdatesNeverReplaceGoodData() {
        source.accept(hourly(), now);
        assertNull(source.accept("invalid", now));
        assertNull(source.accept(hourly().replace("-1.6", "null"), now));
        assertNull(source.accept(hourly().replace("temperature_2m", "other"), now));
        assertTrue(source.cached(now).fresh(now));
        assertEquals(-2, source.cached(now).getHours().get(1).getTemperature());
    }

    @Test public void deniedNetworkKeepsTheCachedForecast() {
        source.accept(hourly(), now);
        var blocked = new ForecastSource(context, 31.23, 121.47, url -> {
            throw new SecurityException("Network blocked");
        });
        assertNull(blocked.fetch());
        assertEquals(-2, blocked.cached(now.plusMinutes(10)).getHours().get(1).getTemperature());
    }

    @Test public void cachedForecastAdvancesWithTheHourAndIsolatedByLocation() {
        source.accept(hourly(), now);
        var other = new ForecastSource(context, 30.0, 121.47, url -> "");
        assertNull(other.cached(now));
        assertNull(source.cached(now.minusMinutes(1)));
        assertFalse(source.cached(now.plusHours(1)).fresh(now.plusHours(1)));
        assertEquals(0, source.cached(now.plusHours(1)).getHours().get(0).getTime().getHour());
        assertNull(source.cached(now.plusHours(2))); // Less than six future slots.
    }

    @Test @GraphicsMode(GraphicsMode.Mode.NATIVE)
    public void narrowChartHasAccessibleLabelsAndDrawsEachPoint() {
        var chart = new ForecastChart(context, source.accept(hourly(), now).getHours());
        String text = chart.getContentDescription().toString();
        assertTrue(text.contains("-2°C"));
        assertTrue(text.contains("降水概率 100%"));
        assertEquals(7, text.split("\n").length);
        chart.layout(0, 0, 252, 176);
        Bitmap image = Bitmap.createBitmap(252, 176, Bitmap.Config.ARGB_8888);
        chart.draw(new Canvas(image));
        for (int x = 21; x < 252; x += 42) {
            boolean point = false;
            for (int y = 101; y <= 139; y++) {
                int pixel = image.getPixel(x, y);
                if (Color.alpha(pixel) > 180 && Color.red(pixel) > 180) point = true;
            }
            assertTrue("missing point at " + x, point);
        }
    }

    @Test @GraphicsMode(GraphicsMode.Mode.NATIVE)
    public void visiblePanelCanRetryAndReopenOffline() throws InterruptedException {
        var requests = new AtomicInteger();
        var stub = new ForecastSource(context, 31.23, 121.47, url ->
            requests.incrementAndGet() == 1 ? "{}" : "{\"hourly\":" + hourly() + "}");
        try (var controller = Robolectric.buildActivity(Activity.class).setup()) {
            var activity = controller.get();
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(50));
            var dialog = new Dialog(activity);
            var panel = new ForecastPanel(activity, 31.23, 121.47, now, stub);
            dialog.setContentView(panel);
            assertEquals(0, requests.get());
            dialog.show();
            waitForResult(panel, requests);
            assertEquals(context.getString(R.string.forecast_retry), ((TextView) panel.getChildAt(0)).getText());
            panel.getChildAt(0).performClick();
            waitForResult(panel, requests);
            assertTrue(panel.getChildAt(0) instanceof ForecastChart);
            dialog.dismiss();
            var reopened = new ForecastPanel(activity, 31.23, 121.47, now, stub);
            var second = new Dialog(activity);
            second.setContentView(reopened);
            second.show();
            waitForResult(reopened, requests);
            assertTrue(reopened.getChildAt(0) instanceof ForecastChart);
            assertEquals(2, requests.get());
            second.dismiss();
        }
    }

    @Test @Config(sdk = {26, 35}) @GraphicsMode(GraphicsMode.Mode.NATIVE)
    public void emptyPanelRecoversAtNextHourAfterNetworkException() throws InterruptedException {
        var requests = new AtomicInteger();
        var stub = new ForecastSource(context, 31.23, 121.47, url -> {
            if (requests.incrementAndGet() == 1) throw new IllegalStateException("Lost network");
            return "{\"hourly\":" + hourly(ZonedDateTime.now(ZoneOffset.UTC)) + "}";
        });
        try (var controller = Robolectric.buildActivity(Activity.class).setup()) {
            var dialog = new Dialog(controller.get());
            var panel = new ForecastPanel(controller.get(), 31.23, 121.47, null, stub);
            dialog.setContentView(panel);
            panel.refresh();
            assertEquals(0, requests.get());
            dialog.show();
            waitForResult(panel, requests);
            assertEquals(context.getString(R.string.forecast_retry), ((TextView) panel.getChildAt(0)).getText());
            assertEquals(1, requests.get());
            ShadowSystemClock.advanceBy(Duration.ofHours(1));
            waitForResult(panel, requests);
            assertTrue(panel.getChildAt(0) instanceof ForecastChart);
            assertEquals(2, requests.get());
            dialog.dismiss();
            ShadowSystemClock.advanceBy(Duration.ofHours(1));
            shadowOf(Looper.getMainLooper()).idle();
            panel.refresh();
            assertEquals(2, requests.get());
        }
    }

    @Test @GraphicsMode(GraphicsMode.Mode.NATIVE)
    public void hidingPanelCancelsInFlightRequestAndIgnoresLateResponse() throws InterruptedException {
        var requests = new AtomicInteger();
        var started = new CountDownLatch(1);
        var cancelled = new CountDownLatch(1);
        var stub = new ForecastSource(context, 31.23, 121.47, url -> {
            if (requests.incrementAndGet() > 1) return "{}";
            started.countDown();
            try {
                new CountDownLatch(1).await(5, TimeUnit.SECONDS);
            } catch (InterruptedException expected) {
                cancelled.countDown();
            }
            return "{\"hourly\":" + hourly() + "}";
        });
        try (var controller = Robolectric.buildActivity(Activity.class).setup()) {
            var dialog = new Dialog(controller.get());
            var panel = new ForecastPanel(controller.get(), 31.23, 121.47, now, stub);
            dialog.setContentView(panel);
            dialog.show();
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(100));
            assertTrue(started.await(2, TimeUnit.SECONDS));
            panel.setVisibility(View.INVISIBLE);
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(100));
            assertTrue(cancelled.await(2, TimeUnit.SECONDS));
            panel.refresh();
            assertEquals(1, requests.get());
            panel.setVisibility(View.VISIBLE);
            waitForResult(panel, requests);
            assertEquals(2, requests.get());
            assertNull(stub.cached(now));
            assertEquals(context.getString(R.string.forecast_retry), ((TextView) panel.getChildAt(0)).getText());
            dialog.dismiss();
        }
    }

    private void waitForResult(ForecastPanel panel, AtomicInteger requests) throws InterruptedException {
        long limit = System.nanoTime() + 2_000_000_000L;
        do {
            // The dialog only becomes visible after the first frame is scheduled.
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(32));
            var first = panel.getChildAt(0);
            if (first instanceof ForecastChart || first != null && first.isClickable()) return;
            Thread.sleep(5);
        } while (System.nanoTime() < limit);
        fail("forecast requests=" + requests.get() + ", window visibility=" + panel.getWindowVisibility()
            + ", attached=" + panel.isAttachedToWindow() + ", first child=" + panel.getChildAt(0));
    }
}
