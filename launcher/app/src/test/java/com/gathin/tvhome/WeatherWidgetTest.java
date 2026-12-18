package com.gathin.tvhome;

import android.content.Context;
import android.view.View;
import android.widget.TextView;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.LooperMode;
import org.robolectric.shadows.ShadowLooper;

import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

/** Last-known weather cache plus retry after an initial Open-Meteo miss. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 30)
@LooperMode(LooperMode.Mode.PAUSED)
public class WeatherWidgetTest {

    private static final String JSON = "{"
            + "\"current\":{\"time\":\"2026-12-18T09:00\",\"interval\":900,"
            + "\"temperature_2m\":31,\"apparent_temperature\":34,\"weather_code\":51,"
            + "\"wind_speed_10m\":12,\"relative_humidity_2m\":68,\"is_day\":1,\"uv_index\":6},"
            + "\"hourly\":{\"time\":[\"2026-12-18T09:00\"],\"temperature_2m\":[31],"
            + "\"weather_code\":[51],\"visibility\":[10000]},"
            + "\"daily\":{\"time\":[\"2026-12-18\"],"
            + "\"temperature_2m_max\":[34],\"temperature_2m_min\":[28],\"uv_index_max\":[6]}}";
    private static final String FRESH = "{"
            + "\"current\":{\"time\":\"2026-12-18T10:00\",\"interval\":900,"
            + "\"temperature_2m\":29,\"apparent_temperature\":32,\"weather_code\":0,"
            + "\"wind_speed_10m\":8,\"relative_humidity_2m\":60,\"is_day\":1,\"uv_index\":4},"
            + "\"hourly\":{\"time\":[\"2026-12-18T10:00\"],\"temperature_2m\":[29],"
            + "\"weather_code\":[0],\"visibility\":[10000]},"
            + "\"daily\":{\"time\":[\"2026-12-18\"],"
            + "\"temperature_2m_max\":[33],\"temperature_2m_min\":[27],\"uv_index_max\":[4]}}";
    private static final String AQ = "{\"current\":{\"time\":\"2026-12-18T09:00\",\"us_aqi\":42}}";

    @Before
    public void setUp() {
        WeatherWidget.io = Runnable::run;
        WeatherWidget.urlGet = url -> null;
        prefs().edit().clear().commit();
    }

    @After
    public void tearDown() {
        WeatherWidget.resetForTests();
        prefs().edit().clear().commit();
    }

    @Test
    public void lastKnownSurvivesStaleCache() {
        long old = System.currentTimeMillis() - Weather.CACHE_MS - 60_000L;
        Weather.save(ctx(), JSON, AQ, old, "Singapore");
        Weather.Snapshot snap = Weather.lastKnown(ctx());
        assertNotNull(snap);
        assertEquals(31, snap.tempC);
        assertEquals(Integer.valueOf(42), snap.usAqi);
        assertTrue(Weather.stale(snap, System.currentTimeMillis()));
        assertEquals("Singapore", Weather.lastPlace(ctx(), "fallback"));
        assertEquals(snap.tempC, Weather.lastKnown(ctx()).tempC);
    }

    @Test
    public void cachedWeatherReturnsLastKnownEvenWhenStale() {
        long old = System.currentTimeMillis() - Weather.CACHE_MS - 1;
        Weather.save(ctx(), JSON, AQ, old, "Singapore");
        Weather.Snapshot snap = Widgets.cachedWeather(ctx());
        assertNotNull(snap);
        assertEquals(31, snap.tempC);
    }

    @Test
    public void failedFetchKeepsLastKnownThenRetryUpdates() {
        long old = System.currentTimeMillis() - Weather.CACHE_MS - 60_000L;
        Weather.save(ctx(), JSON, AQ, old, "Singapore");
        AtomicInteger calls = new AtomicInteger();
        WeatherWidget.urlGet = url -> {
            int n = calls.getAndIncrement();
            if (n < 2) return null;
            if (url.contains("air-quality")) return AQ;
            return FRESH;
        };
        WeatherWidget w = new WeatherWidget(ctx(), null, 1.29, 103.85, "Asia/Singapore", "Singapore");
        assertTemp(w.view(), "31°");
        w.setHomeVisible(true);
        shadowOf(ctx().getMainLooper()).idle();
        assertTemp(w.view(), "31°");
        assertTrue("first attempt must hit Open-Meteo", calls.get() >= 2);
        ShadowLooper.idleMainLooper(Weather.retryDelayMs(1) + 50);
        shadowOf(ctx().getMainLooper()).idle();
        assertTemp(w.view(), "29°");
        Weather.Snapshot snap = Weather.lastKnown(ctx());
        assertNotNull(snap);
        assertEquals(29, snap.tempC);
        assertTrue(Weather.fresh(snap, System.currentTimeMillis()));
        w.setHomeVisible(false);
    }

    @Test
    public void emptyCacheStaysBlankUntilFetchSucceeds() {
        AtomicInteger calls = new AtomicInteger();
        WeatherWidget.urlGet = url -> {
            int n = calls.getAndIncrement();
            if (n < 2) return null;
            if (url.contains("air-quality")) return AQ;
            return FRESH;
        };
        WeatherWidget w = new WeatherWidget(ctx(), null, 1.29, 103.85, "Asia/Singapore", "Singapore");
        TextView temp = w.view().findViewById(R.id.wxTemp);
        assertTrue(temp == null || !String.valueOf(temp.getText()).contains("31"));
        w.setHomeVisible(true);
        shadowOf(ctx().getMainLooper()).idle();
        ShadowLooper.idleMainLooper(Weather.retryDelayMs(1) + 50);
        shadowOf(ctx().getMainLooper()).idle();
        assertTemp(w.view(), "29°");
        w.setHomeVisible(false);
    }

    @Test
    public void hudChipShowsLastKnownInsteadOfDash() {
        long old = System.currentTimeMillis() - Weather.CACHE_MS - 60_000L;
        Weather.save(ctx(), JSON, AQ, old, "Singapore");
        View card = WeatherCard.inflate(ctx(), null, true);
        AlfieHome.bindWeather(card, ctx());
        TextView temp = card.findViewById(R.id.wxTemp);
        TextView place = card.findViewById(R.id.wxPlace);
        assertNotNull(temp);
        assertTrue(String.valueOf(temp.getText()).contains("31"));
        assertTrue(String.valueOf(place.getText()).contains("Singapore"));
        assertTrue(!String.valueOf(temp.getText()).contains("—"));
    }

    private static void assertTemp(View card, String want) {
        TextView temp = card.findViewById(R.id.wxTemp);
        assertNotNull(temp);
        String got = String.valueOf(temp.getText());
        assertTrue("temp=" + got, got.contains(want.replace("°", "")) || got.contains(want));
    }

    private static Context ctx() {
        return RuntimeEnvironment.getApplication();
    }

    private static android.content.SharedPreferences prefs() {
        return ctx().getSharedPreferences(Weather.PREFS, 0);
    }
}
