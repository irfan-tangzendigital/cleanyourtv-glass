package com.gathin.tvhome;

import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * Frosted weather card: a short wide strip on Home (same slot as Now Playing) and a compact
 * stacked card on the clock screen. Semi-transparent fill plus a 1dp border; no RenderEffect
 * (the TVs are API 30). Inflate, parse and bind never throw: the card hides instead of taking Home down.
 */
final class WeatherCard {

    private WeatherCard() {
    }

    /** Explicit params of the parent type (LinearLayout). Inflating with a null parent leaves getLayoutParams() null. */
    static LinearLayout.LayoutParams params(Context context, boolean compact) {
        if (compact) {
            return new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        }
        float d = context.getResources().getDisplayMetrics().density;
        return new LinearLayout.LayoutParams(Math.round(320 * d), LinearLayout.LayoutParams.WRAP_CONTENT);
    }

    static View inflate(Context context, ViewGroup parent, boolean compact) {
        try {
            int layout = compact ? R.layout.weather_card_home : R.layout.weather_card;
            View card = LayoutInflater.from(context).inflate(layout, parent, false);
            card.setLayoutParams(params(context, compact));
            lockFocus(card);
            frost(card);
            return card;
        } catch (RuntimeException e) {
            return goneStub(context);
        }
    }

    static View goneStub(Context context) {
        View v = new View(context);
        v.setVisibility(View.GONE);
        v.setLayoutParams(new LinearLayout.LayoutParams(0, 0));
        return v;
    }

    static void lockFocus(View card) {
        if (card == null) return;
        card.setFocusable(false);
        card.setFocusableInTouchMode(false);
        card.setClickable(false);
        if (card instanceof ViewGroup) {
            ((ViewGroup) card).setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
        }
    }

    static void frost(View card) {
        if (card == null) return;
        try {
            float dp = card.getResources().getDisplayMetrics().density;
            GradientDrawable bg = new GradientDrawable();
            bg.setCornerRadius((compactCard(card) ? 16 : 24) * dp);
            bg.setColor(0x28FFFFFF);
            bg.setStroke(Math.max(1, Math.round(dp)), 0x4DFFFFFF);
            card.setBackground(bg);
        } catch (RuntimeException ignored) {
        }
    }

    private static boolean compactCard(View card) {
        return card.getId() == R.id.wxCard && card instanceof LinearLayout
                && ((LinearLayout) card).getOrientation() == LinearLayout.HORIZONTAL;
    }

    static void bind(View card, Weather.Snapshot snap, String place, boolean compact) {
        if (card == null) return;
        try {
            if (card.findViewById(R.id.wxPlace) == null) {
                card.setVisibility(View.GONE);
                return;
            }
            if (snap == null) {
                if (compact) {
                    bindLoading(card, place);
                    return;
                }
                card.setVisibility(View.GONE);
                return;
            }
            lockFocus(card);
            ((TextView) card.findViewById(R.id.wxPlace)).setText(place == null || place.isEmpty() ? "" : place);
            ((TextView) card.findViewById(R.id.wxCondition)).setText(Weather.conditionLine(snap));
            ((ImageView) card.findViewById(R.id.wxGlyph)).setImageResource(Weather.iconRes(snap.code, snap.day));
            ((TextView) card.findViewById(R.id.wxTemp)).setText(String.valueOf(snap.tempC));
            View stats = card.findViewById(R.id.wxStats);
            stats.setVisibility(View.VISIBLE);
            setStat(card, R.id.wxStatWind, R.id.wxWind, snap.windKmh, compact, "Wind", " km/h");
            setStat(card, R.id.wxStatHumidity, R.id.wxHumidity, snap.humidityPct, compact, "Humidity", "%");
            setStat(card, R.id.wxStatVisibility, R.id.wxVisibility, snap.visibilityKm, compact, "Visibility", " km");
            setStat(card, R.id.wxStatAqi, R.id.wxAqi, snap.usAqi, compact, "Air", "");
            fillHours((LinearLayout) card.findViewById(R.id.wxHours), snap.hours, 5, snap.day, compact);
            card.setVisibility(View.VISIBLE);
        } catch (RuntimeException e) {
            card.setVisibility(View.GONE);
        }
    }

    /** Home strip: keep the page visible with a loading label until Open-Meteo arrives. */
    private static void bindLoading(View card, String place) {
        lockFocus(card);
        TextView placeView = card.findViewById(R.id.wxPlace);
        if (placeView != null) {
            placeView.setText(place == null || place.isEmpty() ? "" : place);
        }
        String loading;
        try {
            loading = card.getResources().getString(R.string.wx_loading);
        } catch (RuntimeException e) {
            loading = "…";
        }
        TextView condition = card.findViewById(R.id.wxCondition);
        if (condition != null) condition.setText(loading);
        TextView temp = card.findViewById(R.id.wxTemp);
        if (temp != null) temp.setText(loading);
        View stats = card.findViewById(R.id.wxStats);
        if (stats != null) stats.setVisibility(View.GONE);
        LinearLayout hours = card.findViewById(R.id.wxHours);
        if (hours != null) hours.removeAllViews();
        card.setVisibility(View.VISIBLE);
    }

    private static void setStat(View card, int wrapId, int textId, Integer value, boolean compact,
                                String label, String unit) {
        View wrap = card.findViewById(wrapId);
        if (wrap == null) return;
        if (value == null) {
            wrap.setVisibility(View.GONE);
            return;
        }
        wrap.setVisibility(View.VISIBLE);
        TextView text = card.findViewById(textId);
        if (text == null) return;
        if (compact) {
            text.setText(label + " " + value + unit);
        } else {
            text.setText(label + "\n" + value + unit);
        }
    }

    static void bindHours(LinearLayout row, Weather.Snapshot snap) {
        if (row == null) return;
        fillHours(row, snap == null ? null : snap.hours, 5, snap == null || snap.day, false);
        boolean any = snap != null && snap.hours != null && snap.hours.length > 0;
        row.setVisibility(any ? View.VISIBLE : View.GONE);
    }

    private static void fillHours(LinearLayout row, Weather.Hour[] hours, int max, boolean day, boolean compact) {
        if (row == null) return;
        row.removeAllViews();
        if (hours == null) return;
        Context ctx = row.getContext();
        float dp = ctx.getResources().getDisplayMetrics().density;
        int n = Math.min(hours.length, max);
        for (int i = 0; i < n; i++) {
            Weather.Hour h = hours[i];
            LinearLayout col = new LinearLayout(ctx);
            col.setOrientation(LinearLayout.VERTICAL);
            col.setGravity(Gravity.CENTER_HORIZONTAL);
            col.setFocusable(false);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            if (i > 0) lp.setMarginStart(Math.round((compact ? 8 : 10) * dp));
            TextView hour = new TextView(ctx);
            hour.setText(h.label);
            hour.setTextColor(0x99FFFFFF);
            hour.setTextSize(TypedValue.COMPLEX_UNIT_SP, compact ? 8 : 10);
            hour.setIncludeFontPadding(false);
            hour.setFocusable(false);
            ImageView icon = new ImageView(ctx);
            int s = Math.round((compact ? 12 : 16) * dp);
            LinearLayout.LayoutParams ip = new LinearLayout.LayoutParams(s, s);
            ip.topMargin = Math.round(2 * dp);
            icon.setImageResource(Weather.iconRes(h.code, day));
            icon.setFocusable(false);
            TextView temp = new TextView(ctx);
            temp.setText(h.tempC + "°");
            temp.setTextColor(0xE6FFFFFF);
            temp.setTextSize(TypedValue.COMPLEX_UNIT_SP, compact ? 10 : 11);
            temp.setIncludeFontPadding(false);
            temp.setFocusable(false);
            LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            tp.topMargin = Math.round(1 * dp);
            col.addView(hour);
            col.addView(icon, ip);
            col.addView(temp, tp);
            row.addView(col, lp);
        }
    }
}
