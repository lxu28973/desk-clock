package com.example.deskclock;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowSystemClock;

import java.time.Duration;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.List;

import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 35)
public class WeatherMotionTest {
    @Test @Config(sdk = 26, qualifiers = "land-night")
    public void everyWeatherSceneRendersAtBothTwilightsAndMidnight() {
        var resources = RuntimeEnvironment.getApplication().getResources();
        var noon = ZonedDateTime.parse("2026-09-25T12:00+08:00");
        var sun = new CelestialDay(noon, 31.23, 121.47).getSun();
        var sunrise = sun.getRise();
        var sunset = sun.getSet();
        var image = Bitmap.createBitmap(240, 120, Bitmap.Config.ARGB_8888);
        var canvas = new Canvas(image);
        for (WeatherIcon icon : WeatherIcon.values()) {
            var scene = new WeatherLandscape(resources, icon, noon, 31.23, 121.47);
            scene.setBounds(0, 0, image.getWidth(), image.getHeight());
            for (var time : new ZonedDateTime[]{sunrise.minusMinutes(45), sunrise.minusMinutes(15),
                    sunrise, sunrise.plusMinutes(15), sunset.minusMinutes(10), sunset,
                    sunset.plusMinutes(25), sunset.plusMinutes(90), noon.plusHours(12)}) {
                image.eraseColor(Color.BLACK);
                scene.seek(time, 0);
                scene.draw(canvas);
                // Check a broad band of sky, so a few stars or a cabin cannot mask a black frame.
                int visible = 0;
                for (int y = 24; y < 48; y++) {
                    for (int x = 0; x < image.getWidth(); x++) {
                        if (Color.blue(image.getPixel(x, y)) > 24) visible++;
                    }
                }
                assertTrue(icon + " " + time + ": " + visible, visible > 24 * image.getWidth() / 2);
            }
        }
    }

    @Test @Config(qualifiers = "port")
    public void changingWeatherDuringSunriseAndSunsetKeepsTheSkyContinuous() {
        var resources = RuntimeEnvironment.getApplication().getResources();
        var noon = ZonedDateTime.parse("2026-09-25T12:00+08:00");
        var sun = new CelestialDay(noon, 31.23, 121.47).getSun();
        var image = Bitmap.createBitmap(120, 240, Bitmap.Config.ARGB_8888);
        var canvas = new Canvas(image);
        var pixels = new int[120 * 48];
        for (var crossing : new ZonedDateTime[]{sun.getRise(), sun.getSet()}) {
            var scene = new WeatherLandscape(resources, WeatherIcon.CLEAR, crossing, 31.23, 121.47);
            scene.setBounds(0, 0, 120, 240);
            long start = android.os.SystemClock.uptimeMillis();
            double previous = 0;
            for (int i = 0; i <= 64; i++) {
                // One minute of sunlight and 250 ms of weather per frame. Change course mid-fade.
                var target = i < 24 ? WeatherIcon.RAIN : i < 32 ? WeatherIcon.SNOW : WeatherIcon.PARTLY_CLOUDY;
                long stamp = crossing.plusMinutes(i - 32).toInstant().toEpochMilli();
                scene.previewTime(target, stamp, start + i * 250L, true);
                image.eraseColor(Color.BLACK);
                scene.draw(canvas);
                image.getPixels(pixels, 0, 120, 0, 36, 120, 48);
                int sum = 0;
                for (int pixel : pixels) sum += Color.red(pixel) + Color.green(pixel) + Color.blue(pixel);
                double light = sum / (3.0 * pixels.length);
                assertTrue(crossing + " frame " + i, light > 12);
                if (i > 0) assertEquals(crossing + " frame " + i, previous, light, 10);
                previous = light;
            }
        }
    }

    @Test @Config(qualifiers = "land")
    public void ridgeBlocksDirectReflectionsProgressivelyAtTheLocalSkyline() {
        var light = new LakeLight(RuntimeEnvironment.getApplication().getResources());
        light.resize(1480, 720);
        // At the same altitude the western valley is clear while the eastern peak hides the disk.
        assertEquals(0f, light.exposed(340, 260, 16), .001f);
        assertEquals(1f, light.exposed(770, 260, 16), .001f);
        float last = 0;
        for (int y = 260; y >= 175; y--) {
            float visible = light.exposed(340, y, 16);
            assertTrue(visible >= last && visible - last < .05f);
            last = visible;
        }
        assertEquals(1f, last, .001f);
    }

    @Test public void brokenCloudsRemainVisibleAtPeakTwilight() {
        var resources = RuntimeEnvironment.getApplication().getResources();
        var sky = new SkyFrame();
        sky.setSunAltitude(1f);
        var image = Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888);
        var canvas = new Canvas(image);
        var area = new RectF(0, 0, 8, 8);
        var lake = new LakeScenery(resources, WeatherIcon.CLEAR, false, (id, sample) -> {
            var art = Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888);
            art.eraseColor(id == R.drawable.lake_dusk ? Color.RED : Color.BLUE);
            return art;
        });
        lake.draw(canvas, area, sky);
        assertEquals(Color.RED, image.getPixel(4, 4));
        lake.change(WeatherIcon.PARTLY_CLOUDY, 0, true);
        int previous = 0;
        for (int t = 0; t <= 8000; t += 250) {
            lake.advance(t);
            lake.draw(canvas, area, sky);
            int blue = Color.blue(image.getPixel(4, 4));
            assertTrue(blue >= previous && blue - previous < 7);
            previous = blue;
        }
        assertTrue(previous > 60 && previous < 128);
    }

    @Test public void focusChangesFreezeWeatherButDoNotDelayTheSky() {
        var noon = ZonedDateTime.parse("2026-09-25T12:00+08:00");
        var scene = new WeatherLandscape(RuntimeEnvironment.getApplication().getResources(),
            WeatherIcon.RAIN, noon, 31.23, 121.47);
        scene.setBounds(0, 0, 720, 1480);
        scene.animate(true);
        scene.update(WeatherIcon.CLEAR, noon, 31.23, 121.47);
        ShadowSystemClock.advanceBy(Duration.ofSeconds(3));
        var drops = positions(scene);
        assertFalse(drops.isEmpty());
        scene.animate(false);
        ShadowSystemClock.advanceBy(Duration.ofMinutes(2));
        var night = noon.plusHours(10);
        scene.update(WeatherIcon.CLEAR, night, 31.23, 121.47);
        assertEquals(R.drawable.lake_shower, scene.coverImage());
        scene.update(WeatherIcon.SNOW, night, 31.23, 121.47);
        scene.animate(true);
        assertEquals(drops, positions(scene));
        assertEquals(R.drawable.lake_shower, scene.coverImage());
        ShadowSystemClock.advanceBy(Duration.ofSeconds(8));
        scene.run();
        assertEquals(R.drawable.lake_winter, scene.coverImage());
        scene.stop();
        scene.update(WeatherIcon.FOG, night, 31.23, 121.47);
        assertEquals(R.drawable.lake_mist, scene.coverImage());
    }

    @Test public void retargetBetweenFramesAndDisableAnimationsDuringTheNextBlend() {
        var lake = new LakeScenery(RuntimeEnvironment.getApplication().getResources(), WeatherIcon.CLEAR);
        lake.change(WeatherIcon.RAIN, 0, true);
        lake.change(WeatherIcon.SNOW, 4000, true);
        assertEquals(.5f, lake.get(WeatherIcon.RAIN), .001f);
        lake.advance(8000);
        assertEquals(.25f, lake.get(WeatherIcon.RAIN), .001f);
        assertEquals(.5f, lake.get(WeatherIcon.SNOW), .001f);
        lake.change(WeatherIcon.SNOW, 8000, false);
        assertEquals(1f, lake.get(WeatherIcon.SNOW), 0f);
        assertEquals(0f, lake.get(WeatherIcon.RAIN), 0f);
    }

    @Test public void failedNightImageRetriesSmallerThenRecoversWithoutDecodingEveryFrame() {
        var attempts = new ArrayList<Integer>();
        var image = Bitmap.createBitmap(240, 120, Bitmap.Config.ARGB_8888);
        var canvas = new Canvas(image);
        var area = new RectF(0, 0, 240, 120);
        var resources = RuntimeEnvironment.getApplication().getResources();
        var lake = new LakeScenery(resources, WeatherIcon.CLOUD, false, (id, sample) -> {
            assertEquals(R.drawable.lake_overcast, (int) id);
            attempts.add(sample);
            if (attempts.size() < 4) return null;
            var art = Bitmap.createBitmap(8, 4, Bitmap.Config.ARGB_8888);
            art.eraseColor(Color.rgb(16, 26, 40));
            return art;
        });
        var sky = new SkyFrame();
        sky.setSunAltitude(-20);
        var light = new LakeLight(resources);
        light.resize(240, 120);
        assertFalse(lake.draw(canvas, area, sky));
        light.drawSilhouette(canvas);
        assertTrue(Color.blue(image.getPixel(120, 30)) > 40);
        assertNotEquals(image.getPixel(120, 55), image.getPixel(120, 92));
        assertFalse(lake.draw(canvas, area, sky));
        assertEquals(List.of(1, 2), attempts);
        ShadowSystemClock.advanceBy(Duration.ofSeconds(11));
        assertTrue(lake.draw(canvas, area, sky));
        assertTrue(lake.draw(canvas, area, sky));
        assertEquals(List.of(1, 2, 1, 2), attempts);
        assertTrue(Color.blue(image.getPixel(120, 30)) > 40);
    }

    // Capture the slanted rain strokes before rasterization, excluding horizontal lake reflections.
    private static List<Float> positions(WeatherLandscape scene) {
        var heights = new ArrayList<Float>();
        scene.run();
        scene.draw(new Canvas(Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888)) {
            @Override public void drawLine(float x, float y, float endX, float endY, Paint paint) {
                if (x < endX && y > endY) heights.add(y);
            }
        });
        return heights;
    }

    private static List<Float> oneFrame(WeatherLandscape scene) {
        var start = positions(scene);
        ShadowSystemClock.advanceBy(Duration.ofMillis(32));
        var end = positions(scene);
        assertEquals(start.size(), end.size());
        for (int i = 0; i < end.size(); i++) end.set(i, end.get(i) - start.get(i));
        return end;
    }

    @Test public void cloudsSlowDownOnlyAfterTheLastDropsHaveFaded() {
        var lake = new LakeScenery(RuntimeEnvironment.getApplication().getResources(), WeatherIcon.RAIN);
        long rain = lake.getFrameDelay();
        lake.change(WeatherIcon.CLOUD, 0L, true);
        lake.advance(4_000L);
        assertEquals(rain, lake.getFrameDelay());
        lake.advance(8_000L);
        long clouds = lake.getFrameDelay();
        assertTrue(clouds > rain);
        lake.change(WeatherIcon.FOG, 9_000L, true);
        assertTrue(lake.getFrameDelay() < clouds);
        lake.advance(17_000L);
        assertTrue(lake.getFrameDelay() < clouds);
        lake.change(WeatherIcon.SNOW, 18_000L, false);
        assertEquals(rain, lake.getFrameDelay());
    }

    @Test public void sunlightUsesBatchesForTheMovingRipples() {
        var scene = new WeatherLandscape(RuntimeEnvironment.getApplication().getResources(),
            WeatherIcon.CLEAR, ZonedDateTime.parse("2026-06-01T12:00+08:00"), 31.23, 121.47);
        scene.setBounds(0, 0, 1480, 720);
        int[] counts = new int[2];
        scene.draw(new Canvas(Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888)) {
            @Override public void drawLines(float[] lines, int offset, int count, Paint paint) {
                assertEquals(0, count % 4);
                assertTrue(offset + count <= lines.length);
                counts[0]++;
                counts[1] += count / 4;
            }
        });
        assertTrue(counts[1] > 250);
        assertTrue(counts[0] * 3 < counts[1]);
    }

    @Test public void rainKeepsTheSameSpeedAfterThirtyDays() {
        var scene = new WeatherLandscape(RuntimeEnvironment.getApplication().getResources(),
            WeatherIcon.RAIN, ZonedDateTime.parse("2026-06-01T12:00+08:00"), 31.23, 121.47);
        scene.setBounds(0, 0, 720, 1480);
        scene.animate(true);
        try {
            var initial = oneFrame(scene);
            ShadowSystemClock.advanceBy(Duration.ofDays(30));
            var later = oneFrame(scene);
            assertEquals(initial.size(), later.size());
            int compared = 0;
            for (int i = 0; i < initial.size(); i++) {
                // A negative displacement means the drop wrapped past the bottom of the view.
                if (initial.get(i) < 0 || later.get(i) < 0) continue;
                assertTrue(initial.get(i) > 0);
                assertEquals(initial.get(i), later.get(i), .001f);
                compared++;
            }
            assertTrue(compared > 0);
        } finally {
            scene.animate(false);
        }
    }
}
