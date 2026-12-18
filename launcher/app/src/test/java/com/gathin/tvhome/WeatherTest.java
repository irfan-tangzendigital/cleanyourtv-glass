package com.gathin.tvhome;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/** Open-Meteo JSON walk and WMO weather_code labels/icons. */
public class WeatherTest {

    private static final String SAMPLE = "{"
            + "\"current\":{\"time\":\"2026-12-08T13:00\",\"interval\":900,"
            + "\"temperature_2m\":28.4,\"weather_code\":80,"
            + "\"wind_speed_10m\":12.4,\"relative_humidity_2m\":74,\"is_day\":1},"
            + "\"hourly\":{\"time\":[\"2026-12-08T13:00\",\"2026-12-08T14:00\","
            + "\"2026-12-08T15:00\",\"2026-12-08T16:00\",\"2026-12-08T17:00\",\"2026-12-08T18:00\"],"
            + "\"temperature_2m\":[28.4,29.1,29.6,28.8,27.2,26.1],"
            + "\"weather_code\":[80,80,2,2,3,3],"
            + "\"visibility\":[10000,9800,12000,14000,9000,8000]},"
            + "\"daily\":{\"time\":[\"2026-12-08\"],"
            + "\"temperature_2m_max\":[31.2],\"temperature_2m_min\":[24.1]}}";

    private static final String AQ = "{\"current\":{\"time\":\"2026-12-08T13:00\",\"us_aqi\":42}}";

    @Test
    public void urlMatchesOpenMeteoSingapore() {
        assertEquals("https://api.open-meteo.com/v1/forecast?latitude=1.29&longitude=103.85"
                        + "&current=temperature_2m,apparent_temperature,weather_code,wind_speed_10m,relative_humidity_2m,is_day,uv_index"
                        + "&hourly=temperature_2m,weather_code,visibility&forecast_hours=6"
                        + "&daily=temperature_2m_max,temperature_2m_min,uv_index_max&timezone=Asia/Singapore",
                Weather.url(1.29, 103.85, "Asia/Singapore"));
        assertEquals("https://air-quality-api.open-meteo.com/v1/air-quality?latitude=1.29&longitude=103.85&current=us_aqi",
                Weather.aqUrl(1.29, 103.85));
    }

    @Test
    public void parseReadsTempCodeWindHumidityHoursAndTodaysHighLow() {
        Weather.Snapshot s = Weather.parse(SAMPLE, 1_000L).withAqi(Weather.parseAqi(AQ));
        assertEquals(28, s.tempC);
        assertEquals(80, s.code);
        assertEquals(31, s.highC);
        assertEquals(24, s.lowC);
        assertEquals(1_000L, s.fetchedAt);
        assertEquals(Integer.valueOf(12), s.windKmh);
        assertEquals(Integer.valueOf(74), s.humidityPct);
        assertEquals(Integer.valueOf(10), s.visibilityKm);
        assertEquals(Integer.valueOf(42), s.usAqi);
        assertTrue(s.day);
        assertEquals("13:00", s.observedAt);
        assertEquals("Showers · 13:00", Weather.conditionLine(s));
        assertEquals(5, s.hours.length);
        assertEquals("14", s.hours[0].label);
        assertEquals(29, s.hours[0].tempC);
        assertEquals(80, s.hours[0].code);
        assertEquals("18", s.hours[4].label);
        assertEquals(R.drawable.ic_wx_rain, Weather.iconRes(s.code, s.day));
    }

    @Test
    public void parseNightIsDayMapsClearToMoonAndMissingAqStaysNull() {
        String night = SAMPLE.replace("\"is_day\":1", "\"is_day\":0")
                .replace("\"weather_code\":80", "\"weather_code\":0");
        Weather.Snapshot s = Weather.parse(night, 2_000L);
        assertFalse(s.day);
        assertEquals("moon", Weather.icon(s.code, s.day));
        assertEquals(R.drawable.ic_wx_moon, Weather.iconRes(s.code, s.day));
        assertNull(s.usAqi);
        assertEquals("Clear · 13:00", Weather.conditionLine(s));
    }

    @Test
    public void parseReadsCurrentUvIndexAndAqiLine() {
        String withUv = SAMPLE.replace("\"is_day\":1", "\"is_day\":1,\"uv_index\":6.4")
                .replace("\"temperature_2m_min\":[24.1]",
                        "\"temperature_2m_min\":[24.1],\"uv_index_max\":[9]");
        Weather.Snapshot s = Weather.parse(withUv, 1_000L).withAqi(Weather.parseAqi(AQ));
        assertEquals(Integer.valueOf(6), s.uvIndex);
        assertEquals(Integer.valueOf(42), s.usAqi);
        assertEquals("UV 6 · AQI 42", Weather.uvAqiLine(s));
    }

    @Test
    public void parseFallsBackToDailyUvAndOmitsMissingReadings() {
        String dailyOnly = SAMPLE.replace("\"temperature_2m_min\":[24.1]",
                "\"temperature_2m_min\":[24.1],\"uv_index_max\":[3]");
        Weather.Snapshot uvOnly = Weather.parse(dailyOnly, 1_000L);
        assertEquals(Integer.valueOf(3), uvOnly.uvIndex);
        assertNull(uvOnly.usAqi);
        assertEquals("UV 3", Weather.uvAqiLine(uvOnly));

        Weather.Snapshot aqiOnly = Weather.parse(SAMPLE, 1_000L).withAqi(12);
        assertNull(aqiOnly.uvIndex);
        assertEquals("AQI 12", Weather.uvAqiLine(aqiOnly));

        Weather.Snapshot neither = Weather.parse(SAMPLE, 1_000L);
        assertNull(neither.uvIndex);
        assertNull(neither.usAqi);
        assertEquals("", Weather.uvAqiLine(neither));
        assertEquals("", Weather.uvAqiLine(null));
        assertNull(Weather.parseAqi("{\"current\":{}}"));
    }

    @Test
    public void parseRejectsJunk() {
        assertNull(Weather.parse(null, 0));
        assertNull(Weather.parse("{}", 0));
        assertNull(Weather.parse("not json", 0));
        assertNull(Weather.parseAqi(null));
        assertNull(Weather.parseAqi("{}"));
    }

    @Test
    public void wmoMapsToLabelAndIcon() {
        assertEquals("Clear", Weather.label(0));
        assertEquals("sun", Weather.icon(0));
        assertEquals("moon", Weather.icon(0, false));
        assertEquals("sun", Weather.icon(1, true));
        assertEquals("Mostly clear", Weather.label(1));
        assertEquals("Partly cloudy", Weather.label(2));
        assertEquals("cloud", Weather.icon(3));
        assertEquals("Fog", Weather.label(45));
        assertEquals("fog", Weather.icon(48));
        assertEquals("Light rain", Weather.label(61));
        assertEquals("rain", Weather.icon(63));
        assertEquals("Heavy snow", Weather.label(75));
        assertEquals("snow", Weather.icon(85));
        assertEquals("Thunderstorm", Weather.label(99));
        assertEquals("storm", Weather.icon(95));
        assertEquals("Cloudy", Weather.label(42));
        int[] codes = {0, 1, 2, 3, 45, 48, 51, 61, 63, 71, 75, 80, 85, 95, 99};
        for (int code : codes) {
            assertTrue("glyph for " + code, Weather.hasGlyph(Weather.icon(code, true)));
            assertTrue("night glyph for " + code, Weather.hasGlyph(Weather.icon(code, false)));
        }
    }

    @Test
    public void cacheIsFreshUnderThreeHours() {
        Weather.Snapshot s = new Weather.Snapshot(28, 0, 31, 24, 1_000L);
        assertTrue(Weather.fresh(s, 1_000L + Weather.CACHE_MS));
        assertFalse(Weather.fresh(s, 1_000L + Weather.CACHE_MS + 1));
        assertFalse(Weather.fresh(null, 1_000L));
        assertTrue(Weather.stale(s, 1_000L + Weather.CACHE_MS + 1));
        assertFalse(Weather.stale(s, 1_000L));
        assertTrue(Weather.stale(null, 1_000L));
    }

    @Test
    public void retryDelayBacksOffThenCaps() {
        assertEquals(Weather.REFRESH_MS, Weather.retryDelayMs(0));
        assertEquals(2_000L, Weather.retryDelayMs(1));
        assertEquals(8_000L, Weather.retryDelayMs(2));
        assertEquals(30_000L, Weather.retryDelayMs(3));
        assertEquals(30_000L, Weather.retryDelayMs(9));
    }
}
