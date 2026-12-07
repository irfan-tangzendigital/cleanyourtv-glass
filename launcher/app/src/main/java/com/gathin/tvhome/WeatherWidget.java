package com.gathin.tvhome;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;

/**
 * Open-Meteo now + today's high/low. Fetches on a background thread with HttpURLConnection, only
 * while Home is visible, every 30 minutes. Offline: last cache under 3 hours, else hidden.
 */
final class WeatherWidget implements HomeWidget {

    private static final Executor IO = Executors.newSingleThreadExecutor();
    private static final int TIMEOUT_MS = 8_000;
    private static final int MAX_BODY = 32_768;

    private final Context context;
    private final LinearLayout row;
    private final ImageView icon;
    private final TextView text;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final double latitude, longitude;
    private final String timezone;
    private boolean homeVisible;
    private boolean fetching;
    private final Runnable tick = this::refresh;

    WeatherWidget(Context context, double latitude, double longitude, String timezone) {
        this.context = context.getApplicationContext();
        this.latitude = latitude;
        this.longitude = longitude;
        this.timezone = timezone;
        float dp = context.getResources().getDisplayMetrics().density;
        row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setFocusable(false);
        row.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        int pad = Math.round(8 * dp);
        row.setPadding(0, pad, 0, pad);
        icon = new ImageView(context);
        int s = Math.round(22 * dp);
        LinearLayout.LayoutParams ip = new LinearLayout.LayoutParams(s, s);
        ip.setMarginEnd(Math.round(10 * dp));
        row.addView(icon, ip);
        text = new TextView(context);
        text.setTextColor(0xE6FFFFFF);
        text.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        text.setLetterSpacing(0.04f);
        text.setFocusable(false);
        row.addView(text, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        row.setVisibility(View.GONE);
        paint(cached());
    }

    @Override
    public String id() {
        return "weather";
    }

    @Override
    public View view() {
        return row;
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

    private void refresh() {
        if (!homeVisible || fetching) return;
        fetching = true;
        IO.execute(() -> {
            Weather.Snapshot snap = fetch();
            handler.post(() -> {
                fetching = false;
                paint(snap != null ? snap : cached());
                if (homeVisible) {
                    handler.removeCallbacks(tick);
                    handler.postDelayed(tick, Weather.REFRESH_MS);
                }
            });
        });
    }

    private Weather.Snapshot fetch() {
        HttpURLConnection c = null;
        try {
            c = (HttpURLConnection) URI.create(Weather.url(latitude, longitude, timezone)).toURL().openConnection();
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
                String body = new String(out.toByteArray(), StandardCharsets.UTF_8);
                long now = System.currentTimeMillis();
                Weather.Snapshot snap = Weather.parse(body, now);
                if (snap != null) {
                    context.getSharedPreferences(Weather.PREFS, Context.MODE_PRIVATE).edit()
                            .putString(Weather.KEY_JSON, body)
                            .putLong(Weather.KEY_AT, now)
                            .apply();
                }
                return snap;
            }
        } catch (Exception e) {
            return null;
        } finally {
            if (c != null) c.disconnect();
        }
    }

    Weather.Snapshot cached() {
        SharedPreferences p = context.getSharedPreferences(Weather.PREFS, Context.MODE_PRIVATE);
        long at = p.getLong(Weather.KEY_AT, 0);
        Weather.Snapshot snap = Weather.parse(p.getString(Weather.KEY_JSON, null), at);
        return Weather.fresh(snap, System.currentTimeMillis()) ? snap : null;
    }

    private void paint(Weather.Snapshot snap) {
        if (snap == null) {
            row.setVisibility(View.GONE);
            return;
        }
        text.setText(Weather.line(snap));
        icon.setImageDrawable(dot(Weather.icon(snap.code)));
        row.setVisibility(View.VISIBLE);
    }

    static GradientDrawable dot(String kind) {
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.OVAL);
        d.setColor(Weather.iconColor(kind));
        return d;
    }
}
