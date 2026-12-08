package com.gathin.tvhome;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

/**
 * The home widget strip in the Now Playing slot. Weather and prayer share the slot: a 15 s
 * crossfade when both have content (the 1080p weather strip is already full width, so they
 * do not sit side by side). Now Playing replaces the slot while something plays.
 */
final class Widgets {

    static final long ROTATE_MS = 15_000L;
    private static final long FADE_MS = 400L;

    private final ViewGroup row;
    private final List<HomeWidget> items = new ArrayList<>();
    private final Handler handler = new Handler(Looper.getMainLooper());
    private boolean nowPlaying;
    private boolean homeVisible;
    private int rotateIndex;
    private boolean rotating;
    private final Runnable rotateTick = this::onRotateTick;

    private void onRotateTick() {
        rotateIndex++;
        applySlot(true);
        if (rotating && homeVisible && !nowPlaying) {
            handler.postDelayed(rotateTick, ROTATE_MS);
        }
    }

    Widgets(Context context, ViewGroup row, double latitude, double longitude, String timezone,
            String place) {
        this.row = row;
        row.setFocusable(false);
        row.setFocusableInTouchMode(false);
        row.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
        boolean weatherOn = bool(context, R.bool.weather_widget, true);
        boolean prayerOn = bool(context, R.bool.prayer_widget, true);
        if (weatherOn) {
            try {
                items.add(new WeatherWidget(context, this, latitude, longitude, timezone, place));
            } catch (RuntimeException ignored) {
            }
        }
        if (prayerOn) {
            try {
                items.add(new PrayerWidget(context, this));
            } catch (RuntimeException ignored) {
            }
        }
        if (items.isEmpty()) {
            row.setVisibility(View.GONE);
            return;
        }
        for (HomeWidget w : items) {
            View child = w.view();
            ViewGroup.LayoutParams lp = child.getLayoutParams();
            if (lp == null) {
                lp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            }
            row.addView(child, lp);
        }
        applySlot(false);
    }

    void setHomeVisible(boolean visible) {
        homeVisible = visible;
        if (!visible) stopRotate();
        for (HomeWidget w : items) w.setHomeVisible(visible);
        applySlot(false);
        if (visible) startRotateIfNeeded();
    }

    /** Now Playing owns the slot while a session is up; widgets come back when it hides. */
    void setNowPlaying(boolean playing) {
        nowPlaying = playing;
        for (HomeWidget w : items) w.setMediaPlaying(playing);
        applySlot(false);
        if (!playing) startRotateIfNeeded();
    }

    void applySlot() {
        applySlot(false);
    }

    void applySlot(boolean animate) {
        if (nowPlaying) {
            row.setVisibility(View.GONE);
            stopRotate();
            return;
        }
        List<HomeWidget> shown = new ArrayList<>();
        for (HomeWidget w : items) {
            if (w.hasContent()) shown.add(w);
        }
        if (shown.isEmpty()) {
            row.setVisibility(View.GONE);
            stopRotate();
            return;
        }
        row.setVisibility(View.VISIBLE);
        if (shown.size() == 1) {
            stopRotate();
            showOnly(shown.get(0), false);
            return;
        }
        if (rotateIndex < 0) rotateIndex = 0;
        HomeWidget keep = null;
        for (HomeWidget w : shown) {
            View v = w.view();
            if (v != null && v.getVisibility() == View.VISIBLE && v.getAlpha() > 0.4f) {
                keep = w;
                break;
            }
        }
        HomeWidget on = animate || keep == null
                ? shown.get(rotateIndex % shown.size())
                : keep;
        showOnly(on, animate);
        startRotateIfNeeded();
    }

    private void showOnly(HomeWidget on, boolean animate) {
        for (HomeWidget w : items) {
            View v = w.view();
            if (v == null) continue;
            boolean want = w == on && w.hasContent();
            v.animate().cancel();
            if (!want) {
                if (animate && v.getVisibility() == View.VISIBLE) {
                    v.animate().alpha(0f).setDuration(FADE_MS).withEndAction(() -> {
                        v.setVisibility(View.GONE);
                        v.setAlpha(1f);
                    }).start();
                } else {
                    v.setAlpha(1f);
                    v.setVisibility(View.GONE);
                }
                continue;
            }
            if (animate && v.getVisibility() != View.VISIBLE) {
                v.setAlpha(0f);
                v.setVisibility(View.VISIBLE);
                v.animate().alpha(1f).setDuration(FADE_MS).start();
            } else {
                v.setAlpha(1f);
                v.setVisibility(View.VISIBLE);
            }
        }
    }

    private void startRotateIfNeeded() {
        if (!homeVisible || nowPlaying || rotating) return;
        int n = 0;
        for (HomeWidget w : items) {
            if (w.hasContent()) n++;
        }
        if (n < 2) return;
        rotating = true;
        handler.removeCallbacks(rotateTick);
        handler.postDelayed(rotateTick, ROTATE_MS);
    }

    private void stopRotate() {
        rotating = false;
        handler.removeCallbacks(rotateTick);
    }

    private static boolean bool(Context context, int id, boolean fallback) {
        try {
            return context.getResources().getBoolean(id);
        } catch (RuntimeException e) {
            return fallback;
        }
    }

    /** Last cached weather, for the clock screen; null when missing or stale. */
    static Weather.Snapshot cachedWeather(Context context) {
        try {
            android.content.SharedPreferences p = context.getSharedPreferences(Weather.PREFS, Context.MODE_PRIVATE);
            Weather.Snapshot snap = Weather.parse(p.getString(Weather.KEY_JSON, null), p.getLong(Weather.KEY_AT, 0));
            if (!Weather.fresh(snap, System.currentTimeMillis())) return null;
            return snap.withAqi(Weather.parseAqi(p.getString(Weather.KEY_AQ, null)));
        } catch (RuntimeException e) {
            return null;
        }
    }

    /** Official MUIS row for today, or a local estimate so the clock card is never blank. */
    static Prayer.Day cachedPrayer(Context context) {
        return cachedPrayer(context, 0);
    }

    static Prayer.Day cachedPrayer(Context context, int plusDays) {
        try {
            File file = new File(context.getFilesDir(), Prayer.FILE);
            Prayer.Cache cache = Prayer.load(file);
            List<Prayer.Day> days = cache != null ? cache.days : new ArrayList<Prayer.Day>();
            String date = Prayer.plusDays(Prayer.todayDate(System.currentTimeMillis()), plusDays);
            return Prayer.dayFor(days, date);
        } catch (RuntimeException e) {
            return Prayer.estimate(Prayer.todayDate(System.currentTimeMillis()));
        }
    }
}
