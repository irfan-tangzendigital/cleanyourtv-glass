package com.gathin.tvhome;

import android.app.Activity;
import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextClock;
import android.widget.TextView;

/**
 * Fan profile ({@code glass_profile=fan}): Stark Tower cyan HUD over Jarvis video.
 * Default and Alfie TVs never call this.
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
    static final float CLOCK_SP = 56f;
    static final float DATE_SP = 14f;
    static final float HEADING_SP = 16f;
    static final int NP_WIDTH_DP = 340;

    private FanHome() {
    }

    static boolean themed(Context ctx) {
        return ctx != null && GlassProfile.isFan(ctx);
    }

    static void apply(Activity activity, View root, NowPlaying nowPlaying) {
        if (activity == null || root == null) return;
        try {
            View backdrop = root.findViewById(R.id.alfieBackdrop);
            if (backdrop != null) backdrop.setVisibility(View.GONE);
            View sky = root.findViewById(R.id.sky);
            if (sky != null) sky.setVisibility(View.GONE);
            View ambient = root.findViewById(R.id.ambient);
            if (ambient != null) ambient.setVisibility(View.GONE);
            int pad = Math.round(AlfieHome.PAD_DP * activity.getResources().getDisplayMetrics().density);
            View content = root.findViewById(R.id.homeContent);
            if (content != null) {
                content.setPaddingRelative(pad, pad, pad, content.getPaddingBottom());
            }
            layoutTopRow(root, activity);
            TextClock clock = root.findViewById(R.id.clock);
            if (clock != null) {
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
            if (strip != null) strip.setVisibility(View.GONE);
            View slot = root.findViewById(R.id.nowPlayingSlot);
            if (slot != null) slot.setVisibility(View.GONE);
            View gridWrap = root.findViewById(R.id.gridWrap);
            if (gridWrap != null) gridWrap.setVisibility(View.GONE);
            View column = root.findViewById(R.id.alfieColumn);
            if (column != null) {
                column.setVisibility(View.VISIBLE);
                AlfieHome.bindWeather(column.findViewById(R.id.alfieWeather), activity);
                View weather = column.findViewById(R.id.alfieWeather);
                if (weather != null) applyGlass(weather, false);
                View np = column.findViewById(R.id.npBlockAlfie);
                if (np == null) {
                    View npSlot = column.findViewById(R.id.alfieNowPlaying);
                    if (npSlot instanceof ViewGroup && ((ViewGroup) npSlot).getChildCount() > 0) {
                        np = ((ViewGroup) npSlot).getChildAt(0);
                    }
                }
                if (np != null) {
                    applyGlass(np, np.hasFocus());
                    tintSeeker(np);
                    if (nowPlaying != null && nowPlaying.isShown()) {
                        AlfieHome.syncFrom(nowPlaying, np);
                    } else {
                        AlfieHome.bindNowPlayingIdle(np);
                    }
                    AlfieHome.wireTransport(np, nowPlaying);
                    tintSeeker(np);
                }
            }
            styleTopButtons(root);
            reorderRows(root, activity);
            View dock = root.findViewById(R.id.alfieDock);
            if (dock instanceof ViewGroup) AlfieHome.bindDock((ViewGroup) dock, activity, true);
            View continueRow = root.findViewById(R.id.alfieContinue);
            if (continueRow instanceof ViewGroup) {
                AlfieHome.bindContinue((ViewGroup) continueRow, activity);
                paintHeading(continueRow.findViewById(R.id.alfieContinueTitle), true);
            }
            wireFanFocus(root);
        } catch (RuntimeException ignored) {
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
        if (AlfieHome.inDock(focus)) {
            if (code == KeyEvent.KEYCODE_DPAD_UP) {
                if (down) AlfieHome.focusContinueFromDock(root);
                return true;
            }
            if (code == KeyEvent.KEYCODE_DPAD_DOWN) return true;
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
                    if (np == null || !np.requestFocus()) {
                        View settings = root.findViewById(R.id.btnSettings);
                        if (settings != null) settings.requestFocus();
                    }
                }
                return true;
            }
            if (code == KeyEvent.KEYCODE_DPAD_LEFT || code == KeyEvent.KEYCODE_DPAD_RIGHT) {
                if (down) AlfieHome.moveContinue(focus, code == KeyEvent.KEYCODE_DPAD_RIGHT);
                return true;
            }
            if (code == KeyEvent.KEYCODE_DPAD_CENTER || code == KeyEvent.KEYCODE_ENTER
                    || code == KeyEvent.KEYCODE_NUMPAD_ENTER) {
                return false;
            }
        }
        return false;
    }

    private static void layoutTopRow(View root, Activity activity) {
        float dp = activity.getResources().getDisplayMetrics().density;
        View left = root.findViewById(R.id.leftBlock);
        if (left instanceof LinearLayout) {
            LinearLayout block = (LinearLayout) left;
            block.setOrientation(LinearLayout.HORIZONTAL);
            block.setGravity(Gravity.CENTER_VERTICAL);
            if (left.getLayoutParams() instanceof ViewGroup.MarginLayoutParams) {
                ((ViewGroup.MarginLayoutParams) left.getLayoutParams()).topMargin = 0;
            }
            for (int i = 0; i < block.getChildCount(); i++) {
                View child = block.getChildAt(i);
                int id = child.getId();
                if (id != R.id.clockStack && id != R.id.alfieColumn && id != R.id.greeting) {
                    child.setVisibility(View.GONE);
                }
            }
        }
        View clockStack = root.findViewById(R.id.clockStack);
        if (clockStack != null) {
            int p = Math.round(12 * dp);
            clockStack.setPadding(p, Math.round(8 * dp), p, Math.round(8 * dp));
            applyGlass(clockStack, false);
        }
        View column = root.findViewById(R.id.alfieColumn);
        if (column instanceof LinearLayout) {
            LinearLayout col = (LinearLayout) column;
            col.setOrientation(LinearLayout.HORIZONTAL);
            col.setGravity(Gravity.CENTER_VERTICAL | Gravity.END);
            ViewGroup.LayoutParams lp = col.getLayoutParams();
            if (lp != null) {
                lp.width = 0;
                if (lp instanceof LinearLayout.LayoutParams) {
                    ((LinearLayout.LayoutParams) lp).weight = 1f;
                    ((LinearLayout.LayoutParams) lp).setMarginStart(Math.round(16 * dp));
                }
                col.setLayoutParams(lp);
            }
            View weather = col.findViewById(R.id.alfieWeather);
            if (weather != null) {
                ViewGroup.LayoutParams wlp = weather.getLayoutParams();
                if (wlp != null) {
                    wlp.width = ViewGroup.LayoutParams.WRAP_CONTENT;
                    weather.setLayoutParams(wlp);
                }
                if (wlp instanceof ViewGroup.MarginLayoutParams) {
                    ((ViewGroup.MarginLayoutParams) wlp).setMarginEnd(Math.round(10 * dp));
                }
            }
            View npSlot = col.findViewById(R.id.alfieNowPlaying);
            if (npSlot != null) {
                ViewGroup.LayoutParams nlp = npSlot.getLayoutParams();
                if (nlp != null) {
                    nlp.width = Math.round(NP_WIDTH_DP * dp);
                    npSlot.setLayoutParams(nlp);
                }
            }
        }
    }

    private static void reorderRows(View root, Activity activity) {
        ViewGroup content = root.findViewById(R.id.homeContent);
        View dockScroll = root.findViewById(R.id.alfieDockScroll);
        View continueRow = root.findViewById(R.id.alfieContinue);
        if (content == null || dockScroll == null || continueRow == null) return;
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
        if (dockScroll != null) dockScroll.setVisibility(View.VISIBLE);
        View dock = root.findViewById(R.id.alfieDock);
        if (dock != null) dock.setVisibility(View.VISIBLE);
        continueRow.setVisibility(View.VISIBLE);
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

    private static void styleTopButtons(View root) {
        AlfieHome.styleTopButtons(root);
        View group = root.findViewById(R.id.topButtons);
        if (!(group instanceof ViewGroup)) return;
        ViewGroup buttons = (ViewGroup) group;
        for (int i = 0; i < buttons.getChildCount(); i++) {
            View b = buttons.getChildAt(i);
            b.setNextFocusDownId(R.id.npBlockAlfie);
        }
    }

    private static void wireFanFocus(View root) {
        View np = root.findViewById(R.id.npBlockAlfie);
        ViewGroup track = root.findViewById(R.id.alfieContinueTrack);
        ViewGroup dock = root.findViewById(R.id.alfieDock);
        View firstContinue = firstVisible(track);
        View firstDock = firstVisible(dock);
        if (np != null && firstContinue != null) {
            int cId = idOf(firstContinue);
            np.setNextFocusDownId(cId);
            View ribbon = np.findViewById(R.id.npRibbon);
            if (ribbon != null) ribbon.setNextFocusDownId(cId);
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
                    }
                }
            }
            if (dock != null) {
                for (int i = 0; i < dock.getChildCount(); i++) {
                    View tile = dock.getChildAt(i);
                    if (tile != null) tile.setNextFocusUpId(cId);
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
