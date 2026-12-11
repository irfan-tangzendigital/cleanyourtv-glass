package com.gathin.tvhome;

import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * Frosted MUIS prayer strip (Home) and 3×2 card (clock). Same glass as the weather card:
 * 16% white fill, 1dp rim, no RenderEffect. Never focusable. Bind never throws.
 */
final class PrayerCard {

    static final int[] ICONS = {
            R.drawable.ic_pt_subuh, R.drawable.ic_pt_syuruk, R.drawable.ic_pt_zohor,
            R.drawable.ic_pt_asar, R.drawable.ic_pt_maghrib, R.drawable.ic_pt_isyak
    };
    private static final int NEXT = 0xFFFFFFFF;
    private static final int DIM = 0x99FFFFFF;
    private static final int LABEL = 0xB3FFFFFF;

    private PrayerCard() {
    }

    static LinearLayout.LayoutParams params(boolean compact) {
        if (compact) {
            return new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        }
        return new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
    }

    static View inflate(Context context, boolean compact) {
        try {
            int layout = compact ? R.layout.prayer_card_home : R.layout.prayer_card;
            View card = LayoutInflater.from(context).inflate(layout, null, false);
            card.setLayoutParams(params(compact));
            WeatherCard.lockFocus(card);
            frost(card, compact);
            return card;
        } catch (RuntimeException e) {
            return WeatherCard.goneStub(context);
        }
    }

    static void frost(View card, boolean compact) {
        if (card == null) return;
        try {
            float dp = card.getResources().getDisplayMetrics().density;
            GradientDrawable bg = new GradientDrawable();
            bg.setCornerRadius((compact ? 16 : 24) * dp);
            bg.setColor(0x28FFFFFF);
            bg.setStroke(Math.max(1, Math.round(dp)), 0x4DFFFFFF);
            card.setBackground(bg);
        } catch (RuntimeException ignored) {
        }
    }

    static void bind(View card, Prayer.Day day, Prayer.Next next, boolean compact, boolean h24) {
        if (card == null) return;
        try {
            if (card.findViewById(R.id.ptNext) == null && card.findViewById(R.id.ptGrid) == null) {
                card.setVisibility(View.GONE);
                return;
            }
            if (day == null || day.minutes == null) {
                if (compact) {
                    day = Prayer.estimate(Prayer.todayDate(System.currentTimeMillis()));
                } else {
                    card.setVisibility(View.GONE);
                    return;
                }
            }
            WeatherCard.lockFocus(card);
            int nextIdx = next == null || next.tomorrow ? -1 : next.index;
            TextView nextView = card.findViewById(R.id.ptNext);
            if (nextView != null) {
                nextView.setText(Prayer.countdown(next));
                nextView.setTextColor(NEXT);
            }
            if (compact) fillHomeTimes(card, day, nextIdx, h24);
            else fillClockGrid(card, day, nextIdx, h24);
            card.setVisibility(View.VISIBLE);
        } catch (RuntimeException e) {
            card.setVisibility(View.GONE);
        }
    }

    private static void fillHomeTimes(View card, Prayer.Day day, int nextIdx, boolean h24) {
        LinearLayout row = card.findViewById(R.id.ptTimes);
        if (row == null) return;
        row.removeAllViews();
        Context ctx = row.getContext();
        float dp = ctx.getResources().getDisplayMetrics().density;
        for (int i = 0; i < 6; i++) {
            LinearLayout col = new LinearLayout(ctx);
            col.setOrientation(LinearLayout.VERTICAL);
            col.setGravity(Gravity.CENTER_HORIZONTAL);
            col.setFocusable(false);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            lp.setMarginStart(Math.round(10 * dp));
            boolean on = i == nextIdx;
            TextView name = label(ctx, Prayer.NAMES[i], on ? 11 : 10, on ? NEXT : LABEL, on);
            TextView time = label(ctx, timeText(day, i, h24), on ? 14 : 13, on ? NEXT : 0xE6FFFFFF, on);
            LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            tp.topMargin = Math.round(2 * dp);
            col.addView(name);
            col.addView(time, tp);
            row.addView(col, lp);
        }
    }

    private static void fillClockGrid(View card, Prayer.Day day, int nextIdx, boolean h24) {
        LinearLayout grid = card.findViewById(R.id.ptGrid);
        if (grid == null) return;
        grid.removeAllViews();
        Context ctx = grid.getContext();
        float dp = ctx.getResources().getDisplayMetrics().density;
        LinearLayout row = null;
        for (int i = 0; i < 6; i++) {
            if (i % 3 == 0) {
                row = new LinearLayout(ctx);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.CENTER);
                row.setFocusable(false);
                LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                if (i > 0) rlp.topMargin = Math.round(10 * dp);
                grid.addView(row, rlp);
            }
            boolean on = i == nextIdx;
            LinearLayout cell = new LinearLayout(ctx);
            cell.setOrientation(LinearLayout.VERTICAL);
            cell.setGravity(Gravity.CENTER_HORIZONTAL);
            cell.setFocusable(false);
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                    Math.round(96 * dp), LinearLayout.LayoutParams.WRAP_CONTENT);
            ImageView icon = new ImageView(ctx);
            int s = Math.round(18 * dp);
            icon.setImageResource(ICONS[i]);
            icon.setFocusable(false);
            icon.setColorFilter(on ? NEXT : DIM);
            TextView name = label(ctx, Prayer.NAMES[i], 11, on ? NEXT : LABEL, on);
            TextView time = label(ctx, timeText(day, i, h24), 16, on ? NEXT : 0xE6FFFFFF, on);
            LinearLayout.LayoutParams np = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            np.topMargin = Math.round(4 * dp);
            LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            tp.topMargin = Math.round(2 * dp);
            cell.addView(icon, new LinearLayout.LayoutParams(s, s));
            cell.addView(name, np);
            cell.addView(time, tp);
            row.addView(cell, clp);
        }
    }

    private static String timeText(Prayer.Day day, int i, boolean h24) {
        String t = Prayer.formatTime(day.minutes[i], h24);
        return day.estimate ? "~" + t : t;
    }

    private static TextView label(Context ctx, String text, int sp, int color, boolean bold) {
        TextView v = new TextView(ctx);
        v.setText(text);
        v.setTextColor(color);
        v.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        v.setIncludeFontPadding(false);
        v.setFocusable(false);
        v.setTypeface(Typeface.SANS_SERIF, bold ? Typeface.BOLD : Typeface.NORMAL);
        return v;
    }
}
