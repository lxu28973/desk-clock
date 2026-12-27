package com.example.deskclock;

import android.content.Context;
import android.graphics.Color;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.widget.TextView;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;

import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28, qualifiers = "zh-rCN-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class WeatherBarTest {
    private final Context app = RuntimeEnvironment.getApplication();
    private final TextView label = new TextView(app);
    private final WeatherBar bar = new WeatherBar(label);
    private final int muted = app.getColor(R.color.secondary);
    private final int white = app.getColor(R.color.time);

    private ConditionsText weather(String observation) {
        String apparent = app.getString(R.string.feels_like, -7);
        String headline = app.getString(R.string.short_cached, "-2°C  " + apparent);
        return new ConditionsText(headline, observation, WeatherIcon.CLEAR, apparent,
            app.getString(R.string.weather_wind, 3.5), app.getString(R.string.short_uv, 0.0), false, null);
    }

    private ConditionsText air(String text) {
        return new ConditionsText(text, text, null, null, null, null, false, null);
    }

    private int colorAt(String part) {
        Spanned text = (Spanned) label.getText();
        int index = text.toString().indexOf(part);
        assertTrue("Missing " + part + " in " + text, index >= 0);
        var spans = text.getSpans(index, index + 1, ForegroundColorSpan.class);
        return spans.length == 0 ? muted : spans[spans.length - 1].getForegroundColor();
    }

    @Test public void sameReadingsReuseTextUntilDaylightWidthOrStatusChanges() {
        var air = air("AQI 58");
        label.layout(0, 0, 1200, 120);
        bar.show(weather("09:00"), air, true, true, false);
        CharSequence day = label.getText();
        assertFalse(day.toString().contains("\n"));
        bar.show(weather("09:15"), air, true, true, false);
        assertSame(day, label.getText());
        bar.show(weather("09:15"), air, false, true, false);
        assertNotSame(day, label.getText());
        label.layout(0, 0, 140, 120);
        bar.show(weather("09:15"), air, false, true, false);
        assertTrue(label.getText().toString().contains("\n"));
        bar.message(R.string.locating_satellite);
        assertEquals(app.getString(R.string.locating_satellite), label.getText().toString());
        bar.show(weather("09:15"), air, false, true, false);
        assertTrue(label.getText().toString().contains("AQI 58"));
        bar.show(weather("09:15"), air("AQI 61"), false, true, false);
        assertTrue(label.getText().toString().contains("AQI 61"));
    }

    @Test public void readingsKeepTheirColorsWithAndWithoutIcons() {
        checkColors("缓存");
    }

    @Test @Config(sdk = 35, qualifiers = "en-rUS-mdpi")
    public void englishLabelsKeepTheirColorsWithAndWithoutIcons() {
        checkColors("cached");
    }

    private void checkColors(String cached) {
        var data = weather("09:15");
        var air = air(app.getString(R.string.short_cached, "US AQI 58"));
        for (int width : new int[]{1200, 90}) {
            label.layout(0, 0, width, 120);
            bar.show(data, air, true, true, false);
            Spanned text = (Spanned) label.getText();
            assertEquals(width == 1200 ? 3 : 0, text.getSpans(0, text.length(), MetricIconSpan.class).length);
            int warm = colorAt("3.5");
            assertTrue(Color.red(muted) < Color.red(warm) && Color.red(warm) < Color.red(white));
            assertEquals(warm, colorAt(".5"));
            assertEquals(warm, colorAt("0.0"));
            assertEquals(warm, colorAt("58"));
            for (String token : new String[]{"m/s", "UV", "AQI", cached}) assertEquals(muted, colorAt(token));
            assertEquals(white, colorAt("-2°C"));
            assertEquals(app.getColor(R.color.accent), colorAt("-7°C"));
            bar.show(data, air, true, true, true);
            assertEquals(muted, colorAt("58"));
        }
        bar.show(data, air(app.getString(R.string.air_unavailable)), true, true, false);
        assertEquals(muted, colorAt(app.getString(R.string.air_unavailable)));
    }
}
