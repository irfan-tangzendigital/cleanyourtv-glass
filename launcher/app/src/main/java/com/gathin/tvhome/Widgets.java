package com.gathin.tvhome;

import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

/**
 * Focusable home strip: Now Playing, weather and prayer as pages in one translated track
 * (no ViewPager2). Outer left/right slides; OK on Now Playing enters the controls.
 */
final class Widgets {

    private final Context context;
    private final ViewGroup strip;
    private final FrameLayout viewport;
    private final LinearLayout track;
    private final LinearLayout dots;
    private final List<HomeWidget> items = new ArrayList<>();
    private final StripModel model = new StripModel();
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final boolean reducedMotion;
    private NowPlaying nowPlaying;
    private View nowPlayingPage;
    private boolean homeVisible;
    private boolean ready;
    private float touchDownX;
    private int lastPages = -1;
    private boolean layoutRetry;
    private final Runnable rotateTick = this::onRotateTick;

    Widgets(Context context, ViewGroup strip, double latitude, double longitude, String timezone,
            String place) {
        this.context = context.getApplicationContext();
        this.strip = strip;
        reducedMotion = bool(context, R.bool.reduced_motion, false);
        strip.setFocusable(true);
        strip.setFocusableInTouchMode(true);
        strip.setClickable(true);
        strip.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
        if (strip instanceof LinearLayout) {
            ((LinearLayout) strip).setOrientation(LinearLayout.VERTICAL);
            ((LinearLayout) strip).setGravity(Gravity.CENTER_HORIZONTAL);
        }
        viewport = new FrameLayout(context);
        viewport.setFocusable(false);
        viewport.setClipChildren(true);
        viewport.setClipToPadding(false);
        track = new LinearLayout(context);
        track.setOrientation(LinearLayout.HORIZONTAL);
        track.setGravity(Gravity.CENTER_VERTICAL);
        track.setFocusable(false);
        int pageH = pageHeight();
        viewport.addView(track, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, pageH));
        dots = new LinearLayout(context);
        dots.setOrientation(LinearLayout.HORIZONTAL);
        dots.setGravity(Gravity.CENTER);
        dots.setFocusable(false);
        float dp = context.getResources().getDisplayMetrics().density;
        LinearLayout.LayoutParams vlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, pageH);
        strip.addView(viewport, vlp);
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        dlp.topMargin = Math.round(6 * dp);
        strip.addView(dots, dlp);
        viewport.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
            if (r - l != or - ol) viewport.post(this::layoutPages);
        });
        strip.setOnFocusChangeListener((v, has) -> {
            model.setFocused(has || model.inner, SystemClock.elapsedRealtime());
            paintRings();
            if (has) stopRotate();
            else scheduleRotate();
        });
        strip.setOnTouchListener(this::onTouch);
        boolean weatherOn = bool(context, R.bool.weather_widget, true);
        boolean prayerOn = GlassProfile.prayerEnabled(
                bool(context, R.bool.prayer_widget, true), GlassProfile.hudHome(context));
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
        ready = true;
        applySlot();
        strip.setNextFocusDownId(R.id.grid);
    }

    void setNowPlaying(NowPlaying np) {
        nowPlaying = np;
    }

    void setNowPlayingPage(View page) {
        nowPlayingPage = page;
        lastPages = -1;
        if (page != null) {
            if (page.getParent() instanceof ViewGroup) {
                ((ViewGroup) page.getParent()).removeView(page);
            }
            page.setVisibility(View.GONE);
        }
    }

    void setHomeVisible(boolean visible) {
        homeVisible = visible;
        if (!visible) stopRotate();
        for (HomeWidget w : items) w.setHomeVisible(visible);
        applySlot();
        if (visible) scheduleRotate();
        if (!visible && nowPlaying != null) nowPlaying.setStripPageVisible(false);
    }

    /** Playback started or stopped: add or drop the Now Playing page. */
    void setNowPlaying(boolean playing) {
        boolean keep = strip.hasFocus() || model.inner;
        model.setPlaying(playing, SystemClock.elapsedRealtime());
        applySlot();
        if (keep && model.pageCount() > 0) {
            exitInnerVisual();
            strip.requestFocus();
        }
        scheduleRotate();
    }

    void applySlot() {
        applySlot(false);
    }

    void applySlot(boolean animate) {
        if (!ready) return;
        model.setWeather(hasId("weather"));
        model.setPrayer(hasId("prayer"));
        rebuildTrack();
        int n = model.pageCount();
        if (n == 0 || GlassProfile.fanHud(context)) {
            strip.setVisibility(View.GONE);
            stopRotate();
            notifyNowPlayingPage();
            return;
        }
        strip.setVisibility(View.VISIBLE);
        layoutPages();
        slideTo(model.index, animate);
        paintDots();
        paintRings();
        scheduleRotate();
    }

    boolean focusStrip() {
        if (model.pageCount() == 0 || strip.getVisibility() != View.VISIBLE) return false;
        exitInnerVisual();
        model.inner = false;
        strip.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
        return strip.requestFocus();
    }

    boolean hasStripFocus() {
        return strip.hasFocus() || model.inner;
    }

    boolean dispatchKey(KeyEvent event) {
        if (strip.getVisibility() != View.VISIBLE || model.pageCount() == 0) return false;
        if (!strip.hasFocus() && !model.inner) return false;
        int code = event.getKeyCode();
        if (code == KeyEvent.KEYCODE_ENTER || code == KeyEvent.KEYCODE_NUMPAD_ENTER) {
            code = StripModel.KEY_OK;
        }
        int act = model.onKey(code, event.getAction() == KeyEvent.ACTION_DOWN);
        switch (act) {
            case StripModel.ACT_NONE:
            case StripModel.ACT_LEAVE:
                return false;
            case StripModel.ACT_SLIDE:
                layoutPages();
                slideTo(model.index, true);
                paintDots();
                return true;
            case StripModel.ACT_ENTER:
                enterInner();
                return true;
            case StripModel.ACT_EXIT:
                exitInnerVisual();
                strip.requestFocus();
                paintRings();
                return true;
            case StripModel.ACT_PREV:
                if (nowPlaying != null) nowPlaying.stripPrevious();
                syncInner();
                return true;
            case StripModel.ACT_NEXT:
                if (nowPlaying != null) nowPlaying.stripNext();
                syncInner();
                return true;
            case StripModel.ACT_PLAY:
                if (nowPlaying != null) nowPlaying.stripTogglePlay();
                syncInner();
                return true;
            case StripModel.ACT_SEEK:
                if (nowPlaying != null) nowPlaying.stripSeek(model.seekDir);
                syncInner();
                return true;
            default:
                if (model.inner) syncInner();
                return true;
        }
    }

    private void enterInner() {
        strip.setDescendantFocusability(ViewGroup.FOCUS_AFTER_DESCENDANTS);
        syncInner();
    }

    private void syncInner() {
        if (nowPlaying == null) return;
        nowPlaying.stripSetScrub(model.inner && model.seek.scrub && model.control == StripModel.CTRL_SEEK);
        nowPlaying.stripFocusControl(model.control);
        paintRings();
    }

    private void exitInnerVisual() {
        model.inner = false;
        model.seek.reset();
        strip.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
        if (nowPlaying != null) {
            nowPlaying.stripSetScrub(false);
            nowPlaying.stripClearControlFocus();
        }
        paintRings();
    }

    private void onRotateTick() {
        if (model.tick(SystemClock.elapsedRealtime())) {
            slideTo(model.index, true);
            paintDots();
        }
        scheduleRotate();
    }

    private void scheduleRotate() {
        handler.removeCallbacks(rotateTick);
        if (!homeVisible || model.pageCount() < 2 || model.focused) return;
        if (model.playing && !model.manual && model.resumeAt == 0) return;
        handler.postDelayed(rotateTick, 250);
    }

    private void stopRotate() {
        handler.removeCallbacks(rotateTick);
    }

    private void rebuildTrack() {
        int sig = (model.playing ? 4 : 0) | (model.weather ? 2 : 0) | (model.prayer ? 1 : 0);
        if (sig == lastPages && track.getChildCount() == model.pageCount()) return;
        lastPages = sig;
        track.removeAllViews();
        if (model.playing && nowPlayingPage != null) {
            nowPlayingPage.setVisibility(View.VISIBLE);
            addPage(nowPlayingPage);
        }
        for (HomeWidget w : items) {
            if (w.hasContent()) addPage(w.view());
        }
    }

    private void addPage(View page) {
        if (page.getParent() instanceof ViewGroup) {
            ((ViewGroup) page.getParent()).removeView(page);
        }
        page.setVisibility(View.VISIBLE);
        FrameLayout slot = new FrameLayout(context);
        slot.setClipChildren(false);
        slot.setClipToPadding(false);
        FrameLayout.LayoutParams inner = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
        inner.gravity = Gravity.CENTER;
        slot.addView(page, inner);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(pageWidth(), pageHeight());
        track.addView(slot, lp);
    }

    void layoutPages() {
        int w = pageWidth();
        int h = pageHeight();
        ViewGroup.LayoutParams vlp = viewport.getLayoutParams();
        if (vlp != null && vlp.height != h) {
            vlp.height = h;
            viewport.setLayoutParams(vlp);
        }
        int n = track.getChildCount();
        if (n == 0) return;
        if (viewport.getWidth() <= 0 && strip.getWidth() <= 0) {
            if (!layoutRetry) {
                layoutRetry = true;
                viewport.post(() -> {
                    layoutRetry = false;
                    layoutPages();
                });
            }
        } else {
            layoutRetry = false;
        }
        for (int i = 0; i < n; i++) {
            View child = track.getChildAt(i);
            child.setVisibility(View.VISIBLE);
            ViewGroup.LayoutParams lp = child.getLayoutParams();
            if (lp == null) {
                lp = new LinearLayout.LayoutParams(w, h);
            } else {
                lp.width = w;
                lp.height = h;
            }
            child.setLayoutParams(lp);
            child.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY));
            child.layout(i * w, 0, (i + 1) * w, h);
            if (child instanceof ViewGroup && ((ViewGroup) child).getChildCount() > 0) {
                View inner = ((ViewGroup) child).getChildAt(0);
                ViewGroup.LayoutParams ilp = inner.getLayoutParams();
                if (ilp == null) {
                    ilp = new FrameLayout.LayoutParams(w, h);
                    inner.setLayoutParams(ilp);
                } else {
                    ilp.width = ViewGroup.LayoutParams.MATCH_PARENT;
                    ilp.height = ViewGroup.LayoutParams.MATCH_PARENT;
                }
                inner.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                        View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY));
                inner.layout(0, 0, w, h);
            }
        }
        ViewGroup.LayoutParams tlp = track.getLayoutParams();
        if (tlp != null) {
            tlp.width = w * n;
            tlp.height = h;
            track.setLayoutParams(tlp);
        }
        track.setTranslationX(-model.index * w);
    }

    private void slideTo(int index, boolean animate) {
        layoutPages();
        int w = pageWidth();
        float x = -index * w;
        track.animate().cancel();
        long ms = (animate && !reducedMotion) ? StripModel.SLIDE_MS : 0;
        if (ms == 0) track.setTranslationX(x);
        else track.animate().translationX(x).setDuration(ms).start();
        notifyNowPlayingPage();
    }

    private void notifyNowPlayingPage() {
        if (nowPlaying == null) return;
        boolean on = model.pageCount() > 0 && model.pageAt(model.index) == StripModel.PAGE_NOW_PLAYING;
        nowPlaying.setStripPageVisible(on);
    }

    private int pageWidth() {
        int w = viewport.getWidth();
        if (w <= 0) w = strip.getWidth();
        if (w <= 0) w = strip.getResources().getDisplayMetrics().widthPixels;
        return Math.max(1, w);
    }

    int pageHeight() {
        return strip.getResources().getDimensionPixelSize(R.dimen.strip_page_height);
    }

    int pageCount() {
        return model.pageCount();
    }

    int pageIndex() {
        return model.index;
    }

    int pageKind(int i) {
        return model.pageAt(i);
    }

    View pageView(int i) {
        View slot = track.getChildAt(i);
        if (slot instanceof ViewGroup && ((ViewGroup) slot).getChildCount() > 0) {
            return ((ViewGroup) slot).getChildAt(0);
        }
        return slot;
    }

    View pageSlot(int i) {
        return track.getChildAt(i);
    }

    private void paintDots() {
        dots.removeAllViews();
        int n = model.pageCount();
        dots.setVisibility(n > 1 ? View.VISIBLE : View.GONE);
        if (n <= 1) return;
        float dp = strip.getResources().getDisplayMetrics().density;
        int size = Math.round(6 * dp);
        int gap = Math.round(6 * dp);
        for (int i = 0; i < n; i++) {
            View dot = new View(context);
            GradientDrawable g = new GradientDrawable();
            g.setShape(GradientDrawable.OVAL);
            g.setColor(i == model.index ? 0xE6FFFFFF : 0x4DFFFFFF);
            dot.setBackground(g);
            dot.setFocusable(false);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(size, size);
            if (i > 0) lp.setMarginStart(gap);
            dots.addView(dot, lp);
        }
    }

    private void paintRings() {
        float dp = strip.getResources().getDisplayMetrics().density;
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(16 * dp);
        boolean outer = strip.hasFocus() && !model.inner;
        bg.setColor(0x00000000);
        bg.setStroke(Math.max(1, Math.round((outer ? 2 : 0) * dp)), outer ? 0x99FFFFFF : 0);
        viewport.setForeground(outer ? bg : null);
        if (nowPlaying != null) nowPlaying.stripControlRing(model.inner ? model.control : -1);
    }

    private boolean onTouch(View v, MotionEvent event) {
        if (model.inner) return false;
        int a = event.getActionMasked();
        if (a == MotionEvent.ACTION_DOWN) {
            touchDownX = event.getX();
            return true;
        }
        if (a == MotionEvent.ACTION_UP) {
            float dx = event.getX() - touchDownX;
            float min = 48 * v.getResources().getDisplayMetrics().density;
            if (dx > min) model.onKey(StripModel.KEY_LEFT, true);
            else if (dx < -min) model.onKey(StripModel.KEY_RIGHT, true);
            else return false;
            slideTo(model.index, true);
            paintDots();
            return true;
        }
        return a == MotionEvent.ACTION_MOVE;
    }

    private boolean hasId(String id) {
        for (HomeWidget w : items) {
            if (id.equals(w.id()) && w.hasContent()) return true;
        }
        return false;
    }

    private static boolean bool(Context context, int id, boolean fallback) {
        try {
            return context.getResources().getBoolean(id);
        } catch (RuntimeException e) {
            return fallback;
        }
    }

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
