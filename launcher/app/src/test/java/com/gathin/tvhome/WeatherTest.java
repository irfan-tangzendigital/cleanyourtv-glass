package com.gathin.tvhome;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/** Open-Meteo JSON walk and WMO weather_code labels/icons. */
public class WeatherTest {

    private static final String SAMPLE = "{"
            + "\"current\":{\"time\":\"2026-12-08T04:00\",\"interval\":900,"
            + "\"temperature_2m\":28.4,\"weather_code\":2},"
            + "\"daily\":{\"time\":[\"2026-12-08\"],"
            + "\"temperature_2m_max\":[31.2],\"temperature_2m_min\":[24.1]}}";

    @Test
    public void urlMatchesOpenMeteoSingapore() {
        assertEquals("https://api.open-meteo.com/v1/forecast?latitude=1.29&longitude=103.85"
                        + "&current=temperature_2m,weather_code"
                        + "&daily=temperature_2m_max,temperature_2m_min&timezone=Asia/Singapore",
                Weather.url(1.29, 103.85, "Asia/Singapore"));
    }

    @Test
    public void parseReadsTempCodeAndTodaysHighLow() {
        Weather.Snapshot s = Weather.parse(SAMPLE, 1_000L);
        assertEquals(28, s.tempC);
        assertEquals(2, s.code);
        assertEquals(31, s.highC);
        assertEquals(24, s.lowC);
        assertEquals(1_000L, s.fetchedAt);
        assertEquals("28°  Partly cloudy  31°/24°", Weather.line(s));
    }

    @Test
    public void parseRejectsJunk() {
        assertNull(Weather.parse(null, 0));
        assertNull(Weather.parse("{}", 0));
        assertNull(Weather.parse("not json", 0));
    }

    @Test
    public void wmoMapsToLabelAndIcon() {
        assertEquals("Clear", Weather.label(0));
        assertEquals("sun", Weather.icon(0));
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
            assertTrue("glyph for " + code, Weather.hasGlyph(Weather.icon(code)));
        }
    }

    @Test
    public void cacheIsFreshUnderThreeHours() {
        Weather.Snapshot s = new Weather.Snapshot(28, 0, 31, 24, 1_000L);
        assertTrue(Weather.fresh(s, 1_000L + Weather.CACHE_MS));
        assertFalse(Weather.fresh(s, 1_000L + Weather.CACHE_MS + 1));
        assertFalse(Weather.fresh(null, 1_000L));
    }
}
