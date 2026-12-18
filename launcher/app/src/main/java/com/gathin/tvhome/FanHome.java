package com.gathin.tvhome;

import android.app.Activity;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.os.Handler;
import android.os.Looper;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.AccelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.RelativeLayout;
import android.widget.TextClock;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/**
 * Fan / living / Alfie HUD ({@code glass_profile=fan}, {@code living} or {@code alfie}):
 * Stark Tower cyan HUD over a video bed, laid out for 960×540 dp (1920×1080 @ 320 dpi)
 * and holding at 1280×720 dp. Default TVs never call this. Living uses the cats clips;
 * Fan keeps Jarvis; Alfie uses the city clips on the same playback path as living.
 *
 * <p>Replay Jarvis startup + boot chime: tap the Home icon on the left rail while already
 * on Home, or {@code adb shell am start -n com.gathin.tvhome/.MainActivity --ez jarvis_replay_startup true}.
 * Left rail (top to bottom): Home, Inputs, Control Center, All Apps, Wi-Fi, Settings.
 * Long-press Home still opens Inputs. Standby wake ({@code SCREEN_OFF} → {@code SCREEN_ON}) also replays.
 */
final class FanHome {

    /** Dark navy-black glass. */
    static final int GLASS_FILL = 0xB0061220;
    static final int GLASS_FILL_FOCUS = 0xC8081422;
    /** Cyan hairline / focus ring. */
    static final int GLASS_STROKE = 0x5538D9FF;
    static final int GLASS_STROKE_FOCUS = 0xFF5CE1FF;
    /** Focused dock holographic fill. */
    static final int DOCK_GLOW_TOP = 0xFF38B6FF;
    static final int DOCK_GLOW_BOTTOM = 0xFF0D4F8B;
    static final int DOCK_GLOW_STROKE = 0xFF66E8FF;
    static final int CYAN = 0xFF5CE1FF;
    static final int WHITE = 0xFFFFFFFF;
    static final float CLOCK_SP = 34f;
    static final float DATE_SP = 11f;
    static final float HEADING_SP = 14f;
    /** Shared right-column width so Weather sits over Now Playing, both flush to the end. */
    static final int STACK_WIDTH_DP = 240;
    static final int WEATHER_WIDTH_DP = STACK_WIDTH_DP;
    static final int NP_WIDTH_DP = STACK_WIDTH_DP;
    static final int RAIL_W_DP = 44;
    static final int RAIL_X_DP = 14;
    /** Icon inside each rail button; button itself is {@link #RAIL_BUTTON_DP} square. */
    static final int RAIL_ICON_DP = 20;
    static final int RAIL_BUTTON_DP = 36;
    static final int LAUNCH_MS = 320;
    static final float LAUNCH_SCALE = 1.18f;
    /** Keep the zoom fully opaque this long, then fade to black. */
    static final int LAUNCH_HOLD_MS = 200;
    static final int LAUNCH_FADE_MS = 120;
    static final float LAUNCH_SCRIM_ALPHA = 1f;
    /** Zero-padded hours on Home and the Clock lock screen. */
    static final String TIME_12 = "hh:mm";
    static final String TIME_24 = "HH:mm";
    static final String HOUR_12 = "hh";
    static final String HOUR_24 = "HH";
    static final String MINUTE = "mm";
    static final long HUD_FADE_MS = 450;
    /** True while the HUD launch pulse is in flight: ignore double-taps. */
    static boolean launching;
    static View launchTile;
    private static final Handler launchHandler = new Handler(Looper.getMainLooper());
    private static Runnable launchDone;
    private static Runnable launchFade;
    static final int CONTENT_START_DP = 90;
    static final int CONTENT_END_DP = 22;
    static final int CONTENT_TOP_DP = 20;
    /** Lifts Continue Watching + Apps off the bottom bezel on 960×540 dp. */
    static final int CONTENT_BOTTOM_DP = 24;
    /** Living: hug the bezel so the cats sit above the tiles. */
    static final int LIVING_CONTENT_BOTTOM_DP = 8;
    /** Living dock / Continue Watching share this cell so more of the cats bed shows. */
    static final int LIVING_DOCK_TILE_W_DP = 96;
    static final int LIVING_DOCK_ICON_DP = 24;
    static final int LIVING_DOCK_MIN_H_DP = 56;
    static final int LIVING_DOCK_GAP_DP = 10;
    static final int LIVING_CONTINUE_CARD_W_DP = LIVING_DOCK_TILE_W_DP;
    static final int LIVING_CONTINUE_POSTER_H_DP = 54;
    /** App tiles visible in the living dock / Continue Watching viewport. */
    static final int LIVING_VISIBLE_APPS = 4;
    /**
     * 4 × 96dp + 3 × 10dp = 414dp. Continue Watching clips here so a fifth card
     * never runs under the 1.16-cropped cats.
     */
    static final int LIVING_CONTINUE_VIEWPORT_DP =
            LIVING_VISIBLE_APPS * LIVING_CONTINUE_CARD_W_DP
                    + (LIVING_VISIBLE_APPS - 1) * LIVING_DOCK_GAP_DP;
    /**
     * 4 app tiles (4 × 96dp + 3 × 10dp = 414dp), matching the Continue Watching
     * clip so the 4th tile's right edge sits on the 4th card. Extra pins scroll.
     */
    static final int LIVING_DOCK_VIEWPORT_DP = LIVING_CONTINUE_VIEWPORT_DP;
    /** Same as {@link #LIVING_DOCK_VIEWPORT_DP}; the cat-safe clip width. */
    static final int LIVING_ROWS_MAX_W_DP = LIVING_DOCK_VIEWPORT_DP;
    /** Wrapper around the living dock HSV so tiles cannot paint over the cats. */
    static final String LIVING_CLIP_TAG = "living-clip";
    /** Wrapper around the fan/alfie Apps HSV so tiles cannot paint past Continue Watching. */
    static final String HUD_APPS_CLIP_TAG = "hud-apps-clip";
    /** Open Arc Reactor band ends here; Continue Watching starts below. */
    static final int CORE_TOP_DP = 256;
    static final int CONTINUE_POSTER_H_DP = 72;
    static final int CONTINUE_CARD_W_DP = 128;
    /** Apps vs Continue Watching right edges may differ by this much. */
    static final float APPS_ALIGN_DP = 1f;
    /** XML {@code item_alfie_dock} marginEnd; living uses {@link #LIVING_DOCK_GAP_DP}. */
    static final int HUD_DOCK_GAP_DP = 12;
    /** Layout-time Apps align listener is attached once per Continue track. */
    private static final int APPS_ALIGN_TAG = R.id.alfieDockScroll;
    /** Coalesce align posts on the root. */
    private static final int HUD_ALIGN_PENDING = R.id.alfieContinueTitle;
    /** Last applied viewport width, stored on the clip host. */
    private static final int HUD_ALIGN_APPLIED = R.id.fanAppsTitle;
    /** Last natural (pre-align) Apps minus CW right edge, for tests and the report. */
    static int lastNaturalAppsOffsetPx;
    static boolean lastNaturalAppsClipped;
    static String lastAlignLog = "";

    private FanHome() {
    }

    static boolean themed(Context ctx) {
        return ctx != null && GlassProfile.fanHud(ctx);
    }

    /** Fan and Alfie compact Now Playing: clamp L/R at the ends and a HUD cyan focus ring. Living unchanged. */
    static boolean hudNpChrome(Context ctx) {
        return ctx != null && (GlassProfile.isFan(ctx) || GlassProfile.isAlfie(ctx));
    }

    /** GONE default strip/slot still has VISIBLE children FocusFinder will walk. */
    private static void lockHiddenFocus(View v) {
        if (v == null) return;
        v.setFocusable(false);
        v.setFocusableInTouchMode(false);
        if (v instanceof ViewGroup) {
            ((ViewGroup) v).setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
        }
    }

    static void apply(Activity activity, View root, NowPlaying nowPlaying) {
        if (activity == null || root == null) return;
        try {
            hideOpaqueLayers(root);
            float dp = activity.getResources().getDisplayMetrics().density;
            View content = root.findViewById(R.id.homeContent);
            if (content != null) {
                content.setBackgroundColor(Color.TRANSPARENT);
                int bottom = GlassProfile.isLiving(activity)
                        ? LIVING_CONTENT_BOTTOM_DP : CONTENT_BOTTOM_DP;
                content.setPaddingRelative(Math.round(CONTENT_START_DP * dp),
                        Math.round(CONTENT_TOP_DP * dp),
                        Math.round(CONTENT_END_DP * dp),
                        Math.round(bottom * dp));
            }
            layoutTopRow(root, activity, dp);
            TextClock clock = root.findViewById(R.id.clock);
            if (clock != null) {
                padHomeClock(clock);
                clock.setTextSize(TypedValue.COMPLEX_UNIT_SP, CLOCK_SP);
                clock.setLetterSpacing(-0.03f);
                clock.setTypeface(AlfieHome.font(activity, R.font.alfie_thin));
                clock.setTextColor(WHITE);
                clock.setShadowLayer(0f, 0f, 0f, 0);
            }
            TextClock date = root.findViewById(R.id.date);
            if (date != null) {
                date.setFormat12Hour(AlfieHome.DATE_FORMAT);
                date.setFormat24Hour(AlfieHome.DATE_FORMAT);
                date.setTextSize(TypedValue.COMPLEX_UNIT_SP, DATE_SP);
                date.setLetterSpacing(0.08f);
                date.setTypeface(AlfieHome.font(activity, R.font.alfie_light));
                date.setTextColor(0xE6FFFFFF);
            }
            View greeting = root.findViewById(R.id.greeting);
            if (greeting != null) greeting.setVisibility(View.GONE);
            View strip = root.findViewById(R.id.widgetRow);
            if (strip != null) {
                strip.setVisibility(View.GONE);
                lockHiddenFocus(strip);
            }
            View slot = root.findViewById(R.id.nowPlayingSlot);
            if (slot != null) {
                slot.setVisibility(View.GONE);
                lockHiddenFocus(slot);
            }
            View gridWrap = root.findViewById(R.id.gridWrap);
            if (gridWrap != null) gridWrap.setVisibility(View.GONE);
            View column = root.findViewById(R.id.alfieColumn);
            if (column != null) {
                column.setVisibility(View.VISIBLE);
                AlfieHome.bindWeather(column.findViewById(R.id.alfieWeather), activity);
                View weather = column.findViewById(R.id.alfieWeather);
                if (weather != null) {
                    compactFanWeather(weather, dp);
                    applyGlass(weather, false);
                }
                View np = column.findViewById(R.id.npBlockAlfie);
                if (np == null) {
                    View npSlot = column.findViewById(R.id.alfieNowPlaying);
                    if (npSlot instanceof ViewGroup && ((ViewGroup) npSlot).getChildCount() > 0) {
                        np = ((ViewGroup) npSlot).getChildAt(0);
                    }
                }
                if (np != null) {
                    stackFanTransport(np, dp);
                    if (hudNpChrome(activity)) paintNpFocus(np, np.hasFocus());
                    else applyGlass(np, np.hasFocus());
                    tintSeeker(np);
                    if (nowPlaying != null && nowPlaying.isShown()) {
                        AlfieHome.syncFrom(nowPlaying, np);
                    } else {
                        AlfieHome.bindNowPlayingIdle(np);
                    }
                    AlfieHome.wireTransport(np, nowPlaying);
                    tintSeeker(np);
                    stackFanTransport(np, dp);
                }
            }
            buildRail(root, activity, dp);
            reorderRows(root, activity, dp);
            // Wrap both HSVs at 4 cards before Watch Next binds. Living defers
            // bindHudRows until the cats clip ends, and onResume can populate
            // six cards against the XML match_parent width in that window.
            clipLivingRows(root, dp);
            JarvisBackdrop jarvis = activity instanceof MainActivity
                    ? ((MainActivity) activity).jarvis : null;
            Runnable rows = () -> bindHudRows(activity, root, dp);
            if (jarvis != null) jarvis.runAfterStartup(rows);
            else rows.run();
            wireFanFocus(root);
        } catch (RuntimeException ignored) {
        }
    }

    private static void bindHudRows(Activity activity, View root, float dp) {
        clipLivingRows(root, dp);
        View dock = root.findViewById(R.id.alfieDock);
        if (dock instanceof ViewGroup) AlfieHome.bindDock((ViewGroup) dock, activity, true);
        View continueRow = root.findViewById(R.id.alfieContinue);
        if (continueRow instanceof ViewGroup) {
            AlfieHome.bindContinue((ViewGroup) continueRow, activity);
            compactContinue((ViewGroup) continueRow, dp);
            paintHeading(continueRow.findViewById(R.id.alfieContinueTitle), true);
        }
        clipLivingRows(root, dp);
        scheduleHudAppsAlign(root);
    }

    /** Living: every pin, Apps last. The viewport clips; extras scroll. */
    static List<String> capLivingDock(List<String> keys) {
        List<String> out = new ArrayList<>();
        if (keys == null) {
            out.add(AlfieHome.APPS_KEY);
            return out;
        }
        for (String k : keys) {
            if (k == null || k.isEmpty()) continue;
            if (AlfieHome.APPS_KEY.equals(k) || "com.android.vending".equals(k)) continue;
            if (!out.contains(k)) out.add(k);
        }
        out.add(AlfieHome.APPS_KEY);
        return out;
    }

    /** Scroll only far enough to reveal {@code child}; no jump if it is already in view. */
    static void scrollLivingIntoView(HorizontalScrollView hsv, View child) {
        if (hsv == null || child == null) return;
        int w = hsv.getWidth();
        if (w <= 0) w = hsv.getMeasuredWidth();
        if (w <= 0) return;
        int x = hsv.getScrollX();
        int pad = Math.max(0, child.getWidth() / 8);
        int left = child.getLeft();
        int right = child.getRight();
        if (left - pad < x) hsv.smoothScrollTo(Math.max(0, left - pad), 0);
        else if (right + pad > x + w) hsv.smoothScrollTo(Math.max(0, right + pad - w), 0);
    }

    /** Whole-tile snap: the focused Apps tile stays fully inside the clipped viewport. */
    static void scrollHudTileIntoView(HorizontalScrollView hsv, View child) {
        if (hsv == null || child == null) return;
        int w = hsv.getWidth();
        if (w <= 0) w = hsv.getMeasuredWidth();
        if (w <= 0) return;
        int x = hsv.getScrollX();
        int left = child.getLeft();
        int right = child.getRight();
        if (left < x) hsv.smoothScrollTo(Math.max(0, left), 0);
        else if (right > x + w) hsv.smoothScrollTo(Math.max(0, right - w), 0);
    }

    private static final int[] HUD_IDS = {R.id.homeContent, R.id.fanRail, R.id.clockStack};

    static void hideHud(View root) {
        setHudAlpha(root, 0f, false);
    }

    static void revealHud(View root, boolean animate) {
        if (root == null) return;
        if (!animate) {
            setHudAlpha(root, 1f, false);
            return;
        }
        for (int id : HUD_IDS) {
            View v = root.findViewById(id);
            if (v == null) continue;
            v.animate().cancel();
            if (v.getAlpha() >= 0.99f) continue;
            v.animate().alpha(1f).setDuration(HUD_FADE_MS).start();
        }
    }

    static void setHudAlpha(View root, float alpha, boolean animate) {
        if (root == null) return;
        for (int id : HUD_IDS) {
            View v = root.findViewById(id);
            if (v == null) continue;
            v.animate().cancel();
            if (animate) v.animate().alpha(alpha).setDuration(HUD_FADE_MS).start();
            else v.setAlpha(alpha);
        }
    }

    static float hudAlpha(View root) {
        if (root == null) return 1f;
        View v = root.findViewById(R.id.homeContent);
        return v == null ? 1f : v.getAlpha();
    }

    static void padHomeClock(TextClock clock) {
        if (clock == null) return;
        clock.setFormat12Hour(TIME_12);
        clock.setFormat24Hour(TIME_24);
    }

    static void padLockClock(View root) {
        if (root == null) return;
        TextClock hour = root.findViewById(R.id.dreamClockHour);
        if (hour != null) {
            hour.setFormat12Hour(HOUR_12);
            hour.setFormat24Hour(HOUR_24);
        }
        TextClock minute = root.findViewById(R.id.dreamClockMinute);
        if (minute != null) {
            minute.setFormat12Hour(MINUTE);
            minute.setFormat24Hour(MINUTE);
        }
        TextClock clock = root.findViewById(R.id.dreamClock);
        if (clock != null) {
            clock.setFormat12Hour(TIME_12);
            clock.setFormat24Hour(TIME_24);
        }
    }

    static void hideOpaqueLayers(View root) {
        if (root == null) return;
        root.setBackgroundColor(Color.TRANSPARENT);
        View sky = root.findViewById(R.id.sky);
        if (sky instanceof SkyView) ((SkyView) sky).setIntensity(0);
        if (sky != null) sky.setVisibility(View.GONE);
        View backdrop = root.findViewById(R.id.alfieBackdrop);
        if (backdrop != null) backdrop.setVisibility(View.GONE);
        View ambient = root.findViewById(R.id.ambient);
        if (ambient != null) {
            ambient.setAlpha(0f);
            ambient.setVisibility(View.GONE);
        }
        View heroArt = root.findViewById(R.id.heroArt);
        if (heroArt != null) {
            heroArt.setAlpha(0f);
            heroArt.setVisibility(View.GONE);
        }
        View scrim = root.findViewById(R.id.heroScrim);
        if (scrim != null) scrim.setVisibility(View.GONE);
        View glass = root.findViewById(R.id.glass);
        if (glass != null) {
            glass.setAlpha(0f);
            glass.setVisibility(View.GONE);
        }
        View content = root.findViewById(R.id.homeContent);
        if (content != null) content.setBackgroundColor(Color.TRANSPARENT);
        View black = root.findViewById(R.id.jarvisBlack);
        View still = root.findViewById(R.id.jarvisStill);
        if (still != null && (black == null || black.getVisibility() != View.VISIBLE)) {
            still.setVisibility(View.VISIBLE);
        }
    }

    static void applyGlass(View card, boolean focused) {
        if (card == null) return;
        try {
            float dp = card.getResources().getDisplayMetrics().density;
            GradientDrawable bg = new GradientDrawable();
            bg.setCornerRadius(AlfieHome.CARD_RADIUS_DP * dp);
            bg.setColor(focused ? GLASS_FILL_FOCUS : GLASS_FILL);
            float strokeDp = focused ? 2.75f : 1f;
            int stroke = Math.max(1, Math.round(strokeDp * dp));
            bg.setStroke(stroke, focused ? GLASS_STROKE_FOCUS : GLASS_STROKE);
            card.setBackground(bg);
        } catch (RuntimeException ignored) {
        }
    }

    /**
     * Compact HUD Now Playing on fan/alfie: rest hairline, focused a cyan outline plus
     * outer glow so the widget itself reads as focused. Living still uses {@link #applyGlass}.
     */
    static void paintNpFocus(View card, boolean focused) {
        if (card == null) return;
        try {
            float dp = card.getResources().getDisplayMetrics().density;
            GradientDrawable inner = new GradientDrawable();
            inner.setCornerRadius(AlfieHome.CARD_RADIUS_DP * dp);
            inner.setColor(focused ? GLASS_FILL_FOCUS : GLASS_FILL);
            if (!focused) {
                inner.setStroke(Math.max(1, Math.round(dp)), GLASS_STROKE);
                card.setBackground(inner);
                return;
            }
            inner.setStroke(Math.max(3, Math.round(3.5f * dp)), GLASS_STROKE_FOCUS);
            GradientDrawable glow = new GradientDrawable();
            glow.setCornerRadius((AlfieHome.CARD_RADIUS_DP + 3f) * dp);
            glow.setColor(Color.TRANSPARENT);
            glow.setStroke(Math.max(2, Math.round(2.5f * dp)), 0x995CE1FF);
            LayerDrawable layer = new LayerDrawable(new Drawable[]{glow, inner});
            int inset = Math.max(2, Math.round(2 * dp));
            layer.setLayerInset(1, inset, inset, inset, inset);
            card.setBackground(layer);
        } catch (RuntimeException ignored) {
        }
    }

    static void applyDock(View tile, boolean on, float dp) {
        View card = tile == null ? null : tile.findViewById(R.id.alfieDockCard);
        if (card == null) card = tile;
        if (card == null) return;
        GradientDrawable g = on
                ? new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{DOCK_GLOW_TOP, DOCK_GLOW_BOTTOM})
                : new GradientDrawable();
        g.setCornerRadius(16 * dp);
        if (!on) g.setColor(GLASS_FILL);
        int stroke = on ? Math.max(3, Math.round(2.75f * dp)) : Math.max(1, Math.round(dp));
        g.setStroke(stroke, on ? DOCK_GLOW_STROKE : GLASS_STROKE);
        card.setBackground(g);
        TextView label = tile.findViewById(R.id.alfieDockLabel);
        if (label != null) {
            label.setTextColor(WHITE);
            label.setVisibility(View.VISIBLE);
            label.setIncludeFontPadding(false);
        }
    }

    static void topButtonFocus(View v, boolean has) {
        if (v == null) return;
        float dp = v.getResources().getDisplayMetrics().density;
        if (!has) {
            v.setBackgroundColor(Color.TRANSPARENT);
            return;
        }
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.OVAL);
        g.setColor(0x33061220);
        g.setStroke(Math.max(2, Math.round(2.5f * dp)), GLASS_STROKE_FOCUS);
        v.setBackground(g);
    }

    static boolean focusDownFromTop(View root) {
        if (root == null) return false;
        View np = root.findViewById(R.id.npBlockAlfie);
        if (np != null && np.getVisibility() == View.VISIBLE && np.requestFocus()) return true;
        if (AlfieHome.focusContinueFromDock(root)) return true;
        return AlfieHome.focusDockFromContinue(root);
    }

    static boolean inRail(View focus) {
        View cur = focus;
        for (int i = 0; i < 6 && cur != null; i++) {
            if (cur.getId() == R.id.fanRail) return true;
            if (!(cur.getParent() instanceof View)) break;
            cur = (View) cur.getParent();
        }
        return false;
    }

    /**
     * Continue Watching sits above the dock on fan: DOWN from continue lands on the
     * dock, UP from the dock returns to continue. Compact NP handling is shared.
     */
    static boolean onHomeNavKey(View root, KeyEvent event) {
        if (root == null || event == null) return false;
        View focus = root.findFocus();
        if (focus == null) return false;
        if (AlfieHome.inNowPlaying(focus)) return false;
        int code = event.getKeyCode();
        boolean down = event.getAction() == KeyEvent.ACTION_DOWN;
        boolean up = event.getAction() == KeyEvent.ACTION_UP;
        if (!down && !up) return false;
        if (inRail(focus)) {
            if (code == KeyEvent.KEYCODE_DPAD_RIGHT) {
                if (down) {
                    View clock = root.findViewById(R.id.clockStack);
                    View np = root.findViewById(R.id.npBlockAlfie);
                    if (clock == null || !clock.requestFocus()) {
                        if (np != null) np.requestFocus();
                    }
                }
                return true;
            }
            if (code == KeyEvent.KEYCODE_DPAD_LEFT) return true;
            if (code == KeyEvent.KEYCODE_DPAD_DOWN) {
                if (down) {
                    View next = railNeighbor(focus, true);
                    if (next == null || !next.requestFocus()) {
                        if (!AlfieHome.focusContinueFromDock(root)) AlfieHome.focusDockFromContinue(root);
                    }
                }
                return true;
            }
            if (code == KeyEvent.KEYCODE_DPAD_UP) {
                if (down) {
                    View prev = railNeighbor(focus, false);
                    if (prev != null) prev.requestFocus();
                }
                return true;
            }
            return false;
        }
        if (AlfieHome.inDock(focus)) {
            if (code == KeyEvent.KEYCODE_DPAD_UP) {
                if (down) AlfieHome.focusContinueFromDock(root);
                return true;
            }
            if (code == KeyEvent.KEYCODE_DPAD_DOWN) return true;
            if (code == KeyEvent.KEYCODE_DPAD_LEFT && isFirstVisible(root.findViewById(R.id.alfieDock), focus)) {
                if (down) focusRail(root);
                return true;
            }
            return false;
        }
        if (AlfieHome.inContinue(focus)) {
            if (code == KeyEvent.KEYCODE_DPAD_DOWN) {
                if (down) AlfieHome.focusDockFromContinue(root);
                return true;
            }
            if (code == KeyEvent.KEYCODE_DPAD_UP) {
                if (down) {
                    View np = root.findViewById(R.id.npBlockAlfie);
                    if (np == null || !np.requestFocus()) focusRail(root);
                }
                return true;
            }
            if (code == KeyEvent.KEYCODE_DPAD_LEFT) {
                if (isFirstVisible(root.findViewById(R.id.alfieContinueTrack), focus)) {
                    if (down) focusRail(root);
                    return true;
                }
                if (down) AlfieHome.moveContinue(focus, false);
                return true;
            }
            if (code == KeyEvent.KEYCODE_DPAD_RIGHT) {
                if (down) AlfieHome.moveContinue(focus, true);
                return true;
            }
            if (code == KeyEvent.KEYCODE_DPAD_CENTER || code == KeyEvent.KEYCODE_ENTER
                    || code == KeyEvent.KEYCODE_NUMPAD_ENTER) {
                return false;
            }
        }
        return false;
    }

    private static void layoutTopRow(View root, Activity activity, float dp) {
        View left = root.findViewById(R.id.leftBlock);
        if (left instanceof LinearLayout) {
            LinearLayout block = (LinearLayout) left;
            block.setOrientation(LinearLayout.VERTICAL);
            block.setGravity(Gravity.START | Gravity.TOP);
            ViewGroup.LayoutParams lp = block.getLayoutParams();
            if (lp != null) lp.width = ViewGroup.LayoutParams.WRAP_CONTENT;
            if (lp instanceof RelativeLayout.LayoutParams) {
                RelativeLayout.LayoutParams rp = (RelativeLayout.LayoutParams) lp;
                rp.addRule(RelativeLayout.ALIGN_PARENT_START);
                rp.removeRule(RelativeLayout.START_OF);
                rp.removeRule(RelativeLayout.LEFT_OF);
                rp.removeRule(RelativeLayout.END_OF);
                rp.topMargin = 0;
            }
            if (lp != null) block.setLayoutParams(lp);
            for (int i = 0; i < block.getChildCount(); i++) {
                View child = block.getChildAt(i);
                int id = child.getId();
                if (id != R.id.clockStack && id != R.id.greeting) {
                    child.setVisibility(View.GONE);
                }
            }
        }
        overlayClock(root, activity, dp);
        View column = root.findViewById(R.id.alfieColumn);
        View header = left == null ? null : (View) left.getParent();
        if (column instanceof LinearLayout && header instanceof RelativeLayout) {
            LinearLayout col = (LinearLayout) column;
            if (col.getParent() != header) {
                if (col.getParent() instanceof ViewGroup) {
                    ((ViewGroup) col.getParent()).removeView(col);
                }
                RelativeLayout.LayoutParams rp = new RelativeLayout.LayoutParams(
                        Math.round(STACK_WIDTH_DP * dp), ViewGroup.LayoutParams.WRAP_CONTENT);
                rp.addRule(RelativeLayout.ALIGN_PARENT_END);
                rp.addRule(RelativeLayout.ALIGN_PARENT_TOP);
                ((RelativeLayout) header).addView(col, rp);
            } else if (col.getLayoutParams() instanceof RelativeLayout.LayoutParams) {
                RelativeLayout.LayoutParams rp = (RelativeLayout.LayoutParams) col.getLayoutParams();
                rp.width = Math.round(STACK_WIDTH_DP * dp);
                rp.addRule(RelativeLayout.ALIGN_PARENT_END);
                rp.addRule(RelativeLayout.ALIGN_PARENT_TOP);
                col.setLayoutParams(rp);
            }
            col.setOrientation(LinearLayout.VERTICAL);
            col.setGravity(Gravity.END | Gravity.TOP);
            col.setVisibility(View.VISIBLE);
            View weather = col.findViewById(R.id.alfieWeather);
            if (weather != null) {
                LinearLayout.LayoutParams wlp = weather.getLayoutParams() instanceof LinearLayout.LayoutParams
                        ? (LinearLayout.LayoutParams) weather.getLayoutParams()
                        : new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
                wlp.width = ViewGroup.LayoutParams.MATCH_PARENT;
                wlp.setMarginEnd(0);
                wlp.topMargin = 0;
                wlp.bottomMargin = 0;
                weather.setLayoutParams(wlp);
            }
            View npSlot = col.findViewById(R.id.alfieNowPlaying);
            if (npSlot != null) {
                LinearLayout.LayoutParams nlp = npSlot.getLayoutParams() instanceof LinearLayout.LayoutParams
                        ? (LinearLayout.LayoutParams) npSlot.getLayoutParams()
                        : new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
                nlp.width = ViewGroup.LayoutParams.MATCH_PARENT;
                nlp.topMargin = Math.round(8 * dp);
                npSlot.setLayoutParams(nlp);
            }
        }
        View topButtons = root.findViewById(R.id.topButtons);
        if (topButtons != null) topButtons.setVisibility(View.GONE);
        View caption = root.findViewById(R.id.topButtonCaption);
        if (caption != null) caption.setVisibility(View.GONE);
    }

    /**
     * Clock + date sit at the same start as the left rail, with no pill/stroke.
     * Reparented onto the root so homeContent's 90 dp inset does not shove them in.
     */
    static void overlayClock(View root, Activity activity, float dp) {
        View clockStack = root.findViewById(R.id.clockStack);
        if (clockStack == null || !(root instanceof FrameLayout)) return;
        if (clockStack.getParent() != root) {
            if (clockStack.getParent() instanceof ViewGroup) {
                ((ViewGroup) clockStack.getParent()).removeView(clockStack);
            }
            FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                    Gravity.START | Gravity.TOP);
            lp.setMarginStart(Math.round(RAIL_X_DP * dp));
            lp.topMargin = Math.round(CONTENT_TOP_DP * dp);
            ((FrameLayout) root).addView(clockStack, lp);
        } else if (clockStack.getLayoutParams() instanceof FrameLayout.LayoutParams) {
            FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) clockStack.getLayoutParams();
            lp.gravity = Gravity.START | Gravity.TOP;
            lp.setMarginStart(Math.round(RAIL_X_DP * dp));
            lp.topMargin = Math.round(CONTENT_TOP_DP * dp);
            clockStack.setLayoutParams(lp);
        }
        clockStack.setBackground(null);
        clockStack.setPadding(0, 0, 0, 0);
        clockStack.setFocusable(true);
        clockStack.setFocusableInTouchMode(true);
        clockStack.setVisibility(View.VISIBLE);
    }

    static void stackFanTransport(View np, float dp) {
        if (!(np instanceof LinearLayout)) return;
        View controls = np.findViewById(R.id.npControls);
        if (controls == null) return;
        LinearLayout card = (LinearLayout) np;
        if (controls.getParent() == card) {
            widenFanMeta(np);
            return;
        }
        if (controls.getParent() instanceof ViewGroup) {
            ((ViewGroup) controls.getParent()).removeView(controls);
        }
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = Math.round(6 * dp);
        int at = Math.min(1, card.getChildCount());
        card.addView(controls, at, lp);
        if (controls instanceof LinearLayout) {
            ((LinearLayout) controls).setGravity(Gravity.CENTER);
        }
        widenFanMeta(np);
    }

    private static void widenFanMeta(View np) {
        View meta = np.findViewById(R.id.npMeta);
        View title = np.findViewById(R.id.npTitle);
        View artist = np.findViewById(R.id.npArtist);
        if (title != null) {
            ViewGroup.LayoutParams tlp = title.getLayoutParams();
            if (tlp != null) {
                tlp.width = ViewGroup.LayoutParams.MATCH_PARENT;
                title.setLayoutParams(tlp);
            }
        }
        if (artist != null) {
            ViewGroup.LayoutParams alp = artist.getLayoutParams();
            if (alp != null) {
                alp.width = ViewGroup.LayoutParams.MATCH_PARENT;
                artist.setLayoutParams(alp);
            }
        }
        if (meta != null && meta.getLayoutParams() instanceof LinearLayout.LayoutParams) {
            LinearLayout.LayoutParams mlp = (LinearLayout.LayoutParams) meta.getLayoutParams();
            mlp.width = 0;
            mlp.weight = 1f;
            meta.setLayoutParams(mlp);
        }
    }

    private static void buildRail(View root, Activity activity, float dp) {
        if (!(root instanceof FrameLayout)) return;
        FrameLayout host = (FrameLayout) root;
        LinearLayout rail = root.findViewById(R.id.fanRail);
        if (rail == null) {
            rail = new LinearLayout(activity);
            rail.setId(R.id.fanRail);
            rail.setOrientation(LinearLayout.VERTICAL);
            rail.setGravity(Gravity.CENTER_HORIZONTAL);
            int pad = Math.round(4 * dp);
            rail.setPadding(pad, pad, pad, pad);
            rail.setClipToPadding(false);
            rail.setClipChildren(false);
            FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                    Math.round(RAIL_W_DP * dp), ViewGroup.LayoutParams.WRAP_CONTENT,
                    Gravity.START | Gravity.CENTER_VERTICAL);
            lp.setMarginStart(Math.round(RAIL_X_DP * dp));
            host.addView(rail, lp);
        }
        host.setClipChildren(false);
        applyGlass(rail, false);
        rail.setClipChildren(false);
        rail.setClipToPadding(false);
        rail.setVisibility(View.VISIBLE);
        if (rail.findViewById(R.id.fanRailHome) == null) {
            ImageView home = railButton(activity, R.id.fanRailHome, R.drawable.ic_home_settings, "Home", dp);
            home.setOnClickListener(v -> {
                if (activity instanceof MainActivity && ((MainActivity) activity).jarvis != null) {
                    ((MainActivity) activity).jarvis.replayStartup();
                }
            });
            rail.addView(home);
        }
        if (rail.findViewById(R.id.fanRailInputs) == null) {
            ImageView inputsBtn = railButton(activity, R.id.fanRailInputs, R.drawable.ic_input,
                    activity.getString(R.string.inputs), dp);
            inputsBtn.setOnClickListener(v -> InputsLaunch.open(activity));
            rail.addView(inputsBtn);
        }
        adoptIntoRail(rail, root.findViewById(R.id.btnControlCenter),
                R.drawable.ic_control_center, dp);
        if (rail.findViewById(R.id.fanRailApps) == null) {
            ImageView apps = railButton(activity, R.id.fanRailApps, R.drawable.ic_apps, "Apps", dp);
            apps.setOnClickListener(v -> {
                ViewGroup dock = root.findViewById(R.id.alfieDock);
                if (dock != null && dock.getChildCount() > 0) {
                    View last = dock.getChildAt(dock.getChildCount() - 1);
                    if (last != null) {
                        last.requestFocus();
                        last.performClick();
                    }
                }
            });
            rail.addView(apps);
        }
        if (rail.findViewById(R.id.fanRailWifi) == null) {
            ImageView wifi = railButton(activity, R.id.fanRailWifi, R.drawable.ic_wifi,
                    activity.getString(R.string.wifi), dp);
            wifi.setOnClickListener(v -> {
                View pill = root.findViewById(R.id.btnWifi);
                if (pill != null) pill.performClick();
            });
            rail.addView(wifi);
        }
        adoptIntoRail(rail, root.findViewById(R.id.btnSettings),
                R.drawable.ic_settings, dp);
        orderRail(rail,
                rail.findViewById(R.id.fanRailHome),
                rail.findViewById(R.id.fanRailInputs),
                rail.findViewById(R.id.btnControlCenter),
                rail.findViewById(R.id.fanRailApps),
                rail.findViewById(R.id.fanRailWifi),
                rail.findViewById(R.id.btnSettings));
        View home = rail.findViewById(R.id.fanRailHome);
        View inputsBtn = rail.findViewById(R.id.fanRailInputs);
        if (home != null && inputsBtn != null) {
            home.setOnLongClickListener(v -> {
                inputsBtn.performClick();
                return true;
            });
        }
        View wifiPill = root.findViewById(R.id.btnWifi);
        if (wifiPill != null && wifiPill.getParent() != rail) wifiPill.setVisibility(View.GONE);
        View reorder = root.findViewById(R.id.btnReorder);
        if (reorder != null) reorder.setVisibility(View.GONE);
        View library = root.findViewById(R.id.btnLibraryTop);
        if (library != null) library.setVisibility(View.GONE);
        View inputs = root.findViewById(R.id.btnInputs);
        if (inputs != null && inputs.getParent() != rail) inputs.setVisibility(View.GONE);
        for (int i = 0; i < rail.getChildCount(); i++) {
            View b = rail.getChildAt(i);
            b.setOnFocusChangeListener((view, focused) -> topButtonFocus(view, focused));
        }
    }

    /** Home, Inputs, Control Center, All Apps, Wi-Fi, Settings. */
    private static void orderRail(LinearLayout rail, View... buttons) {
        if (rail == null) return;
        for (View b : buttons) {
            if (b == null) continue;
            if (b.getParent() == rail) rail.removeView(b);
            rail.addView(b);
        }
    }

    private static void adoptIntoRail(LinearLayout rail, View button, int icon, float dp) {
        if (button == null || button.getParent() == rail) {
            if (button != null) {
                button.setVisibility(View.VISIBLE);
                styleRailButton(button, icon, dp);
            }
            return;
        }
        if (button.getParent() instanceof ViewGroup) {
            ((ViewGroup) button.getParent()).removeView(button);
        }
        button.setVisibility(View.VISIBLE);
        styleRailButton(button, icon, dp);
        rail.addView(button);
    }

    private static ImageView railButton(Activity activity, int id, int icon, String label, float dp) {
        ImageView iv = new ImageView(activity);
        iv.setId(id);
        iv.setContentDescription(label);
        styleRailButton(iv, icon, dp);
        return iv;
    }

    private static void styleRailButton(View b, int icon, float dp) {
        int side = Math.round(RAIL_BUTTON_DP * dp);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(side, side);
        lp.topMargin = Math.round(4 * dp);
        lp.bottomMargin = Math.round(4 * dp);
        lp.gravity = Gravity.CENTER_HORIZONTAL;
        b.setLayoutParams(lp);
        int pad = Math.round((RAIL_BUTTON_DP - RAIL_ICON_DP) / 2f * dp);
        b.setPadding(pad, pad, pad, pad);
        b.setFocusable(true);
        b.setFocusableInTouchMode(true);
        b.setClickable(true);
        b.setBackgroundColor(Color.TRANSPARENT);
        Drawable d = null;
        try {
            d = b.getContext().getDrawable(icon);
        } catch (RuntimeException ignored) {
        }
        int iconPx = Math.round(RAIL_ICON_DP * dp);
        if (d != null) {
            d = d.mutate();
            d.setBounds(0, 0, iconPx, iconPx);
            d.setTint(WHITE);
        }
        if (b instanceof ImageView) {
            ImageView iv = (ImageView) b;
            if (d != null) iv.setImageDrawable(d);
            else iv.setImageResource(icon);
            iv.setImageTintList(ColorStateList.valueOf(WHITE));
            iv.setAdjustViewBounds(false);
            iv.setCropToPadding(true);
            iv.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        } else if (b instanceof TextView) {
            TextView tv = (TextView) b;
            tv.setText("");
            tv.setGravity(Gravity.CENTER);
            tv.setCompoundDrawablePadding(0);
            tv.setCompoundDrawables(d, null, null, null);
            tv.setCompoundDrawableTintList(ColorStateList.valueOf(WHITE));
        }
    }

    private static void reorderRows(View root, Activity activity, float dp) {
        ViewGroup content = root.findViewById(R.id.homeContent);
        View dockScroll = livingClipHost(root.findViewById(R.id.alfieDockScroll));
        View continueRow = root.findViewById(R.id.alfieContinue);
        if (content == null || dockScroll == null || continueRow == null) return;
        View found = root.findViewById(R.id.fanCoreSpacer);
        if (found == null) {
            found = new View(activity);
            found.setId(R.id.fanCoreSpacer);
            found.setBackgroundColor(Color.TRANSPARENT);
            found.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            content.addView(found, 1);
        }
        final View spacer = found;
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        spacer.setLayoutParams(slp);
        int dockAt = content.indexOfChild(dockScroll);
        int continueAt = content.indexOfChild(continueRow);
        if (dockAt >= 0 && continueAt > dockAt) {
            content.removeView(continueRow);
            content.addView(continueRow, dockAt);
        }
        if (root.findViewById(R.id.fanAppsTitle) == null && dockScroll.getParent() == content) {
            TextView apps = new TextView(activity);
            apps.setId(R.id.fanAppsTitle);
            apps.setText(R.string.fan_apps);
            paintHeading(apps, false);
            int dockNow = content.indexOfChild(dockScroll);
            content.addView(apps, Math.max(0, dockNow));
        }
        dockScroll.setVisibility(View.VISIBLE);
        View dock = root.findViewById(R.id.alfieDock);
        if (dock != null) dock.setVisibility(View.VISIBLE);
        continueRow.setVisibility(View.VISIBLE);
        if (continueRow.getLayoutParams() instanceof ViewGroup.MarginLayoutParams) {
            ((ViewGroup.MarginLayoutParams) continueRow.getLayoutParams()).topMargin = 0;
        }
    }

    /** Living 4-card / 4-tile viewport in px. */
    static int livingViewportPx(View v) {
        if (v == null) return 1;
        return Math.max(1, Math.round(LIVING_CONTINUE_VIEWPORT_DP
                * v.getResources().getDisplayMetrics().density));
    }

    /**
     * Living: clip Continue Watching HSV and Apps HSV to four cells. homeContent
     * has clipChildren=false, so each HSV gets its own host. Called before bind,
     * after bind, and on every resume so a MATCH_PARENT measure cannot leak a
     * fifth card and drag Apps with it.
     */
    static void clipLivingRows(View root, float dp) {
        if (root == null || !GlassProfile.isLiving(root.getContext())) return;
        int cwMax = livingViewportPx(root);
        clipLivingRow(root.findViewById(R.id.alfieContinue), cwMax);
        wrapLivingClip(root.findViewById(R.id.alfieContinueScroll), cwMax);
        wrapHudAppsClip(root.findViewById(R.id.alfieDockScroll), cwMax);
        clipGroup(root.findViewById(R.id.alfieDockScroll));
        clipGroup(root.findViewById(R.id.alfieDock));
        clipGroup(root.findViewById(R.id.alfieContinueScroll));
        clipGroup(root.findViewById(R.id.alfieContinueTrack));
        View cwHost = clipHost(root.findViewById(R.id.alfieContinueScroll));
        if (cwHost != null) clipGroup(cwHost);
        View dockHsv = root.findViewById(R.id.alfieDockScroll);
        View cwHsv = root.findViewById(R.id.alfieContinueScroll);
        if (dockHsv instanceof HorizontalScrollView) {
            dockHsv.setOverScrollMode(View.OVER_SCROLL_NEVER);
        }
        if (cwHsv instanceof HorizontalScrollView) {
            cwHsv.setOverScrollMode(View.OVER_SCROLL_NEVER);
        }
        View apps = root.findViewById(R.id.fanAppsTitle);
        if (apps != null && apps.getLayoutParams() instanceof ViewGroup.MarginLayoutParams) {
            ((ViewGroup.MarginLayoutParams) apps.getLayoutParams()).topMargin = Math.round(4 * dp);
            apps.setLayoutParams(apps.getLayoutParams());
        }
    }

    private static void clipGroup(View v) {
        if (v instanceof ViewGroup) {
            ((ViewGroup) v).setClipChildren(true);
            ((ViewGroup) v).setClipToPadding(true);
        }
    }

    private static void clipLivingRow(View v, int max) {
        if (v == null) return;
        clipGroup(v);
        ViewGroup.LayoutParams lp = v.getLayoutParams();
        if (lp instanceof LinearLayout.LayoutParams) {
            LinearLayout.LayoutParams ll = (LinearLayout.LayoutParams) lp;
            if (ll.width != max || ll.gravity != Gravity.START) {
                ll.width = max;
                ll.gravity = Gravity.START;
                v.setLayoutParams(ll);
            }
        } else if (lp != null && lp.width != max) {
            lp.width = max;
            v.setLayoutParams(lp);
        }
        pinClipBounds(v, max);
    }

    /**
     * homeContent has clipChildren=false (fan glow). Living docks therefore need their
     * own host that clips, or every extra pin paints over the cats.
     */
    static void wrapLivingClip(View hsv, int max) {
        wrapClip(hsv, max, LIVING_CLIP_TAG);
    }

    static void wrapHudAppsClip(View hsv, int max) {
        wrapClip(hsv, max, HUD_APPS_CLIP_TAG);
    }

    private static void wrapClip(View hsv, int max, String tag) {
        if (hsv == null || tag == null) return;
        ViewGroup parent = hsv.getParent() instanceof ViewGroup ? (ViewGroup) hsv.getParent() : null;
        if (parent == null) return;
        if (tag.equals(parent.getTag())) {
            clipLivingRow(parent, max);
            // Width only — clipBounds on the HSV cuts scrolled children.
            ViewGroup.LayoutParams hsvLp = hsv.getLayoutParams();
            if (hsvLp != null && hsvLp.width != max) {
                hsvLp.width = max;
                hsv.setLayoutParams(hsvLp);
            }
            clipGroup(hsv);
            pinClipBounds(parent, max);
            return;
        }
        int index = parent.indexOfChild(hsv);
        ViewGroup.LayoutParams old = hsv.getLayoutParams();
        parent.removeView(hsv);
        FrameLayout wrap = new FrameLayout(hsv.getContext());
        wrap.setTag(tag);
        wrap.setClipChildren(true);
        wrap.setClipToPadding(true);
        // Pin the HSV itself, not MATCH_PARENT of the wrap: a wrap that still
        // reports the 1920px homeContent width must not stretch the viewport.
        hsv.setLayoutParams(new FrameLayout.LayoutParams(
                max, ViewGroup.LayoutParams.WRAP_CONTENT));
        wrap.addView(hsv);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(max,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.gravity = Gravity.START;
        if (old instanceof ViewGroup.MarginLayoutParams) {
            ViewGroup.MarginLayoutParams m = (ViewGroup.MarginLayoutParams) old;
            lp.topMargin = m.topMargin;
            lp.bottomMargin = m.bottomMargin;
        }
        parent.addView(wrap, Math.max(0, index), lp);
        clipGroup(wrap);
        clipGroup(hsv);
        pinClipBounds(wrap, max);
    }

    static View livingClipHost(View hsv) {
        return clipHost(hsv);
    }

    static View clipHost(View hsv) {
        if (hsv != null && hsv.getParent() instanceof View) {
            Object tag = ((View) hsv.getParent()).getTag();
            if (LIVING_CLIP_TAG.equals(tag) || HUD_APPS_CLIP_TAG.equals(tag)) {
                return (View) hsv.getParent();
            }
        }
        return hsv;
    }

    private static void pinClipBounds(View v, int max) {
        if (v == null || max <= 0) return;
        v.setClipToOutline(true);
        Runnable pin = () -> {
            int w = v.getWidth();
            if (w <= 0) w = v.getMeasuredWidth();
            // A stale MATCH_PARENT layout still reports the full homeContent
            // width; never let clipBounds grow past the intended viewport.
            if (w <= 0 || w > max) w = max;
            int h = v.getHeight();
            if (h <= 0) h = v.getMeasuredHeight();
            if (h <= 0) h = Math.round(120 * v.getResources().getDisplayMetrics().density);
            v.setClipBounds(new Rect(0, 0, w, Math.max(h, 1)));
        };
        pin.run();
        v.post(pin);
    }


    /** One-row weather chip: tighter padding so the vertical stack clears Continue Watching. */
    private static void compactFanWeather(View weather, float dp) {
        int h = Math.round(4 * dp);
        int vPad = Math.round(4 * dp);
        weather.setPaddingRelative(h, vPad, h, vPad);
        View highLow = weather.findViewById(R.id.wxHighLow);
        if (highLow != null) highLow.setVisibility(View.GONE);
    }

    static void compactContinue(ViewGroup row, float dp) {
        ViewGroup track = row.findViewById(R.id.alfieContinueTrack);
        if (track == null) return;
        boolean living = row.getContext() != null && GlassProfile.isLiving(row.getContext());
        int cardW = Math.round((living ? LIVING_CONTINUE_CARD_W_DP : CONTINUE_CARD_W_DP) * dp);
        int posterH = Math.round((living ? LIVING_CONTINUE_POSTER_H_DP : CONTINUE_POSTER_H_DP) * dp);
        for (int i = 0; i < track.getChildCount(); i++) {
            View card = track.getChildAt(i);
            if (card == null) continue;
            ViewGroup.LayoutParams lp = card.getLayoutParams();
            if (lp != null) {
                lp.width = cardW;
                card.setLayoutParams(lp);
            }
            View poster = card.findViewById(R.id.alfieItemPoster);
            if (poster != null) {
                ViewGroup.LayoutParams pp = poster.getLayoutParams();
                if (pp != null) {
                    pp.height = posterH;
                    poster.setLayoutParams(pp);
                }
            }
            if (living) {
                View episode = card.findViewById(R.id.alfieItemEpisode);
                if (episode != null) episode.setVisibility(View.GONE);
                View bar = card.findViewById(R.id.alfieItemProgress);
                if (bar != null) bar.setVisibility(View.GONE);
                if (lp instanceof ViewGroup.MarginLayoutParams) {
                    ((ViewGroup.MarginLayoutParams) lp).setMarginEnd(
                            Math.round(LIVING_DOCK_GAP_DP * dp));
                    card.setLayoutParams(lp);
                }
            }
        }
        if (living && track.getChildCount() > 0) {
            View last = track.getChildAt(track.getChildCount() - 1);
            if (last != null && last.getLayoutParams() instanceof ViewGroup.MarginLayoutParams) {
                ((ViewGroup.MarginLayoutParams) last.getLayoutParams()).setMarginEnd(0);
                last.setLayoutParams(last.getLayoutParams());
            }
        }
        scheduleHudAppsAlign(AlfieHome.findRoot(row));
    }

    /** Re-query Watch Next and re-align Apps after Home comes back. */
    static void refreshHudMedia(Activity activity, View root) {
        if (activity == null || root == null || !GlassProfile.hudHome(activity)) return;
        float dp = activity.getResources().getDisplayMetrics().density;
        clipLivingRows(root, dp);
        View continueRow = root.findViewById(R.id.alfieContinue);
        if (continueRow instanceof ViewGroup) {
            AlfieHome.bindContinue((ViewGroup) continueRow, activity);
            compactContinue((ViewGroup) continueRow, dp);
        }
        clipLivingRows(root, dp);
        scheduleHudAppsAlign(root);
    }

    /**
     * HUD profiles clip the Apps HSV to the measured Continue Watching visible
     * span and size tiles so a whole number fits. Re-runs whenever CW or the
     * dock changes.
     */
    static void noteHudAppsDirty(View dock) {
        if (dock == null) return;
        dock.setTag(HUD_ALIGN_APPLIED, null);
        View hsv = dock.getParent() instanceof View ? (View) dock.getParent() : null;
        View host = clipHost(hsv);
        if (host != null) host.setTag(HUD_ALIGN_APPLIED, null);
    }

    static void scheduleHudAppsAlign(View root) {
        if (root == null) return;
        Context ctx = root.getContext();
        if (ctx == null || !GlassProfile.hudHome(ctx)) return;
        View track = root.findViewById(R.id.alfieContinueTrack);
        View dock = root.findViewById(R.id.alfieDock);
        if (track == null || dock == null) return;
        attachHudAppsAlignListeners(root, track, dock);
        if (Boolean.TRUE.equals(root.getTag(HUD_ALIGN_PENDING))) return;
        root.setTag(HUD_ALIGN_PENDING, Boolean.TRUE);
        root.post(() -> {
            root.setTag(HUD_ALIGN_PENDING, null);
            alignHudAppsToContinue(root);
        });
    }

    private static void attachHudAppsAlignListeners(View root, View track, View dock) {
        if (track.getTag(APPS_ALIGN_TAG) == null) {
            track.setTag(APPS_ALIGN_TAG, Boolean.TRUE);
            View.OnLayoutChangeListener l = (v, a, b, c, d, e, f, g, h) -> scheduleHudAppsAlign(root);
            track.addOnLayoutChangeListener(l);
            dock.addOnLayoutChangeListener(l);
            View hsv = root.findViewById(R.id.alfieDockScroll);
            View cw = root.findViewById(R.id.alfieContinueScroll);
            if (hsv != null) hsv.addOnLayoutChangeListener(l);
            if (cw != null) cw.addOnLayoutChangeListener(l);
        }
        View hsv = root.findViewById(R.id.alfieDockScroll);
        View host = clipHost(hsv);
        if (host != null && host != hsv && host.getTag(APPS_ALIGN_TAG) == null) {
            host.setTag(APPS_ALIGN_TAG, Boolean.TRUE);
            host.addOnLayoutChangeListener((v, a, b, c, d, e, f, g, h) -> scheduleHudAppsAlign(root));
        }
    }

    static void alignHudAppsToContinue(View root) {
        if (root == null) return;
        Context ctx = root.getContext();
        if (ctx == null || !GlassProfile.hudHome(ctx)) return;
        ViewGroup dock = root.findViewById(R.id.alfieDock);
        ViewGroup track = root.findViewById(R.id.alfieContinueTrack);
        if (dock == null || track == null) return;
        if (dock.getChildCount() == 0) return;
        if (GlassProfile.isLiving(ctx)) {
            clipLivingRows(root, ctx.getResources().getDisplayMetrics().density);
            if (track.getChildCount() == 0) return;
            View firstCw = track.getChildAt(0);
            int lastI = Math.min(LIVING_VISIBLE_APPS, track.getChildCount()) - 1;
            View lastCw = lastI >= 0 ? track.getChildAt(lastI) : firstCw;
            if (firstCw == null || lastCw == null) return;
            lastNaturalAppsOffsetPx = hudAppsOffsetPx(root);
            lastNaturalAppsClipped = hudAppsClipped(root) || hudAppsPartialAtRest(root);
            applyHudAppsClip(root, dock, track, firstCw, lastCw);
            return;
        }
        if (track.getChildCount() == 0) return;
        View firstCw = track.getChildAt(0);
        View lastCw = lastFullyVisibleCw(root, track);
        if (firstCw == null || lastCw == null) return;
        if (firstCw.getWidth() <= 0 || lastCw.getWidth() <= 0) return;
        lastNaturalAppsOffsetPx = hudAppsOffsetPx(root);
        lastNaturalAppsClipped = hudAppsClipped(root) || hudAppsPartialAtRest(root);
        applyHudAppsClip(root, dock, track, firstCw, lastCw);
    }

    /**
     * Apps clip-host right minus last fully visible Continue Watching card right,
     * in root coordinates. Before the clip wrap exists this is the unclipped HSV.
     */
    static int hudAppsOffsetPx(View root) {
        if (root == null) return 0;
        View hsv = root.findViewById(R.id.alfieDockScroll);
        ViewGroup track = root.findViewById(R.id.alfieContinueTrack);
        if (hsv == null || track == null || track.getChildCount() == 0) return 0;
        View lastCw = lastFullyVisibleCw(root, track);
        if (lastCw == null || lastCw.getWidth() <= 0) return 0;
        View host = clipHost(hsv);
        int hostW = host.getWidth();
        if (hostW <= 0) hostW = host.getMeasuredWidth();
        int hostRight = offsetX(root, host, false) + hostW;
        int cwRight = offsetX(root, lastCw, false) + lastCw.getWidth();
        return hostRight - cwRight;
    }

    static boolean hudAppsClipped(View root) {
        if (root == null) return false;
        View hsv = root.findViewById(R.id.alfieDockScroll);
        if (hsv == null) return false;
        View host = clipHost(hsv);
        int visRight = offsetX(root, host, true) + Math.max(host.getWidth(), host.getMeasuredWidth());
        int screen = root.getWidth();
        if (screen > 0 && visRight > screen + 1) return true;
        return hudAppsPartialAtRest(root);
    }

    /** True when a tile intersects the Apps viewport but is not fully inside it. */
    static boolean hudAppsPartialAtRest(View root) {
        if (root == null) return false;
        ViewGroup dock = root.findViewById(R.id.alfieDock);
        View hsv = root.findViewById(R.id.alfieDockScroll);
        if (dock == null || hsv == null || dock.getChildCount() == 0) return false;
        View host = clipHost(hsv);
        int visLeft = offsetX(root, host, true);
        int visW = host.getWidth();
        if (visW <= 0) visW = host.getMeasuredWidth();
        if (visW <= 0) return false;
        int visRight = visLeft + visW;
        int slop = 1;
        for (int i = 0; i < dock.getChildCount(); i++) {
            View tile = dock.getChildAt(i);
            if (tile == null || tile.getWidth() <= 0) continue;
            int left = offsetX(root, tile, true);
            int right = left + tile.getWidth();
            boolean intersects = right > visLeft + slop && left < visRight - slop;
            boolean contained = left >= visLeft - slop && right <= visRight + slop;
            if (intersects && !contained) return true;
        }
        return false;
    }

    static View lastFullyVisibleCw(View root, ViewGroup track) {
        if (track == null || track.getChildCount() == 0) return null;
        if (root != null && GlassProfile.isLiving(root.getContext())) {
            int last = Math.min(LIVING_VISIBLE_APPS, track.getChildCount()) - 1;
            return last >= 0 ? track.getChildAt(last) : null;
        }
        View hsv = root == null ? null : root.findViewById(R.id.alfieContinueScroll);
        View host = clipHost(hsv);
        int hostW = host != null ? host.getWidth() : 0;
        if (hostW <= 0 && host != null) hostW = host.getMeasuredWidth();
        int hsvW = hsv != null ? hsv.getWidth() : 0;
        if (hsvW <= 0 && hsv != null) hsvW = hsv.getMeasuredWidth();
        int visW = hostW > 0 ? hostW : hsvW;
        // Unmeasured: do not fall back to the 1920px screen — that treats every
        // card as visible and expands Apps to the full track (living + HUD race).
        if (visW <= 0) return null;
        int visRight = offsetX(root, host != null ? host : hsv, true) + visW;
        View last = null;
        for (int i = 0; i < track.getChildCount(); i++) {
            View c = track.getChildAt(i);
            if (c == null || c.getWidth() <= 0) continue;
            int right = offsetX(root, c, true) + c.getWidth();
            if (right <= visRight + 1) last = c;
            else break;
        }
        return last != null ? last : track.getChildAt(0);
    }

    /** Children of {@code row} fully inside {@code viewport} (clip host or HSV). */
    static int fullyVisibleCount(View root, ViewGroup row, View viewport) {
        if (root == null || row == null || viewport == null) return 0;
        int visLeft = offsetX(root, viewport, true);
        int visW = viewport.getWidth();
        if (visW <= 0) visW = viewport.getMeasuredWidth();
        if (visW <= 0) return 0;
        int visRight = visLeft + visW;
        int n = 0;
        int slop = 1;
        for (int i = 0; i < row.getChildCount(); i++) {
            View c = row.getChildAt(i);
            if (c == null) continue;
            int w = c.getWidth();
            if (w <= 0) w = c.getMeasuredWidth();
            if (w <= 0 && c.getLayoutParams() != null) w = c.getLayoutParams().width;
            if (w <= 0) continue;
            int left = offsetX(root, c, true);
            int right = left + w;
            if (left >= visLeft - slop && right <= visRight + slop) n++;
        }
        return n;
    }

    private static void applyHudAppsClip(View root, ViewGroup dock, ViewGroup track,
            View firstCw, View lastCw) {
        int cwLeft = offsetX(root, firstCw, false);
        int lastW = lastCw.getWidth() > 0 ? lastCw.getWidth() : lastCw.getMeasuredWidth();
        int cwRight = offsetX(root, lastCw, false) + lastW;
        int viewport = cwRight - cwLeft;
        int n = dock.getChildCount();
        if (GlassProfile.isLiving(root.getContext())) {
            int cap = livingViewportPx(root);
            if (viewport <= n || lastW <= 0) viewport = cap;
            else viewport = Math.min(viewport, cap);
        }
        lastAlignLog = "n=" + n + " cwLeft=" + cwLeft + " cwRight=" + cwRight
                + " viewport=" + viewport + " lastCwW=" + lastW
                + " lastCwI=" + track.indexOfChild(lastCw);
        if (viewport <= n || n <= 0) return;
        View hsv = root.findViewById(R.id.alfieDockScroll);
        if (hsv == null) return;
        wrapHudAppsClip(hsv, viewport);
        View host = clipHost(hsv);
        attachHudAppsAlignListeners(root, track, dock);
        clipGroup(hsv);
        clipGroup(dock);
        if (hsv instanceof HorizontalScrollView) {
            hsv.setOverScrollMode(View.OVER_SCROLL_NEVER);
            ((ViewGroup) hsv).setClipChildren(true);
            ((ViewGroup) hsv).setClipToPadding(true);
        }
        if (host instanceof ViewGroup) {
            ((ViewGroup) host).setClipChildren(true);
            ((ViewGroup) host).setClipToPadding(true);
        }
        // Clip the non-scrolling wrap only. Pinning clipBounds on the HSV
        // cuts scrolled tiles: Robolectric (and some devices) apply that rect
        // in content space, so rest ∩ scroll leaves a hole on the right.
        pinClipBounds(host, viewport);

        float dp = dock.getResources().getDisplayMetrics().density;
        int pref = hudDockTilePrefPx(dock);
        int minGap = Math.round((GlassProfile.isLiving(dock.getContext())
                ? LIVING_DOCK_GAP_DP : HUD_DOCK_GAP_DP) * dp);
        int nFit = 1;
        while (nFit < n) {
            int need = (nFit + 1) * pref + nFit * minGap;
            if (need > viewport) break;
            nFit++;
        }
        int tw;
        int gap;
        int extra;
        if (nFit <= 1) {
            tw = viewport;
            gap = 0;
            extra = 0;
            nFit = 1;
        } else {
            int slack = viewport - nFit * pref;
            gap = slack / (nFit - 1);
            if (gap < minGap) gap = minGap;
            extra = viewport - nFit * pref - gap * (nFit - 1);
            tw = pref;
            if (extra < 0) {
                int inner = viewport - minGap * (nFit - 1);
                tw = Math.max(1, inner / nFit);
                gap = minGap;
                extra = inner - tw * nFit;
            }
        }
        Integer applied = host.getTag(HUD_ALIGN_APPLIED) instanceof Integer
                ? (Integer) host.getTag(HUD_ALIGN_APPLIED) : null;
        View firstTile = dock.getChildAt(0);
        int firstW = firstTile != null && firstTile.getLayoutParams() != null
                ? firstTile.getLayoutParams().width : 0;
        int firstGap = 0;
        if (firstTile != null && firstTile.getLayoutParams() instanceof ViewGroup.MarginLayoutParams) {
            firstGap = ((ViewGroup.MarginLayoutParams) firstTile.getLayoutParams()).getMarginEnd();
        }
        int expectW = tw + (extra > 0 ? 1 : 0);
        int expectGap = n <= 1 ? 0 : gap;
        if (applied != null && applied == viewport && firstW == expectW && firstGap == expectGap) {
            lastAlignLog += " skip-same tw=" + tw + " nFit=" + nFit + " gap=" + gap;
            pinClipBounds(host, viewport);
            return;
        }

        ViewGroup.LayoutParams dlp = dock.getLayoutParams();
        if (dlp != null && dlp.width != ViewGroup.LayoutParams.WRAP_CONTENT) {
            dlp.width = ViewGroup.LayoutParams.WRAP_CONTENT;
            dock.setLayoutParams(dlp);
        }
        for (int i = 0; i < n; i++) {
            View tile = dock.getChildAt(i);
            if (tile == null) continue;
            int w = tw + (i < extra ? 1 : 0);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    w, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.weight = 0f;
            lp.setMarginEnd(i == n - 1 ? 0 : gap);
            tile.setMinimumWidth(w);
            tile.setLayoutParams(lp);
            tile.forceLayout();
        }
        host.setTag(HUD_ALIGN_APPLIED, viewport);
        lastAlignLog += " tw=" + tw + " gap=" + gap + " nFit=" + nFit + " extra=" + extra
                + " pref=" + pref + " lp0=" + dock.getChildAt(0).getLayoutParams().width;
        dock.forceLayout();
        dock.requestLayout();
        hsv.forceLayout();
        hsv.requestLayout();
        host.forceLayout();
        host.requestLayout();
    }

    /** Same formula {@code paintDock} uses (96dp living tiles, 120dp+ otherwise). */
    static int hudDockTilePrefPx(View dock) {
        if (dock == null) return 1;
        float dp = dock.getResources().getDisplayMetrics().density;
        if (GlassProfile.isLiving(dock.getContext())) {
            return Math.round(LIVING_DOCK_TILE_W_DP * dp);
        }
        float screen = dock.getResources().getDisplayMetrics().widthPixels;
        int side = Math.round(AlfieHome.PAD_DP * dp);
        int gap = Math.round(10 * dp);
        return Math.max(Math.round(120 * dp), (int) ((screen - side * 2 - gap * 6) / 7f));
    }

    /** Layout X of {@code child} in {@code root}. {@code visual} subtracts HSV scroll. */
    static int offsetX(View root, View child, boolean visual) {
        int x = 0;
        View cur = child;
        for (int i = 0; i < 16 && cur != null && cur != root; i++) {
            x += cur.getLeft();
            if (visual && cur instanceof HorizontalScrollView) {
                x -= ((HorizontalScrollView) cur).getScrollX();
            }
            if (!(cur.getParent() instanceof View)) break;
            cur = (View) cur.getParent();
        }
        return x;
    }

    private static void paintHeading(TextView title, boolean cyanAccent) {
        if (title == null) return;
        title.setTextColor(WHITE);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, HEADING_SP);
        title.setTypeface(AlfieHome.font(title.getContext(), R.font.alfie_light));
        title.setLetterSpacing(0.04f);
        if (cyanAccent) {
            title.setShadowLayer(6f, 0f, 0f, 0x665CE1FF);
        }
    }

    private static void wireFanFocus(View root) {
        View np = root.findViewById(R.id.npBlockAlfie);
        View clock = root.findViewById(R.id.clockStack);
        ViewGroup track = root.findViewById(R.id.alfieContinueTrack);
        ViewGroup dock = root.findViewById(R.id.alfieDock);
        ViewGroup rail = root.findViewById(R.id.fanRail);
        View firstContinue = firstVisible(track);
        View firstDock = firstVisible(dock);
        int railId = rail != null ? idOf(rail.getChildAt(0)) : View.NO_ID;
        if (clock != null && railId != View.NO_ID) clock.setNextFocusLeftId(railId);
        if (np != null && railId != View.NO_ID) np.setNextFocusLeftId(railId);
        if (rail != null) {
            int right = clock != null ? idOf(clock) : (np != null ? idOf(np) : View.NO_ID);
            int n = rail.getChildCount();
            for (int i = 0; i < n; i++) {
                View b = rail.getChildAt(i);
                if (right != View.NO_ID) b.setNextFocusRightId(right);
                if (i > 0) b.setNextFocusUpId(idOf(rail.getChildAt(i - 1)));
                else b.setNextFocusUpId(idOf(b));
                if (i < n - 1) b.setNextFocusDownId(idOf(rail.getChildAt(i + 1)));
                else if (firstContinue != null) b.setNextFocusDownId(idOf(firstContinue));
            }
        }
        if (np != null && firstContinue != null) {
            int cId = idOf(firstContinue);
            np.setNextFocusDownId(cId);
            View ribbon = np.findViewById(R.id.npRibbon);
            if (ribbon != null) ribbon.setNextFocusDownId(cId);
            if (railId != View.NO_ID) np.setNextFocusUpId(railId);
        }
        if (firstContinue != null && firstDock != null) {
            int dId = idOf(firstDock);
            int cId = idOf(firstContinue);
            if (track != null) {
                for (int i = 0; i < track.getChildCount(); i++) {
                    View card = track.getChildAt(i);
                    if (card != null) {
                        card.setNextFocusDownId(dId);
                        if (np != null) card.setNextFocusUpId(idOf(np));
                        if (i == 0 && railId != View.NO_ID) card.setNextFocusLeftId(railId);
                    }
                }
            }
            if (dock != null) {
                for (int i = 0; i < dock.getChildCount(); i++) {
                    View tile = dock.getChildAt(i);
                    if (tile != null) {
                        tile.setNextFocusUpId(cId);
                        if (i == 0 && railId != View.NO_ID) tile.setNextFocusLeftId(railId);
                    }
                }
            }
        }
    }

    static void tintSeeker(View np) {
        if (np == null) return;
        View ribbon = np.findViewById(R.id.npRibbon);
        if (ribbon instanceof GlassCurrentView) {
            ((GlassCurrentView) ribbon).setAccent(CYAN);
        }
        View bar = np.findViewById(R.id.npRibbonFrame);
        if (bar != null) bar.setVisibility(View.VISIBLE);
    }

    static void tintProgress(View bar) {
        if (bar == null) return;
        bar.setBackgroundColor(CYAN);
    }

    /**
     * Same accelerating 1.0→1.18 zoom as All Apps, walked from the clicked dock tile,
     * Continue Watching card, or All Apps drawer tile so every fan launch uses this path.
     */
    static void launchFrom(View from, Runnable go) {
        if (from == null) {
            if (go != null) go.run();
            return;
        }
        if (!themed(from.getContext())) {
            if (go != null) go.run();
            return;
        }
        View root = findLaunchRoot(from);
        // All Apps never gets MainActivity.onResume, so a leftover Home pulse must not
        // swallow the click. Clear only the guard; do not cancel this new pulse.
        if (root != null && root.getId() == R.id.alfieAppsRoot) launching = false;
        pulseThen(root, go);
    }

    static View findLaunchRoot(View from) {
        if (from == null) return null;
        View cur = from;
        for (int i = 0; i < 24 && cur != null; i++) {
            int id = cur.getId();
            if (id == R.id.root || id == R.id.alfieAppsRoot) return cur;
            if (!(cur.getParent() instanceof View)) break;
            cur = (View) cur.getParent();
        }
        Context ctx = from.getContext();
        if (ctx instanceof Activity) {
            Activity a = (Activity) ctx;
            View root = a.findViewById(R.id.root);
            if (root != null) return root;
            View apps = a.findViewById(R.id.alfieAppsRoot);
            if (apps != null) return apps;
            return a.findViewById(android.R.id.content);
        }
        return from.getRootView();
    }

    static void pulseThen(View root, Runnable go) {
        if (!themed(root == null ? null : root.getContext()) || root == null) {
            if (go != null) go.run();
            return;
        }
        if (launching) return;
        launching = true;
        launchTile = root.findFocus();
        flashTile(launchTile);
        View scrim = ensureLaunchScrim(root);
        scrim.animate().cancel();
        scrim.setAlpha(0f);
        scrim.setVisibility(View.VISIBLE);
        final boolean[] fired = {false};
        Runnable done = () -> {
            if (fired[0]) return;
            fired[0] = true;
            if (go != null) go.run();
            Context ctx = root.getContext();
            if (ctx instanceof Activity) {
                try {
                    ((Activity) ctx).overridePendingTransition(
                            android.R.anim.fade_in, android.R.anim.fade_out);
                } catch (RuntimeException ignored) {
                }
            }
        };
        launchDone = done;
        int w = root.getWidth() > 0 ? root.getWidth() : Math.max(root.getMeasuredWidth(), 1);
        int h = root.getHeight() > 0 ? root.getHeight() : Math.max(root.getMeasuredHeight(), 1);
        root.setPivotX(w / 2f);
        root.setPivotY(h / 2f);
        root.animate().cancel();
        root.setAlpha(1f);
        root.animate().scaleX(LAUNCH_SCALE).scaleY(LAUNCH_SCALE)
                .setDuration(LAUNCH_MS)
                .setInterpolator(new AccelerateInterpolator())
                .start();
        launchFade = () -> {
            if (fired[0]) return;
            scrim.animate().cancel();
            scrim.animate().alpha(LAUNCH_SCRIM_ALPHA)
                    .setDuration(LAUNCH_FADE_MS)
                    .setInterpolator(new AccelerateInterpolator())
                    .start();
        };
        launchHandler.removeCallbacks(done);
        launchHandler.removeCallbacks(launchFade);
        launchHandler.postDelayed(launchFade, LAUNCH_HOLD_MS);
        launchHandler.postDelayed(done, LAUNCH_MS);
    }

    static void resetLaunchPulse(View root) {
        launching = false;
        if (launchDone != null) {
            launchHandler.removeCallbacks(launchDone);
            launchDone = null;
        }
        if (launchFade != null) {
            launchHandler.removeCallbacks(launchFade);
            launchFade = null;
        }
        if (launchTile != null) {
            try {
                launchTile.setForeground(launchTileFg);
            } catch (RuntimeException ignored) {
            }
            launchTile = null;
            launchTileFg = null;
        }
        if (root == null) return;
        root.animate().cancel();
        root.setScaleX(1f);
        root.setScaleY(1f);
        root.setAlpha(1f);
        for (int id : HUD_IDS) {
            View v = root.findViewById(id);
            if (v == null) continue;
            v.animate().cancel();
            v.setScaleX(1f);
            v.setScaleY(1f);
            v.setAlpha(1f);
        }
        View scrim = root.findViewById(R.id.fanLaunchScrim);
        if (scrim != null) {
            scrim.animate().cancel();
            scrim.setAlpha(0f);
            scrim.setVisibility(View.GONE);
        }
        View glow = root.findViewById(R.id.fanLaunchGlow);
        if (glow != null) {
            glow.animate().cancel();
            glow.setAlpha(0f);
            glow.setVisibility(View.GONE);
        }
    }

    private static Drawable launchTileFg;

    private static void flashTile(View tile) {
        if (tile == null) return;
        float dp = tile.getResources().getDisplayMetrics().density;
        try {
            launchTileFg = tile.getForeground();
        } catch (RuntimeException e) {
            launchTileFg = null;
        }
        GradientDrawable ring = new GradientDrawable();
        ring.setColor(0x3300E5FF);
        ring.setStroke(Math.max(2, Math.round(2f * dp)), CYAN);
        ring.setCornerRadius(16 * dp);
        try {
            tile.setForeground(ring);
        } catch (RuntimeException ignored) {
        }
    }

    private static View ensureLaunchScrim(View root) {
        View scrim = root.findViewById(R.id.fanLaunchScrim);
        if (scrim != null) return scrim;
        if (!(root instanceof FrameLayout)) return root;
        View v = new View(root.getContext());
        v.setId(R.id.fanLaunchScrim);
        v.setBackgroundColor(0xFF000000);
        v.setAlpha(0f);
        v.setVisibility(View.GONE);
        v.setClickable(false);
        v.setFocusable(false);
        v.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        ((FrameLayout) root).addView(v, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        return v;
    }

    private static View railNeighbor(View focus, boolean down) {
        ViewGroup rail = null;
        View cur = focus;
        for (int i = 0; i < 6 && cur != null; i++) {
            if (cur.getId() == R.id.fanRail && cur instanceof ViewGroup) {
                rail = (ViewGroup) cur;
                break;
            }
            if (!(cur.getParent() instanceof View)) break;
            cur = (View) cur.getParent();
        }
        if (rail == null) return null;
        int at = -1;
        for (int i = 0; i < rail.getChildCount(); i++) {
            if (rail.getChildAt(i) == focus || isDescendant(rail.getChildAt(i), focus)) {
                at = i;
                break;
            }
        }
        if (at < 0) return null;
        int next = down ? at + 1 : at - 1;
        if (next < 0 || next >= rail.getChildCount()) return null;
        return rail.getChildAt(next);
    }

    private static boolean isDescendant(View parent, View child) {
        View cur = child;
        for (int i = 0; i < 6 && cur != null; i++) {
            if (cur == parent) return true;
            if (!(cur.getParent() instanceof View)) break;
            cur = (View) cur.getParent();
        }
        return false;
    }

    private static boolean focusRail(View root) {
        ViewGroup rail = root.findViewById(R.id.fanRail);
        if (rail == null) return false;
        for (int i = 0; i < rail.getChildCount(); i++) {
            View b = rail.getChildAt(i);
            if (b != null && b.getVisibility() == View.VISIBLE && b.requestFocus()) return true;
        }
        return false;
    }

    private static boolean isFirstVisible(ViewGroup group, View focus) {
        View first = firstVisible(group);
        if (first == null || focus == null) return false;
        View cur = focus;
        for (int i = 0; i < 6 && cur != null; i++) {
            if (cur == first) return true;
            if (!(cur.getParent() instanceof View)) break;
            cur = (View) cur.getParent();
        }
        return false;
    }

    private static View firstVisible(ViewGroup group) {
        if (group == null) return null;
        for (int i = 0; i < group.getChildCount(); i++) {
            View c = group.getChildAt(i);
            if (c != null && c.getVisibility() == View.VISIBLE) return c;
        }
        return null;
    }

    private static int idOf(View v) {
        if (v == null) return View.NO_ID;
        if (v.getId() == View.NO_ID) v.setId(View.generateViewId());
        return v.getId();
    }
}
