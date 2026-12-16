package com.gathin.tvhome;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Outline;
import android.graphics.Rect;
import android.graphics.PorterDuff;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.util.Log;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextClock;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;

/**
 * Shared HUD bind helpers (weather, dock, Continue Watching, All Apps). Fan / living /
 * Alfie Home call {@link FanHome#apply}; {@link #apply} is the older bedroom column.
 */
final class AlfieHome {

    static final String DATE_FORMAT = "EEE, d MMM yyyy";
    static final int CONTINUE_MAX = 6;
    static final int PAD_DP = 20;
    /** Home clock; the 76sp Round 23 size pushed Continue Watching off a 1080p screen. */
    static final float CLOCK_SP = 42f;
    /** Lock-screen stacked hour/minute; 136sp crowded the weather/Now Playing stack. */
    static final float CLOCK_LOCK_SP = 102f;
    /** Visual gap between hour and minute, as a fraction of digit size (~12–16%). */
    static final float CLOCK_DIGIT_GAP = 0.14f;
    /** Visual gap between the minute row and the tracked date line. */
    static final float CLOCK_DATE_GAP_DP = 20f;
    static final int DOCK_TILE_MIN_DP = 76;
    static final int DOCK_ICON_DP = 32;
    static final float DATE_SP = 12f;
    static final String NP_TAG = "GlassNP";
    /** Last compact-NP GlassNP line (control mode / playback icon / dpad), for tests. */
    static String lastNpLog = "";
    /** Who consumed the last watched NP D-pad key: clampNpEnd, onHomeNavKey, guard, … */
    static String lastNpConsumer = "";
    private static View lastNpButton;
    private static boolean npFocusRestoring;
    /** Weather + now-playing column, at most ~45% so the waves stay on the right. */
    static final float COLUMN_FRACTION = 0.42f;
    static final String[] SLOT_LABELS = {
            "Netflix", "YouTube", "Disney+", "HBO Max", "Prime Video", "bilibili", "Apps"
    };
    static final String DOCK_PREFS = "alfie_dock_order";
    static final String DOCK_KEY = "pins";
    static final String DOCK_SAVED = "saved";
    static final String BILI_ENSURED = "bili_ensured";
    static final String APPS_KEY = "alfie.apps";
    static final String MENU_TAG = "alfieDockMenu";
    /** adb: {@code logcat -s GlassApps} — launch/uninstall resolve path. */
    static final String APPS_LOG = "GlassApps";
    /** Tests: {@code leanback}, {@code launcher}, {@code none}, {@code delete}, {@code details}. */
    static String lastAppsVia = "";
    private static final String APPS_PKG = "com.android.vending";
    /** Dark smoky glass: #0E1116 at ~80% alpha, 1dp white ~12%. */
    static final int GLASS_FILL = 0xCC0E1116;
    static final int GLASS_STROKE = 0x1FFFFFFF;
    static final int GLASS_STROKE_FOCUS = 0xE6FFFFFF;
    /** Medium grey Play/Pause disc so the white focus ring reads against it. */
    static final int NP_PLAY_DISC = 0xFF555B66;
    /** Continue Watching card outline. Inner poster radius is this minus {@link #CONTINUE_PAD_DP}. */
    static final float CARD_RADIUS_DP = 20f;
    static final float CONTINUE_PAD_DP = 8f;
    static final float POSTER_RADIUS_DP = CARD_RADIUS_DP - CONTINUE_PAD_DP;

    private static ReorderModel dockMove;
    private static ViewGroup dockRow;
    private static float dockDp;
    private static Context dockCtx;
    /** The OK-up that ends a long-press must not drop the tile. */
    private static boolean ignoreOkUp;
    private static View menuHost;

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
                clock.setTextSize(TypedValue.COMPLEX_UNIT_SP, CLOCK_SP);
                clock.setLetterSpacing(-0.04f);
                clock.setTypeface(font(activity, R.font.alfie_thin));
                clock.setTextColor(0xE6FFFFFF);
                flushStart(clock);
            }
            TextClock date = root.findViewById(R.id.date);
            if (date != null) {
                date.setFormat12Hour(DATE_FORMAT);
                date.setFormat24Hour(DATE_FORMAT);
                date.setTextSize(TypedValue.COMPLEX_UNIT_SP, DATE_SP);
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
                sizeColumn(column, activity.getResources().getDisplayMetrics());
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
            wireTopFocus(root);
            View dock = root.findViewById(R.id.alfieDock);
            if (dock instanceof ViewGroup) bindDock((ViewGroup) dock, activity, true);
            View continueRow = root.findViewById(R.id.alfieContinue);
            if (continueRow instanceof ViewGroup) bindContinue((ViewGroup) continueRow, activity);
        } catch (RuntimeException ignored) {
        }
    }

    static void sizeColumn(View column, android.util.DisplayMetrics dm) {
        if (column == null || dm == null) return;
        ViewGroup.LayoutParams lp = column.getLayoutParams();
        if (lp == null) return;
        lp.width = Math.round(dm.widthPixels * COLUMN_FRACTION);
        column.setLayoutParams(lp);
    }

    private static void flushStart(View v) {
        View cur = v;
        for (int i = 0; i < 4 && cur != null; i++) {
            if (cur.getLayoutParams() instanceof ViewGroup.MarginLayoutParams) {
                ((ViewGroup.MarginLayoutParams) cur.getLayoutParams()).setMarginStart(0);
            }
            if (!(cur.getParent() instanceof View)) break;
            View parent = (View) cur.getParent();
            if (parent.getId() == R.id.leftBlock || parent.getId() == R.id.homeContent) break;
            cur = parent;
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
        paintGlass(card, false);
    }

    /** Dock-matching white ring while the compact Home NP card itself is focused. */
    static void paintNpCard(View card, boolean focused) {
        paintGlass(card, focused && homeCompactNp(card));
    }

    /** Home compact Now Playing (`now_playing_alfie_home`). Clock lock NP is `npBlock`. */
    static boolean homeCompactNp(View card) {
        return card != null && card.getId() == R.id.npBlockAlfie;
    }

    private static void paintGlass(View card, boolean focused) {
        if (card == null) return;
        if (FanHome.hudNpChrome(card.getContext()) && homeCompactNp(card)) {
            FanHome.paintNpFocus(card, focused);
            return;
        }
        if (FanHome.themed(card.getContext())) {
            FanHome.applyGlass(card, focused);
            return;
        }
        try {
            float dp = card.getResources().getDisplayMetrics().density;
            GradientDrawable bg = new GradientDrawable();
            bg.setCornerRadius(CARD_RADIUS_DP * dp);
            bg.setColor(GLASS_FILL);
            int stroke = focused ? Math.max(3, Math.round(3 * dp)) : Math.max(1, Math.round(dp));
            bg.setStroke(stroke, focused ? GLASS_STROKE_FOCUS : GLASS_STROKE);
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
                bindUvAqi(card, "");
                return;
            }
            if (glyph != null) {
                glyph.setAlpha(1f);
                glyph.setImageResource(Weather.iconRes(snap.code, snap.day));
            }
            if (temp != null) temp.setText(snap.tempC + "°C");
            if (condition != null) condition.setText(Weather.label(snap.code));
            if (hl != null) hl.setText("H: " + snap.highC + "°C  L: " + snap.lowC + "°C");
            bindUvAqi(card, Weather.uvAqiLine(snap));
        } catch (RuntimeException e) {
            card.setVisibility(View.VISIBLE);
        }
    }

    private static void bindUvAqi(View card, String line) {
        TextView uv = card.findViewById(R.id.wxUvAqi);
        if (uv == null) return;
        if (line == null || line.isEmpty()) {
            uv.setText("");
            uv.setVisibility(View.GONE);
            return;
        }
        uv.setText(line);
        uv.setVisibility(View.VISIBLE);
    }

    static void bindClockWeather(View card, Weather.Snapshot snap, String place) {
        if (card == null) return;
        bindWeather(card, card.getContext(), snap);
        TextView placeView = card.findViewById(R.id.wxPlace);
        if (placeView != null && place != null) placeView.setText(place);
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

    static void bindNowPlayingDenied(View card) {
        bindNowPlayingMessage(card, R.string.alfie_allow_access, "Allow access");
    }

    static void bindNowPlayingIdle(View card) {
        bindNowPlayingMessage(card, R.string.alfie_idle, "Nothing playing");
    }

    private static void bindNowPlayingMessage(View card, int stringId, String fallback) {
        if (card == null) return;
        card.setVisibility(View.VISIBLE);
        if (homeCompactNp(card)) {
            exitNpControl(card);
            paintNpCard(card, card.hasFocus() && !npInControl(card));
            styleNpControls(card, false);
        } else {
            WeatherCard.lockFocus(card);
            frost(card);
        }
        NowPlayingStrip strip = new NowPlayingStrip(card, new Handler(Looper.getMainLooper()));
        strip.show();
        String idle;
        try {
            idle = card.getResources().getString(stringId);
        } catch (RuntimeException e) {
            idle = fallback;
        }
        strip.setText(idle, "");
        strip.setArt(null);
        setNowPlayingChrome(card, false);
        TextView elapsed = card.findViewById(R.id.npElapsed);
        TextView remain = card.findViewById(R.id.npRemaining);
        if (elapsed != null) {
            elapsed.setText("");
            elapsed.setVisibility(View.GONE);
        }
        if (remain != null) {
            remain.setText("");
            remain.setVisibility(View.GONE);
        }
        if (strip.ribbon != null) strip.ribbon.setProgress(-1f);
    }

    static void bindNowPlaying(View card, String title, String artist, Bitmap art, long pos, long dur) {
        bindNowPlaying(card, title, artist, art, pos, dur, true);
    }

    static void bindNowPlaying(View card, String title, String artist, Bitmap art, long pos, long dur,
            boolean playing) {
        if (card == null) return;
        boolean empty = title == null || title.isEmpty() || "—".equals(title);
        if (empty) {
            bindNowPlayingIdle(card);
            return;
        }
        card.setVisibility(View.VISIBLE);
        if (homeCompactNp(card)) {
            paintNpCard(card, card.hasFocus() && !npInControl(card));
            styleNpControls(card, playing);
        } else {
            WeatherCard.lockFocus(card);
            frost(card);
        }
        setNowPlayingChrome(card, true);
        NowPlayingStrip strip = new NowPlayingStrip(card, new Handler(Looper.getMainLooper()));
        strip.show();
        strip.setText(title, artist == null ? "" : artist);
        strip.setArt(art);
        TextView elapsed = card.findViewById(R.id.npElapsed);
        TextView remain = card.findViewById(R.id.npRemaining);
        boolean combine = card.findViewById(R.id.npLabel) != null;
        if (elapsed != null) elapsed.setVisibility(View.VISIBLE);
        if (dur > 0) {
            strip.setProgress(pos, dur);
            if (combine && elapsed != null) {
                elapsed.setText(NowPlayingStrip.clock(pos) + " / " + NowPlayingStrip.clock(dur));
            }
        } else {
            strip.setProgress(0, 1);
            if (elapsed != null) elapsed.setText(combine ? "0:00 / 0:00" : "0:00");
            if (remain != null && !combine) remain.setText("0:00");
        }
        if (remain != null) {
            remain.setVisibility(combine ? View.GONE : View.VISIBLE);
            if (!combine) {
                remain.setTextColor(0xB3FFFFFF);
                remain.bringToFront();
            }
        }
        View controls = card.findViewById(R.id.npControls);
        if (controls != null) {
            controls.setVisibility(View.VISIBLE);
            controls.setAlpha(1f);
        }
        View shuffle = card.findViewById(R.id.npShuffle);
        if (shuffle != null) shuffle.setAlpha(1f);
        View repeat = card.findViewById(R.id.npRepeat);
        if (repeat != null) repeat.setAlpha(1f);
        if (FanHome.themed(card.getContext())) {
            FanHome.stackFanTransport(card, card.getResources().getDisplayMetrics().density);
        }
        if (homeCompactNp(card)) prepareNpFocus(card);
    }

    /** Playing: thumb, title, slim controls. Idle: one line of copy, no chrome. */
    static void setNowPlayingChrome(View card, boolean playing) {
        if (card == null) return;
        int vis = playing ? View.VISIBLE : View.GONE;
        View art = card.findViewById(R.id.npArt);
        if (art != null) art.setVisibility(vis);
        View label = card.findViewById(R.id.npLabel);
        if (label != null) label.setVisibility(vis);
        View artist = card.findViewById(R.id.npArtist);
        if (artist != null && !playing) artist.setVisibility(View.GONE);
        View ribbon = card.findViewById(R.id.npRibbonFrame);
        if (ribbon != null) ribbon.setVisibility(vis);
        View controls = card.findViewById(R.id.npControls);
        if (controls != null) {
            controls.setVisibility(vis);
            controls.setAlpha(playing ? 1f : 0f);
        }
        View heart = card.findViewById(R.id.npHeart);
        if (heart != null) heart.setVisibility(View.GONE);
        int padH = Math.round((playing ? 10 : 12) * card.getResources().getDisplayMetrics().density);
        int padV = Math.round((playing ? 6 : 5) * card.getResources().getDisplayMetrics().density);
        card.setPaddingRelative(padH, padV, padH, padV);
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

    /** Thin white prev/next; grey Play/Pause disc with a white glyph so the focus ring reads. */
    private static void styleNpControls(View card) {
        styleNpControls(card, true);
    }

    private static void styleNpControls(View card, boolean playing) {
        if (card == null) return;
        if (homeCompactNp(card)) prepareNpFocus(card);
        else WeatherCard.lockFocus(card);
        float dp = card.getResources().getDisplayMetrics().density;
        int[] thin = {R.id.npShuffle, R.id.npPrevious, R.id.npNext, R.id.npRepeat, R.id.npHeart};
        for (int id : thin) {
            View v = card.findViewById(id);
            if (v == null) continue;
            v.setBackground(null);
            v.setOnFocusChangeListener((b, has) -> {
                if (!has) {
                    b.setBackground(null);
                    return;
                }
                GradientDrawable g = new GradientDrawable();
                g.setShape(GradientDrawable.OVAL);
                g.setColor(0x00000000);
                g.setStroke(Math.max(2, Math.round(2 * dp)), 0xCCFFFFFF);
                b.setBackground(g);
            });
        }
        setNpPlaying(card, playing, playing ? android.media.session.PlaybackState.STATE_PLAYING
                : android.media.session.PlaybackState.STATE_PAUSED);
    }

    /**
     * Play/pause glyph from {@link android.media.session.PlaybackState}: pause while
     * playing/buffering, play when paused/stopped/none.
     */
    static void setNpPlaying(View card, boolean playing, int state) {
        if (card == null) return;
        View play = card.findViewById(R.id.npPlay);
        if (play == null) return;
        play.setTag(R.id.npPlay, playing);
        play.setOnFocusChangeListener((b, has) -> {
            boolean p = Boolean.TRUE.equals(b.getTag(R.id.npPlay));
            paintPlayButton(b, p, has);
        });
        paintPlayButton(play, playing, play.hasFocus());
        npLog("state=" + MediaTransport.stateLabel(state) + " icon=" + (playing ? "pause" : "play"));
    }

    /** Grey disc with a centred white pause (playing) or play (idle) glyph. Not a tinted compound drawable. */
    private static void paintPlayButton(View play, boolean playing, boolean focused) {
        if (play == null) return;
        float dp = play.getResources().getDisplayMetrics().density;
        int s = Math.round(26 * dp);
        GradientDrawable oval = new GradientDrawable();
        oval.setShape(GradientDrawable.OVAL);
        oval.setColor(NP_PLAY_DISC);
        oval.setSize(s, s);
        if (focused) oval.setStroke(Math.max(3, Math.round(3 * dp)), GLASS_STROKE_FOCUS);
        Drawable glyph = null;
        try {
            glyph = play.getContext().getDrawable(
                    playing ? R.drawable.ic_alfie_pause_dark : R.drawable.ic_alfie_play_dark);
        } catch (RuntimeException ignored) {
        }
        try {
            play.setContentDescription(play.getResources().getString(
                    playing ? R.string.now_playing_pause : R.string.now_playing_play));
        } catch (RuntimeException e) {
            play.setContentDescription(playing ? "Pause" : "Play");
        }
        if (glyph != null) {
            glyph = glyph.mutate();
            glyph.setColorFilter(0xFFFFFFFF, PorterDuff.Mode.SRC_IN);
        }
        Drawable bg;
        if (glyph == null) {
            bg = oval;
        } else {
            LayerDrawable layer = new LayerDrawable(new Drawable[]{oval, glyph});
            layer.setLayerGravity(1, Gravity.CENTER);
            int inset = Math.round(9 * dp);
            layer.setLayerInset(1, inset, inset, inset, inset);
            bg = layer;
        }
        play.setBackground(bg);
        if (play instanceof TextView) {
            TextView tv = (TextView) play;
            tv.setCompoundDrawablesRelativeWithIntrinsicBounds(0, 0, 0, 0);
            tv.setCompoundDrawableTintList(null);
        }
    }

    static void wireTransport(View card, NowPlaying nowPlaying) {
        if (card == null || nowPlaying == null) return;
        prepareNpFocus(card);
        View prev = card.findViewById(R.id.npPrevious);
        View play = card.findViewById(R.id.npPlay);
        View next = card.findViewById(R.id.npNext);
        if (prev != null) prev.setOnClickListener(v -> nowPlaying.stripPrevious());
        if (play != null) play.setOnClickListener(v -> nowPlaying.stripTogglePlay());
        if (next != null) next.setOnClickListener(v -> nowPlaying.stripNext());
        wireRibbonSeek(card, nowPlaying);
    }

    /**
     * Compact NP card is one Home D-pad item. Inner prev / play / next / seeker
     * become focusable only in control mode (OK to enter, Back to leave).
     */
    static void prepareNpFocus(View card) {
        if (card == null) return;
        if (!homeCompactNp(card)) {
            WeatherCard.lockFocus(card);
            frost(card);
            return;
        }
        card.setFocusable(true);
        card.setFocusableInTouchMode(true);
        card.setClickable(true);
        card.setDefaultFocusHighlightEnabled(false);
        card.setOnFocusChangeListener((v, has) -> paintNpCard(v, has && !npInControl(v)));
        paintNpCard(card, card.hasFocus() && !npInControl(card));
        View prev = card.findViewById(R.id.npPrevious);
        View play = card.findViewById(R.id.npPlay);
        View next = card.findViewById(R.id.npNext);
        View ribbon = card.findViewById(R.id.npRibbon);
        View[] row = {prev, play, next, ribbon};
        for (View v : row) {
            if (v == null) continue;
            if (v != ribbon) v.setClickable(true);
            v.setDefaultFocusHighlightEnabled(false);
            if (v.getId() == View.NO_ID) v.setId(View.generateViewId());
        }
        if (prev != null && play != null) {
            prev.setNextFocusRightId(idOf(play));
            play.setNextFocusLeftId(idOf(prev));
        }
        if (play != null && next != null) {
            play.setNextFocusRightId(idOf(next));
            next.setNextFocusLeftId(idOf(play));
        }
        if (FanHome.hudNpChrome(card.getContext())) {
            if (prev != null) prev.setNextFocusLeftId(idOf(prev));
            if (next != null) next.setNextFocusRightId(idOf(next));
            wireNpEndClamp(prev, next);
        }
        applyNpControlMode(card, npInControl(card));
    }

    static boolean npInControl(View card) {
        return card != null && Boolean.TRUE.equals(card.getTag(R.id.npControls));
    }

    static boolean enterNpControl(View card) {
        if (card == null) return false;
        View controls = card.findViewById(R.id.npControls);
        if (controls != null && controls.getVisibility() != View.VISIBLE) return false;
        applyNpControlMode(card, true);
        View play = card.findViewById(R.id.npPlay);
        if (play != null) play.requestFocus();
        npLog("control=enter");
        return true;
    }

    static boolean exitNpControl(View card) {
        if (card == null) return false;
        boolean was = npInControl(card);
        applyNpControlMode(card, false);
        lastNpButton = null;
        if (homeCompactNp(card)) card.requestFocus();
        if (was) npLog("control=exit");
        return was;
    }

    private static void applyNpControlMode(View card, boolean on) {
        if (card == null) return;
        card.setTag(R.id.npControls, on);
        if (card instanceof ViewGroup) {
            ((ViewGroup) card).setDescendantFocusability(
                    on ? ViewGroup.FOCUS_AFTER_DESCENDANTS : ViewGroup.FOCUS_BLOCK_DESCENDANTS);
        }
        View prev = card.findViewById(R.id.npPrevious);
        View play = card.findViewById(R.id.npPlay);
        View next = card.findViewById(R.id.npNext);
        View ribbon = card.findViewById(R.id.npRibbon);
        for (View v : new View[] {prev, play, next, ribbon}) {
            if (v == null) continue;
            v.setFocusable(on);
            v.setFocusableInTouchMode(on);
        }
        card.setFocusable(true);
        card.setFocusableInTouchMode(true);
        paintNpCard(card, !on && card.hasFocus());
    }

    private static void npLog(String line) {
        lastNpLog = line;
        Log.i(NP_TAG, line);
    }

    /**
     * LEFT on compact Previous / RIGHT on compact Next: consume DOWN, UP and
     * repeats on the focused instance so FocusFinder cannot jump to the hidden
     * default Now Playing strip (same {@code npPrevious}/{@code npNext} ids) or
     * the card (no ring in control mode). Fan and Alfie only.
     */
    static boolean clampNpEndKey(View focus, KeyEvent event) {
        if (focus == null || event == null) return false;
        if (!FanHome.hudNpChrome(focus.getContext()) || !inNowPlaying(focus)) return false;
        int code = event.getKeyCode();
        int action = event.getAction();
        if (action != KeyEvent.ACTION_DOWN && action != KeyEvent.ACTION_UP) return false;
        boolean end = (focus.getId() == R.id.npPrevious && code == KeyEvent.KEYCODE_DPAD_LEFT)
                || (focus.getId() == R.id.npNext && code == KeyEvent.KEYCODE_DPAD_RIGHT);
        if (!end) return false;
        if (!focus.hasFocus()) focus.requestFocus();
        lastNpButton = focus;
        lastNpConsumer = "clampNpEnd";
        return true;
    }

    static void logNpDpad(KeyEvent event, View before, View after, String who) {
        if (event == null) return;
        String line = "dpad key=" + KeyEvent.keyCodeToString(event.getKeyCode())
                + " action=" + npActionName(event.getAction())
                + " repeat=" + event.getRepeatCount()
                + " before=" + npViewName(before)
                + " after=" + npViewName(after)
                + " consumed=" + (who == null ? "none" : who);
        npLog(line);
        lastNpConsumer = who == null ? "" : who;
    }

    static void onGlobalNpFocus(View oldF, View newF) {
        Context ctx = newF != null ? newF.getContext() : (oldF != null ? oldF.getContext() : null);
        if (!FanHome.hudNpChrome(ctx)) return;
        if (newF != null && inNowPlaying(newF) && isNpControlId(newF)
                && newF.getVisibility() == View.VISIBLE && newF.getAlpha() > 0f) {
            lastNpButton = newF;
            return;
        }
        if (npFocusRestoring) return;
        boolean hidden = npViewHidden(newF);
        boolean cardInControl = newF != null && newF.getId() == R.id.npBlockAlfie && npInControl(newF);
        if (newF == null || (!hidden && !cardInControl)) return;
        View restore = lastNpButton;
        View card = npCard(restore != null ? restore : oldF);
        if (!npInControl(card)) return;
        if (!npRestoreOk(restore)) restore = visibleNpButton(card);
        if (restore == null || restore == newF) return;
        npFocusRestoring = true;
        npLog("guard hidden=" + npViewName(newF) + " restore=" + npViewName(restore)
                + (cardInControl ? " reason=card-in-control" : " reason=not-shown"));
        lastNpConsumer = "guard";
        newF.clearFocus();
        restore.requestFocus();
        npFocusRestoring = false;
    }

    private static void wireNpEndClamp(View prev, View next) {
        if (prev != null) {
            prev.setOnKeyListener((v, code, event) -> clampNpEndKey(v, event));
        }
        if (next != null) {
            next.setOnKeyListener((v, code, event) -> clampNpEndKey(v, event));
        }
    }

    private static boolean npEndClampDir(View focus, int dir) {
        if (focus == null || !FanHome.hudNpChrome(focus.getContext()) || !inNowPlaying(focus)) {
            return false;
        }
        int id = focus.getId();
        return (dir == View.FOCUS_LEFT && id == R.id.npPrevious)
                || (dir == View.FOCUS_RIGHT && id == R.id.npNext);
    }

    private static boolean isNpControlId(View v) {
        if (v == null) return false;
        int id = v.getId();
        return id == R.id.npPrevious || id == R.id.npPlay || id == R.id.npNext
                || id == R.id.npRibbon || id == R.id.npRibbonFrame;
    }

    static boolean npViewHidden(View v) {
        if (v == null) return true;
        if (v.getVisibility() != View.VISIBLE) return true;
        if (v.getAlpha() <= 0f) return true;
        if (v.getWidth() <= 0 || v.getHeight() <= 0) return true;
        for (View p = v; p != null; ) {
            if (p.getVisibility() != View.VISIBLE) return true;
            if (!(p.getParent() instanceof View)) break;
            p = (View) p.getParent();
        }
        Rect r = new Rect();
        if (v.isAttachedToWindow() && !v.getGlobalVisibleRect(r)) return true;
        return r.width() < 0 || r.height() < 0;
    }

    private static boolean npRestoreOk(View v) {
        return v != null && v.isFocusable() && v.getVisibility() == View.VISIBLE && v.getAlpha() > 0f;
    }

    private static View visibleNpButton(View card) {
        if (card == null) return null;
        for (int id : new int[] {R.id.npPlay, R.id.npPrevious, R.id.npNext, R.id.npRibbon}) {
            View v = card.findViewById(id);
            if (npRestoreOk(v)) return v;
        }
        return null;
    }

    static String npViewName(View v) {
        if (v == null) return "null";
        String id = "no-id";
        try {
            if (v.getId() != View.NO_ID) id = v.getResources().getResourceEntryName(v.getId());
        } catch (RuntimeException e) {
            id = Integer.toHexString(v.getId());
        }
        String cls = v.getClass().getSimpleName();
        return id + "/" + cls
                + " vis=" + visName(v.getVisibility())
                + " shown=" + v.isShown()
                + " alpha=" + v.getAlpha()
                + " " + v.getWidth() + "x" + v.getHeight();
    }

    private static String visName(int vis) {
        if (vis == View.VISIBLE) return "VISIBLE";
        if (vis == View.INVISIBLE) return "INVISIBLE";
        if (vis == View.GONE) return "GONE";
        return String.valueOf(vis);
    }

    private static String npActionName(int action) {
        if (action == KeyEvent.ACTION_DOWN) return "DOWN";
        if (action == KeyEvent.ACTION_UP) return "UP";
        if (action == KeyEvent.ACTION_MULTIPLE) return "MULTIPLE";
        return String.valueOf(action);
    }

    /** Focused LEFT/RIGHT on the home seeker seek ±10 s; UP/DOWN stay between controls, bar and dock. */
    static void wireRibbonSeek(View card, NowPlaying nowPlaying) {
        if (card == null) return;
        View ribbon = card.findViewById(R.id.npRibbon);
        if (ribbon == null) return;
        ribbon.setFocusable(true);
        ribbon.setFocusableInTouchMode(true);
        ribbon.setDefaultFocusHighlightEnabled(false);
        ribbon.setOnKeyListener((v, code, event) -> {
            if (nowPlaying == null) {
                return AlfieSeek.onKey(code, event.getAction(), v.hasFocus(), 0, 0, 0, null);
            }
            return nowPlaying.onAlfieRibbonKey(code, event.getAction(), v.hasFocus());
        });
        int ribbonId = idOf(ribbon);
        int playId = playId(card);
        View prev = card.findViewById(R.id.npPrevious);
        View play = card.findViewById(R.id.npPlay);
        View next = card.findViewById(R.id.npNext);
        if (prev != null) prev.setNextFocusDownId(ribbonId);
        if (play != null) play.setNextFocusDownId(ribbonId);
        if (next != null) {
            next.setNextFocusDownId(ribbonId);
            next.setNextFocusRightId(idOf(next));
        }
        if (playId != View.NO_ID) ribbon.setNextFocusUpId(playId);
        View root = findRoot(card);
        ViewGroup dock = root == null ? null : root.findViewById(R.id.alfieDock);
        View firstDock = firstVisibleChild(dock);
        int cardId = idOf(card);
        if (firstDock != null) {
            int dockId = idOf(firstDock);
            card.setNextFocusDownId(dockId);
            ribbon.setNextFocusDownId(ribbonId);
            for (int i = 0; i < dock.getChildCount(); i++) {
                View tile = dock.getChildAt(i);
                if (tile != null) tile.setNextFocusUpId(cardId);
            }
        }
    }

    private static int playId(View card) {
        View play = card.findViewById(R.id.npPlay);
        return play == null ? View.NO_ID : idOf(play);
    }

    static void bindDock(ViewGroup row, Context ctx) {
        bindDock(row, ctx, true);
    }

    /**
     * requireInstalled false: screenshot/demo of the short pin set with labels.
     * true: pinned packages only (default short set, no auto-pin of new installs).
     */
    static void bindDock(ViewGroup row, Context ctx, boolean requireInstalled) {
        if (row == null || ctx == null) return;
        try {
            dockMove = null;
            ignoreOkUp = false;
            dockRow = row;
            dockCtx = ctx;
            dockDp = ctx.getResources().getDisplayMetrics().density;
            List<String> keys = requireInstalled ? pinnedPackages(ctx) : stubPackages();
            if (GlassProfile.isLiving(ctx)) keys = FanHome.capLivingDock(keys);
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

    /** Tests: paint this pin list. Living still puts Apps last and never caps the count. */
    static void bindDock(ViewGroup row, Context ctx, List<String> keys) {
        if (row == null || ctx == null) return;
        List<String> use = keys == null ? new ArrayList<>() : new ArrayList<>(keys);
        if (GlassProfile.isLiving(ctx)) use = FanHome.capLivingDock(use);
        paintDock(row, ctx, use, -1);
        View scroll = parentScroll(row);
        row.setVisibility(use.isEmpty() ? View.GONE : View.VISIBLE);
        if (scroll != null) scroll.setVisibility(row.getVisibility());
    }

    private static List<String> stubPackages() {
        List<String> keys = new ArrayList<>();
        for (int i = 0; i < GlassProfile.DOCK_SLOTS.length - 1; i++) {
            keys.add(GlassProfile.DOCK_SLOTS[i][0]);
        }
        keys.add(APPS_KEY);
        return keys;
    }

    /**
     * Short default pin set: Netflix, YouTube, Disney+, HBO Max, Prime Video, bilibili
     * where present in {@code installed}, then Apps. Never the rest of the launchable list.
     */
    static List<String> defaultPins(List<String> installed) {
        List<String> have = installed == null ? new ArrayList<>() : installed;
        List<String> first = new ArrayList<>();
        for (int i = 0; i < GlassProfile.DOCK_SLOTS.length - 1; i++) {
            String found = null;
            for (String pkg : GlassProfile.DOCK_SLOTS[i]) {
                if (have.contains(pkg) && !first.contains(pkg)) {
                    found = pkg;
                    break;
                }
            }
            if (found == null && i == 5) found = firstBili(have);
            if (found != null && !first.contains(found)) first.add(found);
        }
        first.add(APPS_KEY);
        return first;
    }

    static boolean isBili(String pkg) {
        if (pkg == null) return false;
        String p = pkg.toLowerCase(java.util.Locale.US);
        return p.contains("bilibili") || p.contains("danmaku") || p.contains("bstar");
    }

    static String firstBili(List<String> installed) {
        if (installed == null) return null;
        for (String pkg : GlassProfile.DOCK_SLOTS[5]) {
            if (installed.contains(pkg)) return pkg;
        }
        for (String pkg : installed) {
            if (isBili(pkg)) return pkg;
        }
        return null;
    }

    static List<String> installedForPins(Context ctx) {
        List<String> installed = WatchNext.launchablePackages(ctx);
        if (ctx != null) {
            PackageManager pm = ctx.getPackageManager();
            for (String[] slot : GlassProfile.DOCK_SLOTS) {
                for (String pkg : slot) {
                    if (!installed.contains(pkg) && GlassProfile.installed(pm, pkg)) installed.add(pkg);
                }
            }
        }
        return installed;
    }

    static List<String> defaultPins(Context ctx) {
        return defaultPins(installedForPins(ctx));
    }

    /**
     * Saved pins that are still installed, then Apps. New installs are not appended.
     * Auto-add used to be {@link #defaultPackages} feeding {@link ReorderModel#restore}.
     */
    static List<String> restorePins(List<String> saved, List<String> installed, boolean explicit) {
        List<String> source = explicit ? (saved == null ? new ArrayList<>() : saved)
                : defaultPins(installed);
        List<String> have = installed == null ? new ArrayList<>() : installed;
        List<String> out = new ArrayList<>();
        for (String k : source) {
            if (k == null || k.isEmpty() || APPS_KEY.equals(k) || APPS_PKG.equals(k)) continue;
            if (have.contains(k) && !out.contains(k)) out.add(k);
        }
        out.add(APPS_KEY);
        return out;
    }

    static List<String> pinnedPackages(Context ctx) {
        if (ctx == null) return defaultPins(new ArrayList<>());
        List<String> installed = installedForPins(ctx);
        boolean explicit = false;
        try {
            explicit = ctx.getSharedPreferences(DOCK_PREFS, Context.MODE_PRIVATE)
                    .getBoolean(DOCK_SAVED, false);
        } catch (RuntimeException ignored) {
        }
        List<String> pins = restorePins(loadOrder(ctx), installed, explicit);
        return ensureBiliOnce(ctx, pins, installed);
    }

    /**
     * One-shot: if a bilibili package is installed and was skipped because the old
     * slot list did not name it, insert it before Apps. Later unpins stick.
     */
    static List<String> ensureBiliOnce(Context ctx, List<String> pins, List<String> installed) {
        List<String> out = pins == null ? new ArrayList<>() : new ArrayList<>(pins);
        if (ctx == null) return out;
        String bili = firstBili(installed);
        boolean done = false;
        try {
            done = ctx.getSharedPreferences(DOCK_PREFS, Context.MODE_PRIVATE)
                    .getBoolean(BILI_ENSURED, false);
        } catch (RuntimeException ignored) {
        }
        if (done) return out;
        try {
            ctx.getSharedPreferences(DOCK_PREFS, Context.MODE_PRIVATE).edit()
                    .putBoolean(BILI_ENSURED, true).apply();
        } catch (RuntimeException ignored) {
        }
        if (bili == null || out.contains(bili)) return out;
        int apps = out.indexOf(APPS_KEY);
        out.add(apps >= 0 ? apps : out.size(), bili);
        savePins(ctx, out);
        return out;
    }

    /** Round 23 auto-add: mock slots then every leftover launchable. Kept so tests name the old path. */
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
        return pinnedPackages(ctx);
    }

    private static void paintDock(ViewGroup row, Context ctx, List<String> keys, int lifted) {
        if (GlassProfile.isLiving(ctx)) keys = FanHome.capLivingDock(keys);
        row.removeAllViews();
        FanHome.noteHudAppsDirty(row);
        LayoutInflater inf = LayoutInflater.from(ctx);
        float dp = ctx.getResources().getDisplayMetrics().density;
        float screen = ctx.getResources().getDisplayMetrics().widthPixels;
        int gap = Math.round(10 * dp);
        int side = Math.round(PAD_DP * dp);
        boolean living = GlassProfile.isLiving(ctx);
        int tw = living
                ? Math.round(FanHome.LIVING_DOCK_TILE_W_DP * dp)
                : Math.max(Math.round(120 * dp),
                (int) ((screen - side * 2 - gap * 6) / 7f));
        int minH = Math.round((living ? FanHome.LIVING_DOCK_MIN_H_DP : DOCK_TILE_MIN_DP) * dp);
        int iconDp = living ? FanHome.LIVING_DOCK_ICON_DP : DOCK_ICON_DP;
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
            if (living && tlp instanceof ViewGroup.MarginLayoutParams) {
                ((ViewGroup.MarginLayoutParams) tlp).setMarginEnd(gap);
            }
            tile.setLayoutParams(tlp);
            tile.setTag(pkg);
            tile.setMinimumHeight(minH);
            if (tile instanceof LinearLayout) {
                ((LinearLayout) tile).setGravity(Gravity.CENTER);
            }
            TextView label = tile.findViewById(R.id.alfieDockLabel);
            ImageView icon = tile.findViewById(R.id.alfieDockIcon);
            if (label != null) {
                label.setText(AlfieIcons.label(ctx, pkg));
                label.setGravity(Gravity.CENTER_HORIZONTAL);
                label.setTextAlignment(View.TEXT_ALIGNMENT_GRAVITY);
                label.setSingleLine(false);
                label.setMaxLines(1);
                label.setHorizontallyScrolling(false);
                label.setEllipsize(android.text.TextUtils.TruncateAt.END);
                label.setIncludeFontPadding(false);
                label.setVisibility(View.VISIBLE);
                label.setTextColor(0xE6FFFFFF);
                label.setTypeface(font(ctx, R.font.alfie_light));
            }
            if (icon != null) {
                AlfieIcons.bindGlyph(icon, ctx, pkg);
                icon.setBackground(null);
                icon.setColorFilter(0xFFFFFFFF, PorterDuff.Mode.SRC_IN);
                int iconPx = Math.round(iconDp * dp);
                ViewGroup.LayoutParams ilp = icon.getLayoutParams();
                if (ilp != null) {
                    ilp.height = iconPx;
                    icon.setLayoutParams(ilp);
                }
                View frame = tile.findViewById(R.id.alfieDockIconFrame);
                if (frame != null) {
                    ViewGroup.LayoutParams flp = frame.getLayoutParams();
                    if (flp != null) {
                        flp.height = iconPx;
                        frame.setLayoutParams(flp);
                    }
                }
            }
            View pin = tile.findViewById(R.id.alfieDockPin);
            if (pin != null) pin.setVisibility(View.GONE);
            boolean on = i == lifted || (lifted < 0 && i == 0);
            glowTile(tile, on, dp);
            liftTile(tile, i == lifted, dp);
            tile.setOnFocusChangeListener((v, has) -> {
                if (dockMove != null && dockMove.carrying()) return;
                glowTile(v, has, dp);
                if (has) {
                    View scroll = parentScroll(row);
                    if (scroll instanceof HorizontalScrollView) {
                        if (GlassProfile.isLiving(v.getContext())) {
                            FanHome.scrollLivingIntoView((HorizontalScrollView) scroll, v);
                        } else {
                            FanHome.scrollHudTileIntoView((HorizontalScrollView) scroll, v);
                        }
                    }
                }
            });
            final String launch = pkg;
            tile.setOnClickListener(v -> {
                if (dockMove != null && dockMove.carrying()) {
                    dropDock();
                    return;
                }
                openPkg(v, launch);
            });
            tile.setLongClickable(true);
            final int index = i;
            tile.setOnLongClickListener(v -> {
                View root = findRoot(row);
                if (root != null) showDockMenu(root, v, index);
                else pickUpDock(index);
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
        wireDockContinueNav(row);
        FanHome.scheduleHudAppsAlign(findRoot(row));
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
        if (dockCtx != null) savePins(dockCtx, keys);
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

    static int slotIndex(String pkg) {
        if (pkg == null) return 0;
        for (int i = 0; i < GlassProfile.DOCK_SLOTS.length; i++) {
            for (String p : GlassProfile.DOCK_SLOTS[i]) {
                if (pkg.equals(p)) return i;
            }
        }
        return SLOT_LABELS.length - 1;
    }

    static boolean isSlotPkg(String pkg, int slot) {
        if (pkg == null || slot < 0 || slot >= GlassProfile.DOCK_SLOTS.length) return false;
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

    static void savePins(Context ctx, List<String> keys) {
        if (ctx == null || keys == null) return;
        StringBuilder sb = new StringBuilder();
        for (String k : keys) {
            if (k == null || k.isEmpty()) continue;
            if (sb.length() > 0) sb.append(',');
            sb.append(k);
        }
        ctx.getSharedPreferences(DOCK_PREFS, Context.MODE_PRIVATE).edit()
                .putString(DOCK_KEY, sb.toString())
                .putBoolean(DOCK_SAVED, true)
                .apply();
    }

    static void saveOrder(Context ctx, List<String> keys) {
        savePins(ctx, keys);
    }

    static void pin(Context ctx, String pkg) {
        if (ctx == null || pkg == null || pkg.isEmpty() || APPS_KEY.equals(pkg)) return;
        List<String> keys = editablePins(ctx);
        if (keys.contains(pkg)) return;
        int apps = keys.indexOf(APPS_KEY);
        if (apps >= 0) keys.add(apps, pkg);
        else keys.add(pkg);
        savePins(ctx, keys);
        if (dockRow != null) paintDock(dockRow, ctx, pinnedPackages(ctx), -1);
    }

    static void unpin(Context ctx, String pkg) {
        if (ctx == null || pkg == null || APPS_KEY.equals(pkg)) return;
        List<String> keys = editablePins(ctx);
        if (!keys.remove(pkg)) return;
        if (!keys.contains(APPS_KEY)) keys.add(APPS_KEY);
        savePins(ctx, keys);
        if (dockRow != null) paintDock(dockRow, ctx, pinnedPackages(ctx), -1);
    }

    static boolean isPinned(Context ctx, String pkg) {
        return pkg != null && editablePins(ctx).contains(pkg);
    }

    /** Saved pin list (or default from this TV's launchables). Always ends with Apps. */
    static List<String> editablePins(Context ctx) {
        boolean explicit = false;
        try {
            explicit = ctx.getSharedPreferences(DOCK_PREFS, Context.MODE_PRIVATE)
                    .getBoolean(DOCK_SAVED, false);
        } catch (RuntimeException ignored) {
        }
        if (!explicit) return defaultPins(ctx);
        List<String> out = new ArrayList<>();
        for (String k : loadOrder(ctx)) {
            if (k == null || k.isEmpty() || APPS_KEY.equals(k) || APPS_PKG.equals(k)) continue;
            if (!out.contains(k)) out.add(k);
        }
        out.add(APPS_KEY);
        return out;
    }

    private static void glowTile(View tile, boolean on, float dp) {
        if (FanHome.themed(tile.getContext())) {
            FanHome.applyDock(tile, on, dp);
            return;
        }
        View card = tile.findViewById(R.id.alfieDockCard);
        if (card == null) card = tile;
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(16 * dp);
        g.setColor(GLASS_FILL);
        int stroke = on ? Math.max(3, Math.round(3 * dp)) : Math.max(1, Math.round(dp));
        g.setStroke(stroke, on ? GLASS_STROKE_FOCUS : GLASS_STROKE);
        card.setBackground(g);
    }

    static Drawable markFor(Context ctx, String pkg, float dp) {
        return AlfieIcons.glyph(ctx, pkg);
    }

    static int[] offsetIn(View root, View child) {
        int x = 0, y = 0;
        View v = child;
        while (v != null && v != root) {
            x += v.getLeft();
            y += v.getTop();
            if (v instanceof HorizontalScrollView) {
                x -= ((HorizontalScrollView) v).getScrollX();
            }
            if (!(v.getParent() instanceof View)) break;
            v = (View) v.getParent();
        }
        return new int[]{x, y};
    }

    static View findRoot(View start) {
        View cur = start;
        while (cur != null) {
            if (cur.getId() == R.id.root || cur.getId() == R.id.alfieAppsRoot) return cur;
            if (!(cur.getParent() instanceof View)) break;
            cur = (View) cur.getParent();
        }
        return cur;
    }

    static boolean menuOpen(View root) {
        return findMenu(root) != null;
    }

    static View findMenu(View root) {
        if (!(root instanceof ViewGroup)) return null;
        ViewGroup g = (ViewGroup) root;
        for (int i = 0; i < g.getChildCount(); i++) {
            View c = g.getChildAt(i);
            if (MENU_TAG.equals(c.getTag())) return c;
        }
        return null;
    }

    static void dismissMenu(View root) {
        View menu = findMenu(root);
        if (menu != null && menu.getParent() instanceof ViewGroup) {
            ((ViewGroup) menu.getParent()).removeView(menu);
        }
        menuHost = null;
    }

    static void showDockMenu(View root, View tile, int index) {
        if (root == null || tile == null || !(root instanceof ViewGroup)) return;
        dismissMenu(root);
        Context ctx = tile.getContext();
        Object tag = tile.getTag();
        String pkg = tag instanceof String ? (String) tag : null;
        boolean canUnpin = pkg != null && !APPS_KEY.equals(pkg);
        View panel = LayoutInflater.from(ctx).inflate(R.layout.popup_inputs, (ViewGroup) root, false);
        LinearLayout rows = panel.findViewById(R.id.rows);
        addMenuRow(rows, ctx.getString(R.string.tile_move), () -> {
            dismissMenu(root);
            pickUpDock(index);
        });
        if (canUnpin) {
            addMenuRow(rows, ctx.getString(R.string.alfie_unpin), () -> {
                unpin(ctx, pkg);
                dismissMenu(root);
            });
        }
        panel.setTag(MENU_TAG);
        float dp = tile.getResources().getDisplayMetrics().density;
        panel.measure(View.MeasureSpec.UNSPECIFIED, View.MeasureSpec.UNSPECIFIED);
        int[] at = offsetIn(root, tile);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                Math.max(panel.getMeasuredWidth(), Math.round(180 * dp)),
                ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.gravity = Gravity.TOP | Gravity.START;
        lp.leftMargin = Math.max(0, at[0]);
        int above = at[1] - panel.getMeasuredHeight() - Math.round(8 * dp);
        lp.topMargin = above > 8 ? above : at[1] + tile.getHeight() + Math.round(8 * dp);
        ((ViewGroup) root).addView(panel, lp);
        menuHost = root;
        if (rows.getChildCount() > 0) rows.getChildAt(0).requestFocus();
    }

    static void addMenuRow(LinearLayout rows, String title, Runnable action) {
        if (rows == null) return;
        View row = LayoutInflater.from(rows.getContext()).inflate(R.layout.item_input, rows, false);
        View icon = row.findViewById(R.id.icon);
        View dot = row.findViewById(R.id.dot);
        View status = row.findViewById(R.id.status);
        if (icon != null) icon.setVisibility(View.GONE);
        if (dot != null) dot.setVisibility(View.GONE);
        if (status != null) status.setVisibility(View.GONE);
        TextView tv = row.findViewById(R.id.title);
        if (tv != null) tv.setText(title);
        final boolean[] pressed = {false};
        row.setOnClickListener(v -> action.run());
        row.setOnKeyListener((v, code, event) -> {
            if (code != KeyEvent.KEYCODE_DPAD_CENTER && code != KeyEvent.KEYCODE_ENTER) return false;
            // Consume both edges so a clickable row does not also performClick. Fire on
            // DOWN: some TV remotes never deliver CENTER UP, and consuming DOWN used to
            // swallow OK until a UP that never came.
            if (event.getAction() == KeyEvent.ACTION_DOWN && event.getRepeatCount() == 0
                    && !pressed[0]) {
                pressed[0] = true;
                action.run();
            }
            return true;
        });
        rows.addView(row);
    }

    static boolean onMenuKey(KeyEvent event) {
        if (event == null) return false;
        int code = event.getKeyCode();
        boolean back = code == KeyEvent.KEYCODE_BACK || code == KeyEvent.KEYCODE_ESCAPE;
        if (!back || menuHost == null) return false;
        if (event.getAction() == KeyEvent.ACTION_DOWN) dismissMenu(menuHost);
        return true;
    }

    static void bindMenuHost(View root) {
        menuHost = root;
    }

    /** Standard package-uninstaller Intent; the system UI confirms. Never pm uninstall. */
    static Intent uninstallIntent(String pkg) {
        if (pkg == null || pkg.isEmpty() || APPS_KEY.equals(pkg)) return null;
        Intent i = new Intent(Intent.ACTION_DELETE, Uri.parse("package:" + pkg));
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        return i;
    }

    static Intent appDetailsIntent(String pkg) {
        if (pkg == null || pkg.isEmpty() || APPS_KEY.equals(pkg)) return null;
        Intent i = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.parse("package:" + pkg));
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        return i;
    }

    static boolean uninstallPkg(Context ctx, String pkg) {
        Intent i = uninstallIntent(pkg);
        if (i == null || ctx == null) return false;
        try {
            ctx.startActivity(i);
            lastAppsVia = "delete";
            Log.i(APPS_LOG, "uninstall " + pkg + " via=delete");
            return true;
        } catch (ActivityNotFoundException | SecurityException e) {
            Log.w(APPS_LOG, "uninstall-fail " + pkg + " via=delete", e);
        }
        Intent details = appDetailsIntent(pkg);
        if (details == null) {
            toastUninstall(ctx, pkg);
            return false;
        }
        try {
            ctx.startActivity(details);
            lastAppsVia = "details";
            Log.i(APPS_LOG, "uninstall " + pkg + " via=details");
            return true;
        } catch (ActivityNotFoundException | SecurityException e) {
            Log.w(APPS_LOG, "uninstall-fail " + pkg + " via=details", e);
            toastUninstall(ctx, pkg);
            return false;
        }
    }

    static void bindContinue(ViewGroup row, Context ctx) {
        bindContinue(row, ctx, null);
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
            boolean living = GlassProfile.isLiving(ctx);
            java.util.List<WatchNext.Item> list = items;
            if (living) {
                // loadMedia once so GlassCW keeps preview/recents drop lines.
                // No count cap: the viewport clips; extra cards scroll.
                if (list == null) list = WatchNext.loadMedia(ctx, Integer.MAX_VALUE);
                else list = WatchNext.livingItems(list);
            } else if (list == null || list.isEmpty()) {
                list = WatchNext.load(ctx, CONTINUE_MAX);
            }
            if (list == null) list = new java.util.ArrayList<>();
            if (living && list.isEmpty()) {
                row.setVisibility(View.GONE);
                return;
            }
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
                if (poster != null) WatchNextArt.bind(poster, ctx, item);
                frost(card);
                clipContinue(card, poster, dp);
                prepareContinueCard(card, item, track, dp);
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
                        if (FanHome.themed(ctx)) FanHome.tintProgress(bar);
                    }
                }
                card.setOnClickListener(v -> FanHome.launchFrom(v, () -> {
                    if (WatchNext.tryOpen(v.getContext(), item) && item.pkg != null) {
                        LastOpened.record(v.getContext(), item.pkg);
                    }
                }));
                track.addView(card);
            }
            wireContinueNav(row);
            row.setVisibility(View.VISIBLE);
            FanHome.compactContinue(row, dp);
        } catch (RuntimeException e) {
            row.setVisibility(GlassProfile.isLiving(ctx) ? View.GONE : View.VISIBLE);
        }
    }

    /**
     * Cards must take D-pad focus even after the dock's focusableInTouchMode tiles
     * put the window in touch mode. The HorizontalScrollView itself is not focusable.
     */
    private static void prepareContinueCard(View card, WatchNext.Item item, ViewGroup track, float dp) {
        if (card == null) return;
        card.setFocusable(true);
        card.setFocusableInTouchMode(true);
        card.setClickable(true);
        if (card.getId() == View.NO_ID) card.setId(View.generateViewId());
        if (card instanceof ViewGroup) {
            ((ViewGroup) card).setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
        }
        card.setTag(item);
        card.setOnFocusChangeListener((v, has) -> {
            glowContinue(v, has, dp);
            if (has) {
                if (GlassProfile.isLiving(v.getContext())) {
                    View scroll = parentScroll(track);
                    if (scroll instanceof HorizontalScrollView) {
                        FanHome.scrollLivingIntoView((HorizontalScrollView) scroll, v);
                    }
                } else {
                    scrollContinueTo(v, track, dp);
                }
            }
        });
        card.setOnKeyListener((v, code, event) -> continueCardKey(v, code, event));
    }

    private static void glowContinue(View card, boolean on, float dp) {
        if (card == null) return;
        if (FanHome.themed(card.getContext())) {
            FanHome.applyGlass(card, on);
            clipRound(card, CARD_RADIUS_DP * dp);
            return;
        }
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(CARD_RADIUS_DP * dp);
        g.setColor(GLASS_FILL);
        int stroke = on ? Math.max(3, Math.round(3 * dp)) : Math.max(1, Math.round(dp));
        g.setStroke(stroke, on ? GLASS_STROKE_FOCUS : GLASS_STROKE);
        card.setBackground(g);
        clipRound(card, CARD_RADIUS_DP * dp);
    }

    /** Clip the card to its 20dp outline and the poster to the inner radius so art cannot poke square. */
    static void clipContinue(View card, ImageView poster, float dp) {
        clipRound(card, CARD_RADIUS_DP * dp);
        float inner = Math.max(0f, POSTER_RADIUS_DP * dp);
        if (poster instanceof RoundImageView) {
            ((RoundImageView) poster).setCornerRadius(inner);
        } else {
            clipRound(poster, inner);
        }
    }

    static void clipRound(View view, float radiusPx) {
        if (view == null) return;
        final float r = Math.max(0f, radiusPx);
        view.setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View v, Outline outline) {
                outline.setRoundRect(0, 0, Math.max(0, v.getWidth()), Math.max(0, v.getHeight()), r);
            }
        });
        view.setClipToOutline(true);
    }

    private static void scrollContinueTo(View card, ViewGroup track, float dp) {
        if (card == null || track == null) return;
        View scroll = parentScroll(track);
        if (!(scroll instanceof HorizontalScrollView)) return;
        int left = card.getLeft() - Math.round(24 * dp);
        ((HorizontalScrollView) scroll).smoothScrollTo(Math.max(0, left), 0);
    }

    static void wireContinueNav(View row) {
        if (row == null) return;
        ViewGroup track = row.findViewById(R.id.alfieContinueTrack);
        View scroll = row.findViewById(R.id.alfieContinueScroll);
        if (scroll == null) scroll = parentScroll(track);
        if (scroll != null) {
            scroll.setFocusable(false);
            scroll.setFocusableInTouchMode(false);
            if (scroll instanceof ViewGroup) {
                ((ViewGroup) scroll).setDescendantFocusability(ViewGroup.FOCUS_AFTER_DESCENDANTS);
            }
        }
        View root = findRoot(row);
        ViewGroup dock = root == null ? null : root.findViewById(R.id.alfieDock);
        View firstDock = firstVisibleChild(dock);
        View firstCard = firstVisibleChild(track);
        int dockId = firstDock == null ? View.NO_ID : idOf(firstDock);
        int cardId = firstCard == null ? View.NO_ID : idOf(firstCard);
        if (track != null) {
            int n = track.getChildCount();
            for (int i = 0; i < n; i++) {
                View card = track.getChildAt(i);
                if (card == null) continue;
                if (dockId != View.NO_ID) card.setNextFocusUpId(dockId);
                card.setNextFocusDownId(View.NO_ID);
                if (i > 0) card.setNextFocusLeftId(idOf(track.getChildAt(i - 1)));
                else card.setNextFocusLeftId(idOf(card));
                if (i + 1 < n) card.setNextFocusRightId(idOf(track.getChildAt(i + 1)));
                else card.setNextFocusRightId(idOf(card));
            }
        }
        if (dock != null && cardId != View.NO_ID) {
            for (int i = 0; i < dock.getChildCount(); i++) {
                View tile = dock.getChildAt(i);
                if (tile != null) tile.setNextFocusDownId(cardId);
            }
        }
    }

    static void wireDockContinueNav(ViewGroup dock) {
        if (dock == null) return;
        View root = findRoot(dock);
        ViewGroup track = root == null ? null : root.findViewById(R.id.alfieContinueTrack);
        View firstCard = firstVisibleChild(track);
        int cardId = firstCard == null ? View.NO_ID : idOf(firstCard);
        View firstDock = firstVisibleChild(dock);
        int dockId = firstDock == null ? View.NO_ID : idOf(firstDock);
        for (int i = 0; i < dock.getChildCount(); i++) {
            View tile = dock.getChildAt(i);
            if (tile == null) continue;
            if (tile.getId() == View.NO_ID || tile.getId() == R.id.alfieDockCard) {
                tile.setId(View.generateViewId());
            }
            if (cardId != View.NO_ID) tile.setNextFocusDownId(cardId);
        }
        if (track != null && dockId != View.NO_ID) {
            for (int i = 0; i < track.getChildCount(); i++) {
                View card = track.getChildAt(i);
                if (card != null) card.setNextFocusUpId(dockId);
            }
        }
    }

    private static int idOf(View v) {
        if (v == null) return View.NO_ID;
        if (v.getId() == View.NO_ID || v.getId() == R.id.alfieDockCard) {
            v.setId(View.generateViewId());
        }
        return v.getId();
    }

    private static View firstVisibleChild(ViewGroup group) {
        if (group == null) return null;
        for (int i = 0; i < group.getChildCount(); i++) {
            View c = group.getChildAt(i);
            if (c != null && c.getVisibility() == View.VISIBLE) return c;
        }
        return null;
    }

    static boolean inDock(View v) {
        return ancestorId(v, R.id.alfieDock) || ancestorId(v, R.id.alfieDockScroll);
    }

    static boolean inContinue(View v) {
        return ancestorId(v, R.id.alfieContinueTrack)
                || ancestorId(v, R.id.alfieContinueScroll)
                || ancestorId(v, R.id.alfieContinue);
    }

    /** Compact home Now Playing card (prev / play / next / seeker), not the default strip. */
    static boolean inNowPlaying(View v) {
        return ancestorId(v, R.id.npBlockAlfie);
    }

    static View npCard(View v) {
        View cur = v;
        for (int i = 0; i < 12 && cur != null; i++) {
            if (cur.getId() == R.id.npBlockAlfie) return cur;
            if (!(cur.getParent() instanceof View)) break;
            cur = (View) cur.getParent();
        }
        return null;
    }

    static int npFocusDir(int keyCode) {
        if (keyCode == KeyEvent.KEYCODE_DPAD_LEFT) return View.FOCUS_LEFT;
        if (keyCode == KeyEvent.KEYCODE_DPAD_RIGHT) return View.FOCUS_RIGHT;
        if (keyCode == KeyEvent.KEYCODE_DPAD_UP) return View.FOCUS_UP;
        if (keyCode == KeyEvent.KEYCODE_DPAD_DOWN) return View.FOCUS_DOWN;
        return 0;
    }

    static boolean focusNpNeighbor(View focus, int dir) {
        if (focus == null || dir == 0) return false;
        if (npEndClampDir(focus, dir)) {
            focus.requestFocus();
            lastNpConsumer = "focusNpNeighbor";
            return true;
        }
        View card = npCard(focus);
        int id = npNextFocusId(focus, dir);
        View t = null;
        // Resolve next-focus ids inside the compact card. The default strip in
        // nowPlayingSlot reuses npPrevious/npNext, so root.findViewById is the
        // hidden button and FocusFinder on a real TV lands off-widget.
        if (card != null && id != View.NO_ID) t = card.findViewById(id);
        if (t == focus) t = null;
        if (t != null && (t.getVisibility() != View.VISIBLE || !t.isFocusable())) t = null;
        if (t == null) t = focus.focusSearch(dir);
        if (t != null && !inNowPlaying(t)) t = null;
        if (t != null && t != focus && npViewHidden(t) && (card == null || t != card.findViewById(t.getId()))) {
            t = null;
        }
        boolean chrome = FanHome.hudNpChrome(focus.getContext());
        boolean end = dir == View.FOCUS_LEFT || dir == View.FOCUS_RIGHT;
        // LEFT from previous / RIGHT from next otherwise lands on the card itself,
        // which has no ring in control mode — the highlight vanishes. Fan+alfie clamp.
        if (chrome && end && t != null && t.getId() == R.id.npBlockAlfie) t = null;
        if (t != null && npViewHidden(t)) t = null;
        if (t != null && t.requestFocus()) return true;
        return chrome && end;
    }

    private static int npNextFocusId(View v, int dir) {
        if (dir == View.FOCUS_LEFT) return v.getNextFocusLeftId();
        if (dir == View.FOCUS_RIGHT) return v.getNextFocusRightId();
        if (dir == View.FOCUS_UP) return v.getNextFocusUpId();
        if (dir == View.FOCUS_DOWN) return v.getNextFocusDownId();
        return View.NO_ID;
    }

    private static boolean ancestorId(View v, int id) {
        View cur = v;
        for (int i = 0; i < 12 && cur != null; i++) {
            if (cur.getId() == id) return true;
            if (!(cur.getParent() instanceof View)) break;
            cur = (View) cur.getParent();
        }
        return false;
    }

    /**
     * Dock DOWN always lands on Continue Watching; Continue Watching UP returns to the
     * dock. LEFT/RIGHT stay on cards and scroll the row. OK is left to the clickable card.
     * Compact Now Playing: the card is one Home item; OK enters control mode (play
     * first), arrows stay inside, Back returns focus to the card. Seeker LEFT/RIGHT
     * fall through so {@link AlfieSeek} can scrub.
     */
    static boolean onHomeNavKey(View root, KeyEvent event) {
        if (root == null || event == null) return false;
        View focus = root.findFocus();
        if (focus == null) return false;
        int code = event.getKeyCode();
        boolean down = event.getAction() == KeyEvent.ACTION_DOWN;
        boolean up = event.getAction() == KeyEvent.ACTION_UP;
        if (!down && !up) return false;
        if (inNowPlaying(focus)) {
            View card = npCard(focus);
            boolean control = npInControl(card);
            if (code == KeyEvent.KEYCODE_BACK || code == KeyEvent.KEYCODE_ESCAPE) {
                if (!control) return false;
                if (up && !event.isCanceled()) exitNpControl(card);
                return true;
            }
            if (code == KeyEvent.KEYCODE_DPAD_CENTER || code == KeyEvent.KEYCODE_ENTER
                    || code == KeyEvent.KEYCODE_NUMPAD_ENTER) {
                if (up && !event.isCanceled()) {
                    if (!control) enterNpControl(card);
                    else focus.performClick();
                }
                return true;
            }
            if (!control) return false;
            if ((focus.getId() == R.id.npRibbon || focus.getId() == R.id.npRibbonFrame)
                    && (code == KeyEvent.KEYCODE_DPAD_LEFT || code == KeyEvent.KEYCODE_DPAD_RIGHT)) {
                focus.dispatchKeyEvent(event);
                return true;
            }
            int dir = npFocusDir(code);
            if (dir != 0) {
                if (clampNpEndKey(focus, event)) {
                    lastNpConsumer = "clampNpEnd";
                    return true;
                }
                if (down) focusNpNeighbor(focus, dir);
                lastNpConsumer = "onHomeNavKey";
                return true;
            }
            return false;
        }
        if (inDock(focus)) {
            if (FanHome.themed(root.getContext())) return false;
            if (code == KeyEvent.KEYCODE_DPAD_DOWN) {
                if (down) focusContinueFromDock(root);
                return true;
            }
            return false;
        }
        if (inContinue(focus)) {
            if (FanHome.themed(root.getContext())) return false;
            if (code == KeyEvent.KEYCODE_DPAD_UP) {
                if (down) focusDockFromContinue(root);
                return true;
            }
            if (code == KeyEvent.KEYCODE_DPAD_DOWN) return true;
            if (code == KeyEvent.KEYCODE_DPAD_LEFT || code == KeyEvent.KEYCODE_DPAD_RIGHT) {
                if (down) moveContinue(focus, code == KeyEvent.KEYCODE_DPAD_RIGHT);
                return true;
            }
            if (code == KeyEvent.KEYCODE_DPAD_CENTER || code == KeyEvent.KEYCODE_ENTER
                    || code == KeyEvent.KEYCODE_NUMPAD_ENTER) {
                if (up && !event.isCanceled()) {
                    View card = continueCard(focus);
                    if (card != null) card.performClick();
                }
                return true;
            }
        }
        return false;
    }

    private static boolean continueCardKey(View card, int code, KeyEvent event) {
        if (card == null || event == null) return false;
        View root = findRoot(card);
        return onHomeNavKey(root, event);
    }

    static boolean focusContinueFromDock(View root) {
        if (root == null) return false;
        ViewGroup track = root.findViewById(R.id.alfieContinueTrack);
        View card = firstVisibleChild(track);
        return card != null && card.requestFocus();
    }

    static boolean focusDockFromContinue(View root) {
        if (root == null) return false;
        ViewGroup dock = root.findViewById(R.id.alfieDock);
        View tile = firstVisibleChild(dock);
        return tile != null && tile.requestFocus();
    }

    static boolean moveContinue(View focus, boolean right) {
        View card = continueCard(focus);
        if (card == null || !(card.getParent() instanceof ViewGroup)) return false;
        ViewGroup track = (ViewGroup) card.getParent();
        int i = track.indexOfChild(card);
        int n = i + (right ? 1 : -1);
        if (n < 0 || n >= track.getChildCount()) return false;
        View next = track.getChildAt(n);
        return next != null && next.requestFocus();
    }

    private static View continueCard(View v) {
        View cur = v;
        for (int i = 0; i < 8 && cur != null; i++) {
            if (cur.getParent() instanceof View
                    && ((View) cur.getParent()).getId() == R.id.alfieContinueTrack) {
                return cur;
            }
            if (!(cur.getParent() instanceof View)) break;
            cur = (View) cur.getParent();
        }
        return inContinue(v) ? v : null;
    }

    static int continuePath(java.util.List<WatchNext.Item> items) {
        if (items == null || items.isEmpty()) return WatchNext.EMPTY;
        return items.get(0).recentApp ? WatchNext.RECENT : WatchNext.WATCH_NEXT;
    }

    static void openPkg(Context ctx, String pkg) {
        if (pkg == null) return;
        launchMaybePulse(ctx, () -> openPkgNow(ctx, pkg));
    }

    static void openPkg(View from, String pkg) {
        if (pkg == null) return;
        if (from == null) return;
        FanHome.launchFrom(from, () -> openPkgNow(from.getContext(), pkg));
    }

    private static void launchMaybePulse(Context ctx, Runnable go) {
        if (ctx != null && GlassProfile.fanHud(ctx)) {
            View root = null;
            if (ctx instanceof Activity) {
                Activity a = (Activity) ctx;
                root = a.findViewById(R.id.root);
                if (root == null) root = a.findViewById(R.id.alfieAppsRoot);
                if (root == null) root = a.findViewById(android.R.id.content);
            }
            FanHome.pulseThen(root, go);
            return;
        }
        if (go != null) go.run();
    }

    /**
     * Dock, All Apps click, and the Open menu item all end here. TV apps often
     * declare only {@link Intent#CATEGORY_LEANBACK_LAUNCHER}.
     */
    static Intent launchIntent(Context ctx, String pkg) {
        lastAppsVia = "none";
        if (ctx == null || pkg == null || pkg.isEmpty() || APPS_KEY.equals(pkg)) return null;
        PackageManager pm = ctx.getPackageManager();
        Intent i = pm.getLeanbackLaunchIntentForPackage(pkg);
        if (i != null) {
            lastAppsVia = "leanback";
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            return i;
        }
        i = pm.getLaunchIntentForPackage(pkg);
        if (i != null) {
            lastAppsVia = "launcher";
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            return i;
        }
        return null;
    }

    static boolean startPkg(Context ctx, String pkg) {
        if (ctx == null || pkg == null) return false;
        if (APPS_KEY.equals(pkg)) {
            try {
                Intent i = new Intent(ctx, AlfieAppsActivity.class);
                if (!(ctx instanceof Activity)) i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                ctx.startActivity(i);
                lastAppsVia = "apps";
                Log.i(APPS_LOG, "launch " + pkg + " via=apps");
                return true;
            } catch (RuntimeException e) {
                Log.w(APPS_LOG, "launch-fail " + pkg + " via=apps", e);
                FanHome.launching = false;
                toastOpen(ctx, pkg);
                return false;
            }
        }
        Intent i = launchIntent(ctx, pkg);
        if (i == null) {
            Log.w(APPS_LOG, "launch-miss " + pkg);
            FanHome.launching = false;
            toastOpen(ctx, pkg);
            return false;
        }
        String via = lastAppsVia;
        String cmp = i.getComponent() != null ? i.getComponent().flattenToShortString() : "?";
        Log.i(APPS_LOG, "launch " + pkg + " via=" + via + " cmp=" + cmp);
        try {
            ctx.startActivity(i);
            LastOpened.record(ctx, pkg);
            return true;
        } catch (RuntimeException e) {
            Log.w(APPS_LOG, "launch-fail " + pkg + " via=" + via, e);
            FanHome.launching = false;
            toastOpen(ctx, pkg);
            return false;
        }
    }

    private static void openPkgNow(Context ctx, String pkg) {
        startPkg(ctx, pkg);
    }

    private static void toastOpen(Context ctx, String pkg) {
        toastNamed(ctx, R.string.cant_open, pkg);
    }

    private static void toastUninstall(Context ctx, String pkg) {
        toastNamed(ctx, R.string.cant_uninstall, pkg);
    }

    private static void toastNamed(Context ctx, int res, String pkg) {
        if (ctx == null) return;
        try {
            Toast.makeText(ctx, ctx.getString(res, AlfieIcons.label(ctx, pkg)),
                    Toast.LENGTH_SHORT).show();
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

    /** Thin white line icons. No filled glass circles; only a light focus stroke. */
    static void styleTopButtons(View root) {
        View group = root.findViewById(R.id.topButtons);
        if (!(group instanceof ViewGroup)) return;
        float dp = root.getResources().getDisplayMetrics().density;
        ViewGroup buttons = (ViewGroup) group;
        for (int i = 0; i < buttons.getChildCount(); i++) {
            View b = buttons.getChildAt(i);
            if (b.getVisibility() != View.VISIBLE) continue;
            thinTopButton(b, dp);
        }
        wireTopFocus(root);
    }

    /** DOWN from any top-right icon: the dock, else now-playing, else Continue Watching. */
    static boolean focusDownFromTop(View root) {
        if (root == null) return false;
        ViewGroup dock = root.findViewById(R.id.alfieDock);
        if (dock != null) {
            for (int i = 0; i < dock.getChildCount(); i++) {
                View tile = dock.getChildAt(i);
                if (tile != null && tile.getVisibility() == View.VISIBLE && tile.requestFocus()) {
                    return true;
                }
            }
        }
        View play = root.findViewById(R.id.npPlay);
        if (play != null && play.getVisibility() == View.VISIBLE && play.requestFocus()) return true;
        ViewGroup track = root.findViewById(R.id.alfieContinueTrack);
        if (track != null && track.getChildCount() > 0) {
            View card = track.getChildAt(0);
            if (card != null && card.requestFocus()) return true;
        }
        return false;
    }

    static void wireTopFocus(View root) {
        View group = root == null ? null : root.findViewById(R.id.topButtons);
        if (!(group instanceof ViewGroup)) return;
        ViewGroup buttons = (ViewGroup) group;
        int down = R.id.alfieDock;
        if (root.findViewById(R.id.alfieDock) == null) down = R.id.alfieColumn;
        for (int i = 0; i < buttons.getChildCount(); i++) {
            View b = buttons.getChildAt(i);
            b.setNextFocusDownId(down);
        }
    }

    static void thinTopButton(View b, float dp) {
        if (b == null) return;
        if (b instanceof TextView) {
            TextView tv = (TextView) b;
            if (b.getId() == R.id.btnInputs) {
                tv.setCompoundDrawablesRelativeWithIntrinsicBounds(
                        R.drawable.ic_alfie_input, 0, 0, 0);
            } else if (b.getId() == R.id.btnControlCenter) {
                tv.setCompoundDrawablesRelativeWithIntrinsicBounds(
                        R.drawable.ic_alfie_cc, 0, 0, 0);
            }
            tv.setCompoundDrawableTintList(android.content.res.ColorStateList.valueOf(Color.WHITE));
        }
        int p = Math.round(6 * dp);
        b.setPadding(p, p, p, p);
        ViewGroup.LayoutParams lp = b.getLayoutParams();
        if (lp != null) {
            lp.width = ViewGroup.LayoutParams.WRAP_CONTENT;
            lp.height = ViewGroup.LayoutParams.WRAP_CONTENT;
            b.setLayoutParams(lp);
        }
        b.setBackground(new android.graphics.drawable.ColorDrawable(Color.TRANSPARENT));
    }

    static void topButtonFocus(View v, boolean has) {
        if (v == null) return;
        if (FanHome.themed(v.getContext())) {
            FanHome.topButtonFocus(v, has);
            return;
        }
        float dp = v.getResources().getDisplayMetrics().density;
        if (!has) {
            v.setBackground(new android.graphics.drawable.ColorDrawable(Color.TRANSPARENT));
            return;
        }
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.OVAL);
        g.setColor(0x00000000);
        g.setStroke(Math.max(1, Math.round(dp)), 0x66FFFFFF);
        v.setBackground(g);
    }
}
