package com.gathin.tvhome;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import android.view.View;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;

/**
 * Open-Meteo now + hourly + air quality. Fetches on a background thread with HttpURLConnection,
 * only while Home is visible, every 30 minutes. Offline: last cache under 3 hours, else hidden.
 */
final class WeatherWidget implements HomeWidget {

    private static final Executor IO = Executors.newSingleThreadExecutor();
    private static final int TIMEOUT_MS = 8_000;
    private static final int MAX_BODY = 96_000;

    private final Context context;
    private final Widgets widgets;
    private final View card;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final double latitude, longitude;
    private final String timezone;
    private final String place;
    private boolean homeVisible;
    private boolean fetching;
    private boolean mediaPlaying;
    private boolean hasData;
    private final Runnable tick = this::refresh;

    WeatherWidget(Context context, Widgets widgets, double latitude, double longitude, String timezone, String place) {
        this.context = context.getApplicationContext();
        this.widgets = widgets;
        this.latitude = latitude;
        this.longitude = longitude;
        this.timezone = timezone;
        this.place = place;
        View inflated;
        try {
            inflated = WeatherCard.inflate(context, null, true);
        } catch (RuntimeException e) {
            inflated = WeatherCard.goneStub(context);
        }
        card = inflated;
        apply(card, cached());
    }

    @Override
    public String id() {
        return "weather";
    }

    @Override
    public View view() {
        return card;
    }

    @Override
    public long refreshMs() {
        return Weather.REFRESH_MS;
    }

    @Override
    public void setHomeVisible(boolean visible) {
        homeVisible = visible;
        handler.removeCallbacks(tick);
        if (visible) {
            refresh();
            handler.postDelayed(tick, Weather.REFRESH_MS);
        }
    }

    @Override
    public void setMediaPlaying(boolean playing) {
        mediaPlaying = playing;
        showIfAny();
    }

    private void refresh() {
        if (!homeVisible || fetching) return;
        fetching = true;
        IO.execute(() -> {
            Weather.Snapshot snap;
            try {
                snap = fetch();
            } catch (RuntimeException e) {
                snap = null;
            }
            Weather.Snapshot shown = snap;
            handler.post(() -> {
                fetching = false;
                apply(card, shown != null ? shown : cached());
                if (homeVisible) {
                    handler.removeCallbacks(tick);
                    handler.postDelayed(tick, Weather.REFRESH_MS);
                }
            });
        });
    }

    private Weather.Snapshot fetch() {
        try {
            String forecast = get(Weather.url(latitude, longitude, timezone));
            String aq = get(Weather.aqUrl(latitude, longitude));
            long now = System.currentTimeMillis();
            Weather.Snapshot snap = Weather.parse(forecast, now);
            if (snap == null) return null;
            snap = snap.withAqi(Weather.parseAqi(aq));
            SharedPreferences.Editor edit = context.getSharedPreferences(Weather.PREFS, Context.MODE_PRIVATE).edit()
                    .putString(Weather.KEY_JSON, forecast)
                    .putLong(Weather.KEY_AT, now);
            if (aq != null) edit.putString(Weather.KEY_AQ, aq);
            edit.apply();
            return snap;
        } catch (RuntimeException e) {
            return null;
        }
    }

    private static String get(String url) {
        HttpURLConnection c = null;
        try {
            c = (HttpURLConnection) URI.create(url).toURL().openConnection();
            c.setConnectTimeout(TIMEOUT_MS);
            c.setReadTimeout(TIMEOUT_MS);
            c.setUseCaches(false);
            try (InputStream in = c.getInputStream()) {
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                byte[] buf = new byte[2048];
                int n, total = 0;
                while ((n = in.read(buf)) != -1) {
                    total += n;
                    if (total > MAX_BODY) return null;
                    out.write(buf, 0, n);
                }
                return new String(out.toByteArray(), StandardCharsets.UTF_8);
            }
        } catch (Exception e) {
            return null;
        } finally {
            if (c != null) c.disconnect();
        }
    }

    Weather.Snapshot cached() {
        try {
            return Widgets.cachedWeather(context);
        } catch (RuntimeException e) {
            return null;
        }
    }

    private void apply(View target, Weather.Snapshot snap) {
        try {
            WeatherCard.bind(target, snap, place, true);
            hasData = target.getVisibility() == View.VISIBLE;
        } catch (RuntimeException e) {
            hasData = false;
        }
        showIfAny();
        if (widgets != null) widgets.applySlot();
    }

    private void showIfAny() {
        card.setVisibility(hasData && !mediaPlaying ? View.VISIBLE : View.GONE);
    }
}
