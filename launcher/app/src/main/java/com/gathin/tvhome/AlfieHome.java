package com.gathin.tvhome;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextClock;
import android.widget.TextView;

/**
 * Alfie profile restyle of the existing Home: left weather + now-playing, 7 dock tiles,
 * Continue Watching from Watch Next (or recent apps). Default TVs never call this.
 */
final class AlfieHome {

    static final String DATE_FORMAT = "EEE, d MMM yyyy";
    static final int CONTINUE_MAX = 6;

    private AlfieHome() {
    }

    static void apply(Activity activity, View root, NowPlaying nowPlaying) {
        if (activity == null || root == null) return;
        try {
            View backdrop = root.findViewById(R.id.alfieBackdrop);
            if (backdrop != null) backdrop.setVisibility(View.VISIBLE);
            TextClock clock = root.findViewById(R.id.clock);
            if (clock != null) {
                clock.setTextSize(TypedValue.COMPLEX_UNIT_SP, 56);
                clock.setLetterSpacing(-0.03f);
            }
            TextClock date = root.findViewById(R.id.date);
            if (date != null) {
                date.setFormat12Hour(DATE_FORMAT);
                date.setFormat24Hour(DATE_FORMAT);
                date.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
                date.setLetterSpacing(0.04f);
            }
            View greeting = root.findViewById(R.id.greeting);
            if (greeting != null) greeting.setVisibility(View.GONE);
            View strip = root.findViewById(R.id.widgetRow);
            if (strip != null) strip.setVisibility(View.GONE);
            View slot = root.findViewById(R.id.nowPlayingSlot);
            View column = root.findViewById(R.id.alfieColumn);
            if (column != null) {
                column.setVisibility(View.VISIBLE);
                bindWeather(column.findViewById(R.id.alfieWeather), activity);
                if (nowPlaying != null) {
                    View block = nowPlaying.homeBlock();
                    View npSlot = column.findViewById(R.id.alfieNowPlaying);
                    reparent(block, npSlot instanceof ViewGroup ? (ViewGroup) npSlot : (ViewGroup) column);
                    if (block != null) {
                        ViewGroup.LayoutParams lp = block.getLayoutParams();
                        if (lp != null) {
                            lp.width = ViewGroup.LayoutParams.MATCH_PARENT;
                            lp.height = ViewGroup.LayoutParams.WRAP_CONTENT;
                            block.setLayoutParams(lp);
                        }
                        WeatherCard.frost(block);
                    }
                }
            }
            if (slot != null) slot.setVisibility(View.GONE);
            styleTopButtons(root);
            View continueRow = root.findViewById(R.id.alfieContinue);
            if (continueRow instanceof ViewGroup) {
                bindContinue((ViewGroup) continueRow, activity);
            }
        } catch (RuntimeException ignored) {
        }
    }

    static void bindWeather(View card, Context ctx) {
        if (card == null || ctx == null) return;
        try {
            WeatherCard.lockFocus(card);
            WeatherCard.frost(card);
            Weather.Snapshot snap = Widgets.cachedWeather(ctx);
            String place;
            try {
                place = ctx.getString(R.string.weather_place);
            } catch (RuntimeException e) {
                place = "";
            }
            if (snap == null) {
                card.setVisibility(View.VISIBLE);
                TextView temp = card.findViewById(R.id.wxTemp);
                if (temp != null) temp.setText(ctx.getString(R.string.wx_loading));
                return;
            }
            ImageView glyph = card.findViewById(R.id.wxGlyph);
            if (glyph != null) glyph.setImageResource(Weather.iconRes(snap.code, snap.day));
            TextView temp = card.findViewById(R.id.wxTemp);
            if (temp != null) temp.setText(snap.tempC + "°");
            TextView condition = card.findViewById(R.id.wxCondition);
            if (condition != null) condition.setText(Weather.label(snap.code));
            TextView placeView = card.findViewById(R.id.wxPlace);
            if (placeView != null) placeView.setText(place);
            TextView hl = card.findViewById(R.id.wxHighLow);
            if (hl != null) hl.setText("H " + snap.highC + "°  L " + snap.lowC + "°");
            card.setVisibility(View.VISIBLE);
        } catch (RuntimeException e) {
            card.setVisibility(View.GONE);
        }
    }

    static void bindContinue(ViewGroup row, Context ctx) {
        if (row == null || ctx == null) return;
        try {
            TextView title = row.findViewById(R.id.alfieContinueTitle);
            LinearLayout track = row.findViewById(R.id.alfieContinueTrack);
            if (track == null) {
                row.setVisibility(View.GONE);
                return;
            }
            track.removeAllViews();
            java.util.List<WatchNext.Item> items = WatchNext.load(ctx, CONTINUE_MAX);
            if (items.isEmpty()) {
                row.setVisibility(View.GONE);
                return;
            }
            boolean watch = !items.get(0).recentApp;
            if (title != null) {
                title.setText(watch ? R.string.alfie_continue : R.string.alfie_recent);
            }
            LayoutInflater inf = LayoutInflater.from(ctx);
            float dp = ctx.getResources().getDisplayMetrics().density;
            for (WatchNext.Item item : items) {
                View card = inf.inflate(R.layout.item_alfie_continue, track, false);
                TextView name = card.findViewById(R.id.alfieItemTitle);
                TextView episode = card.findViewById(R.id.alfieItemEpisode);
                ImageView poster = card.findViewById(R.id.alfieItemPoster);
                View bar = card.findViewById(R.id.alfieItemProgress);
                if (name != null) name.setText(item.title);
                if (episode != null) {
                    if (item.episode.isEmpty()) episode.setVisibility(View.GONE);
                    else episode.setText(item.episode);
                }
                if (poster != null) {
                    android.net.Uri uri = WatchNext.poster(item);
                    String scheme = uri == null ? null : uri.getScheme();
                    if (uri != null && ("content".equals(scheme) || "android.resource".equals(scheme)
                            || "file".equals(scheme))) {
                        poster.setImageURI(uri);
                    } else {
                        Drawable icon = appIcon(ctx, item.pkg);
                        if (icon != null) poster.setImageDrawable(icon);
                    }
                }
                WeatherCard.frost(card);
                if (bar != null) {
                    float p = item.progress();
                    if (p < 0f) {
                        bar.setVisibility(View.GONE);
                    } else {
                        ViewGroup.LayoutParams lp = bar.getLayoutParams();
                        int full = Math.round(120 * dp);
                        lp.width = Math.max(Math.round(8 * dp), Math.round(full * p));
                        bar.setLayoutParams(lp);
                    }
                }
                card.setOnClickListener(v -> open(ctx, item));
                track.addView(card);
            }
            row.setVisibility(View.VISIBLE);
        } catch (RuntimeException e) {
            row.setVisibility(View.GONE);
        }
    }

    static int continuePath(java.util.List<WatchNext.Item> items) {
        if (items == null || items.isEmpty()) return WatchNext.EMPTY;
        return items.get(0).recentApp ? WatchNext.RECENT : WatchNext.WATCH_NEXT;
    }

    private static void open(Context ctx, WatchNext.Item item) {
        Intent i = WatchNext.openIntent(ctx, item);
        if (i == null) return;
        try {
            ctx.startActivity(i);
            if (item.pkg != null) LastOpened.record(ctx, item.pkg);
        } catch (RuntimeException ignored) {
        }
    }

    private static Drawable appIcon(Context ctx, String pkg) {
        if (pkg == null || pkg.isEmpty()) return null;
        try {
            return ctx.getPackageManager().getApplicationIcon(pkg);
        } catch (PackageManager.NameNotFoundException | RuntimeException e) {
            return null;
        }
    }

    /** Existing Glass top-right icons (inputs, wifi, reorder, control centre, settings). No mock row. */
    private static void styleTopButtons(View root) {
        View group = root.findViewById(R.id.topButtons);
        if (!(group instanceof ViewGroup)) return;
        float dp = root.getResources().getDisplayMetrics().density;
        ViewGroup buttons = (ViewGroup) group;
        for (int i = 0; i < buttons.getChildCount(); i++) {
            View b = buttons.getChildAt(i);
            if (b.getVisibility() != View.VISIBLE) continue;
            GradientDrawable g = new GradientDrawable();
            g.setShape(GradientDrawable.OVAL);
            g.setColor(0x22FFFFFF);
            g.setStroke(Math.max(1, Math.round(dp)), 0x66FFFFFF);
            b.setBackground(g);
        }
    }

    private static void reparent(View child, ViewGroup parent) {
        if (child == null || parent == null) return;
        if (child.getParent() instanceof ViewGroup) {
            ((ViewGroup) child.getParent()).removeView(child);
        }
        parent.addView(child, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    }

}
