package com.gathin.tvhome;

import android.content.Context;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;

import java.util.ArrayList;
import java.util.List;

/** The home widget row: currently weather. Add another {@link HomeWidget} here. */
final class Widgets {

    private final LinearLayout row;
    private final List<HomeWidget> items = new ArrayList<>();

    Widgets(Context context, LinearLayout row, double latitude, double longitude, String timezone,
            String place) {
        this.row = row;
        row.setFocusable(false);
        row.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
        try {
            items.add(new WeatherWidget(context, latitude, longitude, timezone, place));
        } catch (RuntimeException e) {
            row.setVisibility(View.GONE);
            return;
        }
        for (HomeWidget w : items) {
            View child = w.view();
            ViewGroup.LayoutParams lp = child.getLayoutParams();
            if (lp == null) lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            row.addView(child, lp);
        }
    }

    void setHomeVisible(boolean visible) {
        boolean any = false;
        for (HomeWidget w : items) {
            w.setHomeVisible(visible);
            if (w.view().getVisibility() == View.VISIBLE) any = true;
        }
        row.setVisibility(any || visible ? View.VISIBLE : View.GONE);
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
}
