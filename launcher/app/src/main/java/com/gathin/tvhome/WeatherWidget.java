package com.gathin.tvhome;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.Network;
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
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Open-Meteo now + hourly + air quality. Fetches on a background thread with HttpURLConnection,
 * only while Home is visible. Last successful reading is kept in SharedPreferences so a cold boot
 * or a miss shows that instead of a blank pill; retries with backoff and again when the network
 * comes up.
 */
final class WeatherWidget implements HomeWidget {

    interface UrlGet {
        String get(String url);
    }

    static Executor io = Executors.newSingleThreadExecutor();
    static UrlGet urlGet = WeatherWidget::httpGet;

    static void resetForTests() {
        io = Executors.newSingleThreadExecutor();
        urlGet = WeatherWidget::httpGet;
    }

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
    private int fails;
    private ConnectivityManager.NetworkCallback netCb;
    private final Runnable tick = this::refresh;
    private final AtomicInteger gen = new AtomicInteger();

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
            registerNetwork();
            refresh();
        } else {
            unregisterNetwork();
        }
    }

    @Override
    public boolean hasContent() {
        return card.findViewById(R.id.wxPlace) != null;
    }

    private void refresh() {
        if (!homeVisible || fetching) return;
        fetching = true;
        final int token = gen.incrementAndGet();
        io.execute(() -> {
            Weather.Snapshot snap;
            try {
                snap = fetch();
            } catch (RuntimeException e) {
                Weather.logFail("fetch", e);
                snap = null;
            }
            Weather.Snapshot shown = snap;
            handler.post(() -> {
                if (token != gen.get()) return;
                fetching = false;
                apply(card, shown != null ? shown : cached());
                if (!homeVisible) return;
                handler.removeCallbacks(tick);
                if (shown != null) {
                    fails = 0;
                    handler.postDelayed(tick, Weather.REFRESH_MS);
                } else {
                    fails++;
                    handler.postDelayed(tick, Weather.retryDelayMs(fails));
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
            if (snap == null) {
                Weather.logFail("parse-empty body=" + (forecast == null ? "null" : forecast.length()), null);
                return null;
            }
            snap = snap.withAqi(Weather.parseAqi(aq));
            Weather.save(context, forecast, aq, now, place);
            return snap;
        } catch (RuntimeException e) {
            Weather.logFail("fetch-run", e);
            return null;
        }
    }

    private String get(String url) {
        try {
            return urlGet == null ? httpGet(url) : urlGet.get(url);
        } catch (RuntimeException e) {
            Weather.logFail("http " + url, e);
            return null;
        }
    }

    private static String httpGet(String url) {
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
            Weather.logFail("http-fail", e);
            return null;
        } finally {
            if (c != null) c.disconnect();
        }
    }

    Weather.Snapshot cached() {
        try {
            return Weather.lastKnown(context);
        } catch (RuntimeException e) {
            return null;
        }
    }

    private void apply(View target, Weather.Snapshot snap) {
        try {
            WeatherCard.bind(target, snap, Weather.lastPlace(context, place), true);
        } catch (RuntimeException ignored) {
        }
        if (widgets != null) {
            widgets.applySlot();
            widgets.notifyWeather();
        }
    }

    private void registerNetwork() {
        if (netCb != null) return;
        ConnectivityManager cm;
        try {
            cm = (ConnectivityManager) context.getSystemService(Context.CONNECTIVITY_SERVICE);
        } catch (RuntimeException e) {
            return;
        }
        if (cm == null) return;
        netCb = new ConnectivityManager.NetworkCallback() {
            @Override
            public void onAvailable(Network network) {
                handler.post(() -> {
                    if (!homeVisible) return;
                    Weather.Snapshot known = cached();
                    if (fails > 0 || Weather.stale(known, System.currentTimeMillis())) {
                        refresh();
                    }
                });
            }
        };
        try {
            cm.registerDefaultNetworkCallback(netCb);
        } catch (RuntimeException e) {
            Weather.logFail("net-callback", e);
            netCb = null;
        }
    }

    private void unregisterNetwork() {
        if (netCb == null) return;
        try {
            ConnectivityManager cm = (ConnectivityManager) context.getSystemService(Context.CONNECTIVITY_SERVICE);
            if (cm != null) cm.unregisterNetworkCallback(netCb);
        } catch (RuntimeException e) {
            Weather.logFail("net-unreg", e);
        }
        netCb = null;
    }
}
