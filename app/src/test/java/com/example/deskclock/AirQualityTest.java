package com.example.deskclock;

import android.content.Context;

import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

import java.time.LocalDateTime;
import java.time.ZoneId;

import kotlin.Unit;

import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28, qualifiers = "zh-rCN")
public class AirQualityTest {
    private final ZoneId shanghai = ZoneId.of("Asia/Shanghai");
    private final LocalDateTime observed = LocalDateTime.now(shanghai).withNano(0).minusMinutes(10);

    // The monitoring feed returns local timestamps and numeric fields encoded as strings.
    private String station(String name, double longitude, String aqi, LocalDateTime time) {
        return "{\"PositionName\":\"" + name + "\",\"Latitude\":\"31.2382\",\"Longitude\":\""
            + longitude + "\",\"TimePoint\":\"" + time + "\",\"AQI\":\"" + aqi + "\"}";
    }

    @Test public void nearestStationMustHaveRecentValidDataWithinRange() {
        String feed = "[" + station("普陀", 121.401, "60", observed) + ","
            + station("缺测", 121.47, "NA", observed) + ","
            + station("过期", 121.47, "80", observed.minusHours(2)) + ","
            + station("更远", 121.33, "70", observed) + "]";
        var sample = Stations.INSTANCE.nearestAir(feed, 31.23, 121.47);
        assertNotNull(sample);
        assertEquals("普陀", sample.getFirst().getStation());
        assertEquals(60, sample.getFirst().getAqi());
        assertEquals(observed.atZone(shanghai).toInstant().toEpochMilli(), sample.getSecond().longValue());
        assertNull(Stations.INSTANCE.nearestAir(feed, 31.23, 122.05));
    }

    @Test public void modelFallbackClearsTheOldStationAndLabelsTheStandard() throws Exception {
        Context app = RuntimeEnvironment.getApplication();
        var air = new AirQuality(app, () -> Unit.INSTANCE);
        try {
            var editor = app.getSharedPreferences("air_quality", 0).edit()
                .putString("place", "latitude=31.23&longitude=121.47")
                .putLong("observed", System.currentTimeMillis());
            air.save(editor, new AirQuality.Reading(60, "普陀", 6.6f));
            editor.apply();
            assertTrue(air.current(31.23, 121.47).getDetails().contains("国标 AQI 60"));
            air.save(editor, air.parse(new JSONObject("{\"us_aqi\":72}")));
            editor.apply();
            String details = air.current(31.23, 121.47).getDetails();
            assertTrue(details.contains("美标 AQI 72"));
            assertFalse(details.contains("普陀"));
            assertFalse(air.current(31.24, 121.47).getDetails().contains("72"));
        } finally {
            air.close();
        }
    }
}
