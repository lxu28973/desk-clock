package com.example.deskclock;

import android.content.Context;
import android.content.SharedPreferences;

import org.junit.After;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

import java.util.ArrayList;
import java.util.List;

import kotlin.Unit;

import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28, qualifiers = "zh-rCN")
public class WeatherTest {
    private static final String PLACE = "latitude=31.23&longitude=121.47";
    private final Context context = RuntimeEnvironment.getApplication();
    private final SharedPreferences cache = context.getSharedPreferences("weather", Context.MODE_PRIVATE);
    private final long now = System.currentTimeMillis() / 1000;
    private final List<String> requests = new ArrayList<>();
    private String station = "[]";
    private String forecast = "";
    private final Weather weather = new Weather(context, url -> {
        requests.add(url.toString());
        return url.toString().equals(Stations.METAR_URL) ? station : forecast;
    }, () -> Unit.INSTANCE);

    @After public void close() {
        weather.close();
    }

    private String model(String apparent) {
        return model(0, "2", apparent);
    }

    private String model(int ageMinutes, String code, String apparent) {
        return "{\"current\":{\"time\":" + (now - ageMinutes * 60) + ",\"temperature_2m\":12.2,\"weather_code\":" + code + ","
            + "\"wind_speed_10m\":18,\"uv_index\":1.5,\"apparent_temperature\":" + apparent + "}}";
    }

    private ConditionsText readAndCache() {
        weather.cache(PLACE, weather.readCurrent(PLACE, 31.23, 121.47));
        return weather.current(31.23, 121.47);
    }

    @Test public void modelUsesOneForecastRequestAndKeepsNegativeValues() {
        forecast = model("-2.8");
        ConditionsText text = readAndCache();
        assertEquals(2, requests.size()); // One station request and one forecast request.
        assertTrue(requests.get(1).contains("temperature_2m,apparent_temperature"));
        assertTrue(text.getHeadline().contains("12°C"));
        assertEquals(WeatherIcon.PARTLY_CLOUDY, text.getIcon());
        assertTrue(text.getHeadline().contains("体感\u00a0-3°C"));
        assertTrue(text.getMetrics().get(0).contains("5.0"));
        assertTrue(text.getDetails().contains("Open-Meteo"));
    }

    @Test public void symbolsMatchReportedWeatherIncludingCachedReadings() {
        forecast = model("0");
        readAndCache();
        int[] codes = {0, 1, 3, 45, 67, 80, 85, 99, 999, -1};
        WeatherIcon[] icons = {WeatherIcon.CLEAR, WeatherIcon.PARTLY_CLOUDY, WeatherIcon.CLOUD,
            WeatherIcon.FOG, WeatherIcon.RAIN, WeatherIcon.RAIN, WeatherIcon.SNOW, WeatherIcon.STORM,
            null, null};
        for (int i = 0; i < codes.length; i++) {
            cache.edit().putInt("code", codes[i]).putLong("observed", (now - 3600) * 1000).apply();
            ConditionsText text = weather.current(31.23, 121.47);
            assertEquals("code " + codes[i], icons[i], text.getIcon());
            assertTrue(text.getHeadline().contains("缓存"));
        }
    }

    @Test public void stationOverridesOnlyAirTemperatureAndWind() {
        station = "[{\"icaoId\":\"ZSSS\",\"obsTime\":" + (now - 600) + ",\"temp\":15,\"wspd\":6}]";
        forecast = model("0");
        ConditionsText text = readAndCache();
        assertTrue(text.getHeadline().contains("15°C"));
        assertTrue(text.getHeadline().contains("体感\u00a00°C"));
        assertTrue(text.getMetrics().get(0).contains("3.1"));
        assertTrue(text.getDetails().indexOf("体感") > text.getDetails().indexOf("Open-Meteo"));
        assertEquals((now - 600) * 1000, cache.getLong("observed", 0));
        assertEquals(now * 1000, cache.getLong("model_time", 0));
    }

    @Test public void unavailableModelKeepsStationButClearsPriorEstimate() {
        station = "[{\"icaoId\":\"ZSSS\",\"obsTime\":" + now + ",\"temp\":21,\"wspd\":8}]";
        forecast = model("25");
        readAndCache();
        forecast = "invalid";
        ConditionsText text = readAndCache();
        assertTrue(text.getHeadline().contains("21°C"));
        assertNull(text.getIcon());
        assertEquals(WeatherIcon.PARTLY_CLOUDY, text.getCurrentSky());
        assertFalse(text.getHeadline().contains("体感"));
        assertFalse(text.getDetails().contains("25°C"));
        assertFalse(text.getDetails().contains("NaN"));
    }

    @Test public void incompleteReportsKeepOnlyTheSkyAcrossRestartsAndExpireOnTheOriginalClock() {
        // An existing mixed station/model record with no separate sky keys.
        long receipt = (now - 20 * 60) * 1000;
        cache.edit().putString("place", PLACE).putFloat("station_km", 4f)
            .putLong("observed", now * 1000).putLong("fetched", receipt).putInt("code", 61).apply();
        for (String code : new String[]{"null", "999"}) {
            forecast = model(0, code, "18");
            var text = readAndCache();
            assertEquals(WeatherIcon.RAIN, text.getCurrentSky());
            assertNull(text.getIcon());
            assertFalse(text.getHeadline().contains("雨"));
            assertEquals(receipt, cache.getLong("sky_time", 0));
        }

        var reopened = new Weather(context, url -> "{}", () -> Unit.INSTANCE);
        try {
            assertEquals(WeatherIcon.RAIN, reopened.current(31.23, 121.47).getCurrentSky());
            cache.edit().putLong("sky_time", (now - 31 * 60) * 1000).apply();
            assertNull(reopened.current(31.23, 121.47).getCurrentSky());
        } finally {
            reopened.close();
        }
        assertNull(readAndCache().getCurrentSky());
    }

    @Test public void olderWeatherCannotReverseTheSkyAndARevisionAtTheSameTimeCanReplaceIt() {
        forecast = model(5, "73", "-4");
        assertEquals(WeatherIcon.SNOW, readAndCache().getCurrentSky());
        forecast = model(20, "0", "12");
        var older = readAndCache();
        assertEquals(WeatherIcon.CLEAR, older.getIcon());
        assertEquals(WeatherIcon.SNOW, older.getCurrentSky());
        forecast = model(5, "3", "2");
        assertEquals(WeatherIcon.CLOUD, readAndCache().getCurrentSky());
        forecast = model(0, "61", "4");
        assertEquals(WeatherIcon.RAIN, readAndCache().getCurrentSky());
    }

    @Test public void retainedSkyIsClearedWhenAReportForAnotherPlaceArrives() {
        forecast = model("16");
        readAndCache();
        forecast = model(0, "null", "15");
        assertEquals(WeatherIcon.PARTLY_CLOUDY, readAndCache().getCurrentSky());
        String other = "latitude=39.90&longitude=116.40";
        weather.cache(other, weather.readCurrent(other, 39.90, 116.40));
        assertNull(weather.current(39.90, 116.40).getCurrentSky());
        assertNull(readAndCache().getCurrentSky());
    }

    @Test public void legacyCacheRefreshesOnceAndMissingValuesStayHidden() {
        cache.edit().putString("place", PLACE).putFloat("temperature", 9).apply();
        assertTrue(weather.needsRefresh(cache));
        assertFalse(weather.current(31.23, 121.47).getHeadline().contains("体感"));
        forecast = model("null");
        assertFalse(readAndCache().getHeadline().contains("体感"));
        assertFalse(weather.needsRefresh(cache));
    }

    @Test public void staleEstimateIsLabelledAndRestrictedToItsLocation() {
        forecast = model("17.2");
        readAndCache();
        cache.edit().putLong("observed", (now - 3600) * 1000).apply();
        String headline = weather.current(31.23, 121.47).getHeadline();
        assertTrue(headline.contains("17°C"));
        assertTrue(headline.contains("缓存"));
        assertFalse(weather.current(39.90, 116.40).getHeadline().contains("17°C"));
    }

    @Test public void missingSkyTimeUsesReceiptOnlyForArtworkAndExpiresEvenWithFreshStation() {
        cache.edit().putString("place", PLACE).putFloat("station_km", 4f)
            .putLong("observed", now * 1000).putInt("code", 3).putLong("model_time", 0L)
            .putLong("fetched", (now - 600) * 1000).apply();
        assertEquals(WeatherIcon.CLOUD, weather.current(31.23, 121.47).getCurrentSky());
        assertNull(weather.current(39.90, 116.40).getCurrentSky());
        cache.edit().putLong("fetched", (now - 1860) * 1000).apply();
        assertNull(weather.current(31.23, 121.47).getCurrentSky());
        cache.edit().putLong("fetched", now * 1000).putLong("model_time", (now - 1860) * 1000).apply();
        assertNull(weather.current(31.23, 121.47).getCurrentSky());
    }
}
