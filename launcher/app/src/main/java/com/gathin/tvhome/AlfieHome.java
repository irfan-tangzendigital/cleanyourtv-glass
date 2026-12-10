package com.gathin.tvhome;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.util.TypedValue;
import android.view.KeyEvent;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextClock;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/**
 * Alfie profile restyle of the existing Home: left weather + now-playing, scrolling app row,
 * Continue Watching. Default TVs never call this.
 */
final class AlfieHome {

    static final String DATE_FORMAT = "EEE, d MMM yyyy";
    static final int CONTINUE_MAX = 6;
    static final int PAD_DP = 28;
    static final String[] SLOT_LABELS = {
            "Netflix", "YouTube", "Disney+", "HBO Max", "Prime Video", "bilibili", "Apps"
    };
    private static final int[] SLOT_COLORS = {
            0xFFE50914, 0xFFFF0000, 0xFF113CCF, 0xFF7B2FBE, 0xFF00A8E1, 0xFFFB7299, 0xFF5AC8FA
    };
    private static final String DOCK_PREFS = "alfie_dock_order";
    private static final String DOCK_KEY = "pkgs";
    private static final String APPS_PKG = "com.android.vending";
    /** Dark smoky glass: #0E1116 at ~80% alpha, 1dp white ~12%. */
    static final int GLASS_FILL = 0xCC0E1116;
    static final int GLASS_STROKE = 0x1FFFFFFF;
    static final int GLASS_STROKE_FOCUS = 0xE6FFFFFF;

    private static ReorderModel dockMove;
    private static ViewGroup dockRow;
    private static float dockDp;
    private static Context dockCtx;
    /** The OK-up that ends a long-press must not drop the tile. */
    private static boolean ignoreOkUp;

    private AlfieHome() {
    }

    static void apply(Activity activity, View root, NowPlaying nowPlaying) {
        if (activity == null || root == null) return;
        try {
            View backdrop = root.findViewById(R.id.alfieBackdrop);
            if (backdrop != null) backdrop.setVisibility(View.VISIBLE);
            int pad = Math.round(PAD_DP * activity.getResources().getDisplayMetrics().density);
            View content = root.findViewById(R.id.homeContent);
            if (content != null) {
                content.setPaddingRelative(pad, pad, pad, content.getPaddingBottom());
            }
            View left = root.findViewById(R.id.leftBlock);
            if (left != null && left.getLayoutParams() instanceof ViewGroup.MarginLayoutParams) {
                ((ViewGroup.MarginLayoutParams) left.getLayoutParams()).topMargin = 0;
            }
            TextClock clock = root.findViewById(R.id.clock);
            if (clock != null) {
                clock.setTextSize(TypedValue.COMPLEX_UNIT_SP, 56);
                clock.setLetterSpacing(-0.04f);
                clock.setTypeface(font(activity, R.font.alfie_thin));
                clock.setTextColor(0xE6FFFFFF);
            }
            TextClock date = root.findViewById(R.id.date);
            if (date != null) {
                date.setFormat12Hour(DATE_FORMAT);
                date.setFormat24Hour(DATE_FORMAT);
                date.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
                date.setLetterSpacing(0.06f);
                date.setTypeface(font(activity, R.font.alfie_light));
                date.setTextColor(0x99FFFFFF);
            }
            View greeting = root.findViewById(R.id.greeting);
            if (greeting != null) greeting.setVisibility(View.GONE);
            View strip = root.findViewById(R.id.widgetRow);
            if (strip != null) strip.setVisibility(View.GONE);
            View slot = root.findViewById(R.id.nowPlayingSlot);
            if (slot != null) slot.setVisibility(View.GONE);
            View gridWrap = root.findViewById(R.id.gridWrap);
            if (gridWrap != null) gridWrap.setVisibility(View.GONE);
            View column = root.findViewById(R.id.alfieColumn);
            if (column != null) {
                column.setVisibility(View.VISIBLE);
                bindWeather(column.findViewById(R.id.alfieWeather), activity);
                View np = column.findViewById(R.id.npBlockAlfie);
                if (np == null) {
                    View npSlot = column.findViewById(R.id.alfieNowPlaying);
                    if (npSlot instanceof ViewGroup && ((ViewGroup) npSlot).getChildCount() > 0) {
                        np = ((ViewGroup) npSlot).getChildAt(0);
                    }
                }
                if (np != null) {
                    frost(np);
                    if (nowPlaying != null && nowPlaying.isShown()) {
                        syncFrom(nowPlaying, np);
                    } else {
                        bindNowPlayingIdle(np);
                    }
                    wireTransport(np, nowPlaying);
                }
            }
            styleTopButtons(root);
            View dock = root.findViewById(R.id.alfieDock);
            if (dock instanceof ViewGroup) bindDock((ViewGroup) dock, activity, true);
            View continueRow = root.findViewById(R.id.alfieContinue);
            if (continueRow instanceof ViewGroup) bindContinue((ViewGroup) continueRow, activity);
        } catch (RuntimeException ignored) {
        }
    }

    static Typeface font(Context ctx, int id) {
        try {
            return ctx.getResources().getFont(id);
        } catch (RuntimeException e) {
            return Typeface.SANS_SERIF;
        }
    }

    static void frost(View card) {
        if (card == null) return;
        try {
            float dp = card.getResources().getDisplayMetrics().density;
            GradientDrawable bg = new GradientDrawable();
            bg.setCornerRadius(20 * dp);
            bg.setColor(GLASS_FILL);
            bg.setStroke(Math.max(1, Math.round(dp)), GLASS_STROKE);
            card.setBackground(bg);
        } catch (RuntimeException ignored) {
        }
    }

    static void bindWeather(View card, Context ctx) {
        bindWeather(card, ctx, Widgets.cachedWeather(ctx));
    }

    static void bindWeather(View card, Context ctx, Weather.Snapshot snap) {
        if (card == null || ctx == null) return;
        try {
            WeatherCard.lockFocus(card);
            frost(card);
            card.setVisibility(View.VISIBLE);
            String place;
            try {
                place = ctx.getString(R.string.weather_place);
            } catch (RuntimeException e) {
                place = "";
            }
            ImageView glyph = card.findViewById(R.id.wxGlyph);
            TextView temp = card.findViewById(R.id.wxTemp);
            TextView condition = card.findViewById(R.id.wxCondition);
            TextView placeView = card.findViewById(R.id.wxPlace);
            TextView hl = card.findViewById(R.id.wxHighLow);
            if (placeView != null) placeView.setText(place);
            if (snap == null) {
                if (glyph != null) {
                    glyph.setImageResource(R.drawable.ic_wx_cloud);
                    glyph.setAlpha(0.45f);
                }
                if (temp != null) temp.setText("—");
                if (condition != null) condition.setText(" ");
                if (hl != null) hl.setText("H —  L —");
                return;
            }
            if (glyph != null) {
                glyph.setAlpha(1f);
                glyph.setImageResource(Weather.iconRes(snap.code, snap.day));
            }
            if (temp != null) temp.setText(snap.tempC + "°");
            if (condition != null) condition.setText(Weather.label(snap.code));
            if (hl != null) hl.setText("H " + snap.highC + "°  L " + snap.lowC + "°");
        } catch (RuntimeException e) {
            card.setVisibility(View.VISIBLE);
        }
    }

    static void bindClockWeather(View card, Weather.Snapshot snap, String place) {
        if (card == null) return;
        try {
            WeatherCard.lockFocus(card);
            frost(card);
            card.setVisibility(View.VISIBLE);
            TextView placeView = card.findViewById(R.id.wxPlace);
            TextView cond = card.findViewById(R.id.wxCondition);
            ImageView glyph = card.findViewById(R.id.wxGlyph);
            TextView temp = card.findViewById(R.id.wxTemp);
            TextView humidity = card.findViewById(R.id.wxHumidity);
            TextView wind = card.findViewById(R.id.wxWind);
            TextView uv = card.findViewById(R.id.wxUv);
            if (placeView != null) placeView.setText(place == null ? "" : place);
            if (snap == null) {
                if (glyph != null) {
                    glyph.setImageResource(R.drawable.ic_wx_cloud);
                    glyph.setAlpha(0.45f);
                }
                if (temp != null) temp.setText("—");
                if (cond != null) cond.setText(" ");
                if (humidity != null) humidity.setText("Humidity — %");
                if (wind != null) wind.setText("Wind — km/h");
                if (uv != null) uv.setText("UV —");
                return;
            }
            if (glyph != null) {
                glyph.setAlpha(1f);
                glyph.setImageResource(Weather.iconRes(snap.code, snap.day));
            }
            if (temp != null) temp.setText(String.valueOf(snap.tempC));
            if (cond != null) {
                String line = Weather.label(snap.code);
                if (snap.feelsLikeC != null) line += " · Feels like " + snap.feelsLikeC + "°";
                cond.setText(line);
            }
            if (humidity != null) {
                humidity.setText(snap.humidityPct == null ? "Humidity — %"
                        : "Humidity " + snap.humidityPct + "%");
            }
            if (wind != null) {
                wind.setText(snap.windKmh == null ? "Wind — km/h"
                        : "Wind " + snap.windKmh + " km/h");
            }
            if (uv != null) {
                uv.setText(snap.uvIndex == null ? "UV —" : "UV " + snap.uvIndex);
            }
        } catch (RuntimeException e) {
            card.setVisibility(View.VISIBLE);
        }
    }

    static void bindClockHours(LinearLayout row, Weather.Snapshot snap) {
        if (row == null) return;
        try {
            WeatherCard.lockFocus(row);
            frost(row);
            row.setVisibility(View.VISIBLE);
            row.removeAllViews();
            Context ctx = row.getContext();
            float dp = ctx.getResources().getDisplayMetrics().density;
            Weather.Hour[] hours = snap == null ? new Weather.Hour[0] : snap.hours;
            int n = 5;
            for (int i = 0; i < n; i++) {
                Weather.Hour h = i < hours.length ? hours[i] : null;
                LinearLayout col = new LinearLayout(ctx);
                col.setOrientation(LinearLayout.VERTICAL);
                col.setGravity(android.view.Gravity.CENTER_HORIZONTAL);
                col.setFocusable(false);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0,
                        LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
                TextView hour = new TextView(ctx);
                hour.setText(h == null ? "—" : hourLabel(h.label));
                hour.setTextColor(0x99FFFFFF);
                hour.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
                hour.setTypeface(font(ctx, R.font.alfie_light));
                hour.setIncludeFontPadding(false);
                ImageView icon = new ImageView(ctx);
                int s = Math.round(18 * dp);
                LinearLayout.LayoutParams ip = new LinearLayout.LayoutParams(s, s);
                ip.topMargin = Math.round(4 * dp);
                icon.setImageResource(h == null ? R.drawable.ic_wx_cloud
                        : Weather.iconRes(h.code, snap == null || snap.day));
                if (h == null) icon.setAlpha(0.4f);
                TextView temp = new TextView(ctx);
                temp.setText(h == null ? "—" : h.tempC + "°");
                temp.setTextColor(0xE6FFFFFF);
                temp.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
                temp.setTypeface(font(ctx, R.font.alfie_light));
                temp.setIncludeFontPadding(false);
                LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                tp.topMargin = Math.round(2 * dp);
                col.addView(hour);
                col.addView(icon, ip);
                col.addView(temp, tp);
                row.addView(col, lp);
            }
        } catch (RuntimeException ignored) {
        }
    }

    private static String hourLabel(String label) {
        if (label == null || label.isEmpty()) return "—";
        if (label.length() == 2) return label + ":00";
        return label;
    }

    static void bindNowPlayingIdle(View card) {
        if (card == null) return;
        frost(card);
        card.setVisibility(View.VISIBLE);
        NowPlayingStrip strip = new NowPlayingStrip(card, new Handler(Looper.getMainLooper()));
        strip.show();
        String idle;
        try {
            idle = card.getResources().getString(R.string.alfie_idle);
        } catch (RuntimeException e) {
            idle = "Nothing playing";
        }
        strip.setText(idle, "");
        strip.setArt(null);
        TextView elapsed = card.findViewById(R.id.npElapsed);
        TextView remain = card.findViewById(R.id.npRemaining);
        if (elapsed != null) {
            elapsed.setText("");
            elapsed.setVisibility(View.INVISIBLE);
        }
        if (remain != null) {
            remain.setText("");
            remain.setVisibility(View.INVISIBLE);
        }
        if (strip.ribbon != null) strip.ribbon.setProgress(-1f);
        View controls = card.findViewById(R.id.npControls);
        if (controls != null) {
            controls.setVisibility(View.VISIBLE);
            controls.setAlpha(0.35f);
        }
        View heart = card.findViewById(R.id.npHeart);
        if (heart != null) {
            heart.setVisibility(View.VISIBLE);
            heart.setAlpha(0.35f);
        }
        View shuffle = card.findViewById(R.id.npShuffle);
        if (shuffle != null) shuffle.setAlpha(0.35f);
        View repeat = card.findViewById(R.id.npRepeat);
        if (repeat != null) repeat.setAlpha(0.35f);
    }

    static void bindNowPlaying(View card, String title, String artist, Bitmap art, long pos, long dur) {
        if (card == null) return;
        boolean empty = title == null || title.isEmpty() || "—".equals(title);
        if (empty) {
            bindNowPlayingIdle(card);
            return;
        }
        card.setVisibility(View.VISIBLE);
        frost(card);
        NowPlayingStrip strip = new NowPlayingStrip(card, new Handler(Looper.getMainLooper()));
        strip.show();
        strip.setText(title, artist == null ? "" : artist);
        strip.setArt(art);
        TextView elapsed = card.findViewById(R.id.npElapsed);
        TextView remain = card.findViewById(R.id.npRemaining);
        if (elapsed != null) elapsed.setVisibility(View.VISIBLE);
        if (remain != null) remain.setVisibility(View.VISIBLE);
        if (dur > 0) strip.setProgress(pos, dur);
        else {
            strip.setProgress(0, 1);
            if (elapsed != null) elapsed.setText("0:00");
            if (remain != null) remain.setText("0:00");
        }
        if (remain != null) {
            remain.setTextColor(0xB3FFFFFF);
            remain.bringToFront();
        }
        View controls = card.findViewById(R.id.npControls);
        if (controls != null) {
            controls.setVisibility(View.VISIBLE);
            controls.setAlpha(1f);
        }
        View heart = card.findViewById(R.id.npHeart);
        if (heart != null) {
            heart.setVisibility(View.VISIBLE);
            heart.setAlpha(1f);
        }
        View shuffle = card.findViewById(R.id.npShuffle);
        if (shuffle != null) shuffle.setAlpha(1f);
        View repeat = card.findViewById(R.id.npRepeat);
        if (repeat != null) repeat.setAlpha(1f);
    }

    static void syncFrom(NowPlaying nowPlaying, View card) {
        if (nowPlaying == null || card == null || !nowPlaying.isShown()) {
            bindNowPlayingIdle(card);
            return;
        }
        View block = nowPlaying.homeBlock();
        if (block == null) {
            bindNowPlayingIdle(card);
            return;
        }
        TextView t = block.findViewById(R.id.npTitle);
        TextView a = block.findViewById(R.id.npArtist);
        ImageView src = block.findViewById(R.id.npArt);
        Bitmap bmp = null;
        if (src != null && src.getDrawable() instanceof android.graphics.drawable.BitmapDrawable) {
            bmp = ((android.graphics.drawable.BitmapDrawable) src.getDrawable()).getBitmap();
        }
        String title = t == null ? "" : String.valueOf(t.getText());
        String artist = a == null ? "" : String.valueOf(a.getText());
        bindNowPlaying(card, title, artist, bmp, 0, 0);
    }

    private static void wireTransport(View card, NowPlaying nowPlaying) {
        if (card == null || nowPlaying == null) return;
        View prev = card.findViewById(R.id.npPrevious);
        View play = card.findViewById(R.id.npPlay);
        View next = card.findViewById(R.id.npNext);
        if (prev != null) prev.setOnClickListener(v -> nowPlaying.stripPrevious());
        if (play != null) play.setOnClickListener(v -> nowPlaying.stripTogglePlay());
        if (next != null) next.setOnClickListener(v -> nowPlaying.stripNext());
    }

    static void bindDock(ViewGroup row, Context ctx) {
        bindDock(row, ctx, true);
    }

    /**
     * requireInstalled false: screenshot/demo of the 7 mock tiles with labels.
     * true: every launchable app, 7 mock slots first, Apps last, saved order restored.
     */
    static void bindDock(ViewGroup row, Context ctx, boolean requireInstalled) {
        if (row == null || ctx == null) return;
        try {
            dockMove = null;
            ignoreOkUp = false;
            dockRow = row;
            dockCtx = ctx;
            dockDp = ctx.getResources().getDisplayMetrics().density;
            List<String> keys = requireInstalled ? orderedPackages(ctx) : stubPackages();
            paintDock(row, ctx, keys, -1);
            View scroll = parentScroll(row);
            if (keys.isEmpty()) {
                row.setVisibility(View.GONE);
                if (scroll != null) scroll.setVisibility(View.GONE);
                return;
            }
            row.setVisibility(View.VISIBLE);
            if (scroll != null) scroll.setVisibility(View.VISIBLE);
        } catch (RuntimeException e) {
            row.setVisibility(View.GONE);
        }
    }

    private static List<String> stubPackages() {
        List<String> keys = new ArrayList<>();
        for (int i = 0; i < GlassProfile.DOCK_SLOTS.length; i++) {
            keys.add(GlassProfile.DOCK_SLOTS[i][0]);
        }
        return keys;
    }

    static List<String> defaultPackages(Context ctx) {
        List<String> installed = WatchNext.launchablePackages(ctx);
        List<String> first = new ArrayList<>();
        List<String> rest = new ArrayList<>(installed);
        for (int i = 0; i < GlassProfile.DOCK_SLOTS.length - 1; i++) {
            String pkg = firstInstalled(ctx, GlassProfile.DOCK_SLOTS[i]);
            if (pkg == null) continue;
            if (!first.contains(pkg)) first.add(pkg);
            rest.remove(pkg);
        }
        rest.remove(APPS_PKG);
        first.addAll(rest);
        if (GlassProfile.installed(ctx.getPackageManager(), APPS_PKG) || installed.contains(APPS_PKG)) {
            first.add(APPS_PKG);
        }
        return first;
    }

    static List<String> orderedPackages(Context ctx) {
        return ReorderModel.restore(loadOrder(ctx), defaultPackages(ctx));
    }

    private static void paintDock(ViewGroup row, Context ctx, List<String> keys, int lifted) {
        row.removeAllViews();
        LayoutInflater inf = LayoutInflater.from(ctx);
        float dp = ctx.getResources().getDisplayMetrics().density;
        float screen = ctx.getResources().getDisplayMetrics().widthPixels;
        int gap = Math.round(10 * dp);
        int side = Math.round(PAD_DP * dp);
        int tw = Math.max(Math.round(120 * dp),
                (int) ((screen - side * 2 - gap * 6) / 7f));
        View first = null;
        for (int i = 0; i < keys.size(); i++) {
            String pkg = keys.get(i);
            View tile = inf.inflate(R.layout.item_alfie_dock, row, false);
            ViewGroup.LayoutParams tlp = tile.getLayoutParams();
            if (tlp == null) {
                tlp = new LinearLayout.LayoutParams(tw, ViewGroup.LayoutParams.WRAP_CONTENT);
            } else {
                tlp.width = tw;
            }
            tile.setLayoutParams(tlp);
            tile.setTag(pkg);
            TextView label = tile.findViewById(R.id.alfieDockLabel);
            ImageView icon = tile.findViewById(R.id.alfieDockIcon);
            int slot = slotIndex(pkg);
            if (label != null) {
                label.setText(tileLabel(ctx, pkg, slot));
                label.setVisibility(View.VISIBLE);
                label.setTextColor(0xCCFFFFFF);
                label.setTypeface(font(ctx, R.font.alfie_light));
            }
            Drawable d = appIcon(ctx, pkg);
            if (icon != null) {
                if (d != null) icon.setImageDrawable(d);
                else icon.setImageDrawable(swatch(SLOT_COLORS[Math.max(0, slot)] , dp));
            }
            boolean on = i == lifted || (lifted < 0 && i == 0);
            glowTile(tile, on, dp);
            liftTile(tile, i == lifted, dp);
            tile.setOnFocusChangeListener((v, has) -> {
                if (dockMove != null && dockMove.carrying()) return;
                glowTile(v, has, dp);
                if (has) {
                    View scroll = parentScroll(row);
                    if (scroll instanceof HorizontalScrollView) {
                        int left = v.getLeft() - Math.round(24 * dp);
                        ((HorizontalScrollView) scroll).smoothScrollTo(Math.max(0, left), 0);
                    }
                }
            });
            final String launch = pkg;
            tile.setOnClickListener(v -> {
                if (dockMove != null && dockMove.carrying()) {
                    dropDock();
                    return;
                }
                openPkg(ctx, launch);
            });
            tile.setLongClickable(true);
            final int index = i;
            tile.setOnLongClickListener(v -> {
                pickUpDock(index);
                return true;
            });
            row.addView(tile);
            if (first == null) first = tile;
        }
        if (row.getChildCount() == 0) return;
        View last = row.getChildAt(row.getChildCount() - 1);
        if (last != null && last.getLayoutParams() instanceof ViewGroup.MarginLayoutParams) {
            ((ViewGroup.MarginLayoutParams) last.getLayoutParams()).setMarginEnd(0);
        }
        if (lifted >= 0 && lifted < row.getChildCount()) {
            row.getChildAt(lifted).requestFocus();
        } else if (first != null) {
            first.requestFocus();
            glowTile(first, true, dp);
        }
    }

    static boolean pickUpDock(int index) {
        if (dockRow == null || dockCtx == null) return false;
        List<String> keys = packagesOf(dockRow);
        if (index < 0 || index >= keys.size()) return false;
        dockMove = new ReorderModel(keys, keys.size(), false, true);
        if (!dockMove.pickUp(index)) return false;
        ignoreOkUp = true;
        paintDock(dockRow, dockCtx, dockMove.keys(), index);
        return true;
    }

    static boolean carrying() {
        return dockMove != null && dockMove.carrying();
    }

    /** Long-press reorder: L/R move, OK or Back drop and save. True when consumed. */
    static boolean onKey(KeyEvent event) {
        if (dockMove == null || !dockMove.carrying() || event == null) return false;
        int code = event.getKeyCode();
        boolean down = event.getAction() == KeyEvent.ACTION_DOWN;
        boolean ok = code == KeyEvent.KEYCODE_DPAD_CENTER || code == KeyEvent.KEYCODE_ENTER
                || code == KeyEvent.KEYCODE_NUMPAD_ENTER;
        boolean back = code == KeyEvent.KEYCODE_BACK || code == KeyEvent.KEYCODE_ESCAPE;
        if (code == KeyEvent.KEYCODE_DPAD_LEFT || code == KeyEvent.KEYCODE_DPAD_RIGHT) {
            if (down) {
                int dir = code == KeyEvent.KEYCODE_DPAD_LEFT ? ReorderModel.LEFT : ReorderModel.RIGHT;
                int to = dockMove.nudge(dir);
                paintDock(dockRow, dockCtx, dockMove.keys(), to);
            }
            return true;
        }
        if (ok) {
            if (down) {
                if (!ignoreOkUp) dropDock();
            } else {
                ignoreOkUp = false;
            }
            return true;
        }
        if (back) {
            if (down) dropDock();
            return true;
        }
        return false;
    }

    static void dropDock() {
        if (dockMove == null) return;
        List<String> keys = new ArrayList<>(dockMove.keys());
        dockMove.drop();
        dockMove = null;
        ignoreOkUp = false;
        if (dockCtx != null) saveOrder(dockCtx, keys);
        if (dockRow != null && dockCtx != null) {
            paintDock(dockRow, dockCtx, keys, -1);
        }
    }

    static List<String> packagesOf(ViewGroup row) {
        List<String> out = new ArrayList<>();
        if (row == null) return out;
        for (int i = 0; i < row.getChildCount(); i++) {
            Object tag = row.getChildAt(i).getTag();
            if (tag instanceof String) out.add((String) tag);
        }
        return out;
    }

    private static void liftTile(View tile, boolean on, float dp) {
        tile.setTranslationY(on ? -16 * dp : 0f);
        tile.setScaleX(on ? 1.12f : 1f);
        tile.setScaleY(on ? 1.12f : 1f);
        glowTile(tile, on, dp);
    }

    private static View parentScroll(View row) {
        android.view.ViewParent p = row.getParent();
        return p instanceof HorizontalScrollView ? (View) p : null;
    }

    private static int slotIndex(String pkg) {
        if (pkg == null) return 0;
        for (int i = 0; i < GlassProfile.DOCK_SLOTS.length; i++) {
            for (String p : GlassProfile.DOCK_SLOTS[i]) {
                if (pkg.equals(p)) return i;
            }
        }
        return SLOT_COLORS.length - 1;
    }

    private static String tileLabel(Context ctx, String pkg, int slot) {
        if (slot >= 0 && slot < SLOT_LABELS.length && isSlotPkg(pkg, slot)) {
            return SLOT_LABELS[slot];
        }
        try {
            CharSequence name = ctx.getPackageManager().getApplicationLabel(
                    ctx.getPackageManager().getApplicationInfo(pkg, 0));
            if (name != null && name.length() > 0) return name.toString();
        } catch (PackageManager.NameNotFoundException | RuntimeException ignored) {
        }
        return SLOT_LABELS[Math.max(0, Math.min(slot, SLOT_LABELS.length - 1))];
    }

    private static boolean isSlotPkg(String pkg, int slot) {
        for (String p : GlassProfile.DOCK_SLOTS[slot]) {
            if (p.equals(pkg)) return true;
        }
        return false;
    }

    private static List<String> loadOrder(Context ctx) {
        List<String> out = new ArrayList<>();
        try {
            String raw = ctx.getSharedPreferences(DOCK_PREFS, Context.MODE_PRIVATE)
                    .getString(DOCK_KEY, "");
            if (raw == null || raw.isEmpty()) return out;
            for (String p : raw.split(",")) {
                if (!p.isEmpty() && !out.contains(p)) out.add(p);
            }
        } catch (RuntimeException ignored) {
        }
        return out;
    }

    static void saveOrder(Context ctx, List<String> keys) {
        if (ctx == null || keys == null) return;
        StringBuilder sb = new StringBuilder();
        for (String k : keys) {
            if (k == null || k.isEmpty()) continue;
            if (sb.length() > 0) sb.append(',');
            sb.append(k);
        }
        ctx.getSharedPreferences(DOCK_PREFS, Context.MODE_PRIVATE).edit()
                .putString(DOCK_KEY, sb.toString()).apply();
    }

    private static void glowTile(View tile, boolean on, float dp) {
        View card = tile.findViewById(R.id.alfieDockCard);
        if (card == null) card = tile;
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(16 * dp);
        g.setColor(GLASS_FILL);
        int stroke = on ? Math.max(3, Math.round(3 * dp)) : Math.max(1, Math.round(dp));
        g.setStroke(stroke, on ? GLASS_STROKE_FOCUS : GLASS_STROKE);
        card.setBackground(g);
    }

    private static GradientDrawable swatch(int color, float dp) {
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.OVAL);
        g.setColor(color);
        g.setSize(Math.round(44 * dp), Math.round(44 * dp));
        return g;
    }

    static void bindContinue(ViewGroup row, Context ctx) {
        bindContinue(row, ctx, WatchNext.load(ctx, CONTINUE_MAX));
    }

    static void bindContinue(ViewGroup row, Context ctx, java.util.List<WatchNext.Item> items) {
        if (row == null || ctx == null) return;
        try {
            TextView title = row.findViewById(R.id.alfieContinueTitle);
            LinearLayout track = row.findViewById(R.id.alfieContinueTrack);
            if (track == null) {
                row.setVisibility(View.GONE);
                return;
            }
            track.removeAllViews();
            java.util.List<WatchNext.Item> list = items;
            if (list == null || list.isEmpty()) {
                list = WatchNext.load(ctx, CONTINUE_MAX);
            }
            if (list == null) list = new java.util.ArrayList<>();
            int path = continuePath(list);
            if (title != null) {
                title.setText(path == WatchNext.WATCH_NEXT ? R.string.alfie_continue : R.string.alfie_recent);
            }
            LayoutInflater inf = LayoutInflater.from(ctx);
            float dp = ctx.getResources().getDisplayMetrics().density;
            for (WatchNext.Item item : list) {
                View card = inf.inflate(R.layout.item_alfie_continue, track, false);
                TextView name = card.findViewById(R.id.alfieItemTitle);
                TextView episode = card.findViewById(R.id.alfieItemEpisode);
                ImageView poster = card.findViewById(R.id.alfieItemPoster);
                View bar = card.findViewById(R.id.alfieItemProgress);
                if (name != null) name.setText(item.title);
                if (episode != null) {
                    episode.setText(item.episode == null || item.episode.isEmpty() ? " " : item.episode);
                }
                if (poster != null) {
                    boolean drawn = false;
                    android.net.Uri uri = WatchNext.poster(item);
                    String scheme = uri == null ? null : uri.getScheme();
                    if (uri != null && "android.resource".equals(scheme)) {
                        drawn = setResourcePoster(poster, uri);
                    } else if (uri != null && ("content".equals(scheme) || "file".equals(scheme))) {
                        poster.setImageURI(uri);
                        drawn = true;
                    }
                    if (!drawn) {
                        Drawable icon = appIcon(ctx, item.pkg);
                        if (icon != null) {
                            poster.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
                            poster.setImageDrawable(icon);
                        }
                    }
                }
                frost(card);
                if (bar != null) {
                    float p = item.progress();
                    if (p < 0f) {
                        bar.setVisibility(View.INVISIBLE);
                    } else {
                        bar.setVisibility(View.VISIBLE);
                        ViewGroup.LayoutParams lp = bar.getLayoutParams();
                        int full = Math.round(144 * dp);
                        lp.width = Math.max(Math.round(8 * dp), Math.round(full * p));
                        bar.setLayoutParams(lp);
                    }
                }
                card.setOnClickListener(v -> open(ctx, item));
                track.addView(card);
            }
            row.setVisibility(View.VISIBLE);
        } catch (RuntimeException e) {
            row.setVisibility(View.VISIBLE);
        }
    }

    private static boolean setResourcePoster(ImageView poster, android.net.Uri uri) {
        try {
            String last = uri.getLastPathSegment();
            if (last == null) return false;
            int id = Integer.parseInt(last);
            poster.setImageResource(id);
            return true;
        } catch (RuntimeException e) {
            return false;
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

    private static void openPkg(Context ctx, String pkg) {
        if (pkg == null) return;
        try {
            Intent i = ctx.getPackageManager().getLeanbackLaunchIntentForPackage(pkg);
            if (i == null) i = ctx.getPackageManager().getLaunchIntentForPackage(pkg);
            if (i == null) return;
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            ctx.startActivity(i);
            LastOpened.record(ctx, pkg);
        } catch (RuntimeException ignored) {
        }
    }

    private static String firstInstalled(Context ctx, String[] slot) {
        PackageManager pm = ctx.getPackageManager();
        for (String pkg : slot) {
            if (GlassProfile.installed(pm, pkg)) return pkg;
        }
        return null;
    }

    private static Drawable appIcon(Context ctx, String pkg) {
        if (pkg == null || pkg.isEmpty()) return null;
        try {
            return ctx.getPackageManager().getApplicationIcon(pkg);
        } catch (PackageManager.NameNotFoundException | RuntimeException e) {
            return null;
        }
    }

    /** Existing Glass top-right icons. No mock row. */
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
            g.setColor(GLASS_FILL);
            g.setStroke(Math.max(1, Math.round(dp)), GLASS_STROKE);
            b.setBackground(g);
        }
    }
}
