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
 * Frosted weather card for Home (compact) and the clock screen (full). Semi-transparent fill plus
 * a 1dp border; no RenderEffect (the TVs are API 30).
 */
final class WeatherCard {

    private WeatherCard() {
    }

    static View inflate(Context context, ViewGroup parent, boolean compact) {
        View card = LayoutInflater.from(context).inflate(R.layout.weather_card, parent, false);
        if (compact) {
            ViewGroup.LayoutParams lp = card.getLayoutParams();
            lp.width = Math.round(268 * context.getResources().getDisplayMetrics().density);
            card.setLayoutParams(lp);
            card.setPadding(card.getPaddingLeft(), Math.round(10 * context.getResources().getDisplayMetrics().density),
                    card.getPaddingRight(), Math.round(10 * context.getResources().getDisplayMetrics().density));
            ((TextView) card.findViewById(R.id.wxTemp)).setTextSize(TypedValue.COMPLEX_UNIT_SP, 32);
        }
        frost(card);
        return card;
    }

    static void frost(View card) {
        float dp = card.getResources().getDisplayMetrics().density;
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(24 * dp);
        bg.setColor(0x28FFFFFF);
        bg.setStroke(Math.max(1, Math.round(dp)), 0x4DFFFFFF);
        card.setBackground(bg);
    }

    static void bind(View card, Weather.Snapshot snap, String place, boolean compact) {
        if (card == null) return;
        if (snap == null) {
            card.setVisibility(View.GONE);
            return;
        }
        ((TextView) card.findViewById(R.id.wxPlace)).setText(place == null || place.isEmpty() ? "" : place);
        ((TextView) card.findViewById(R.id.wxCondition)).setText(Weather.conditionLine(snap));
        ((ImageView) card.findViewById(R.id.wxGlyph)).setImageResource(Weather.iconRes(snap.code, snap.day));
        ((TextView) card.findViewById(R.id.wxTemp)).setText(String.valueOf(snap.tempC));
        View stats = card.findViewById(R.id.wxStats);
        stats.setVisibility(compact ? View.GONE : View.VISIBLE);
        if (!compact) {
            setStat(card, R.id.wxStatWind, R.id.wxWind, snap.windKmh, "Wind", " km/h");
            setStat(card, R.id.wxStatHumidity, R.id.wxHumidity, snap.humidityPct, "Humidity", "%");
            setStat(card, R.id.wxStatVisibility, R.id.wxVisibility, snap.visibilityKm, "Visibility", " km");
            setStat(card, R.id.wxStatAqi, R.id.wxAqi, snap.usAqi, "Air", "");
        }
        fillHours((LinearLayout) card.findViewById(R.id.wxHours), snap.hours, compact ? 4 : 5, snap.day);
        card.setVisibility(View.VISIBLE);
    }

    private static void setStat(View card, int wrapId, int textId, Integer value, String label, String unit) {
        View wrap = card.findViewById(wrapId);
        if (value == null) {
            wrap.setVisibility(View.GONE);
            return;
        }
        wrap.setVisibility(View.VISIBLE);
        ((TextView) card.findViewById(textId)).setText(label + "\n" + value + unit);
    }

    private static void fillHours(LinearLayout row, Weather.Hour[] hours, int max, boolean day) {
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
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            if (i > 0) lp.setMarginStart(Math.round(10 * dp));
            TextView hour = new TextView(ctx);
            hour.setText(h.label);
            hour.setTextColor(0x99FFFFFF);
            hour.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10);
            hour.setIncludeFontPadding(false);
            ImageView icon = new ImageView(ctx);
            int s = Math.round(16 * dp);
            LinearLayout.LayoutParams ip = new LinearLayout.LayoutParams(s, s);
            ip.topMargin = Math.round(3 * dp);
            icon.setImageResource(Weather.iconRes(h.code, day));
            TextView temp = new TextView(ctx);
            temp.setText(h.tempC + "°");
            temp.setTextColor(0xE6FFFFFF);
            temp.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
            temp.setIncludeFontPadding(false);
            LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            tp.topMargin = Math.round(2 * dp);
            col.addView(hour);
            col.addView(icon, ip);
            col.addView(temp, tp);
            row.addView(col, lp);
        }
    }
}
