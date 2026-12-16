package com.gathin.tvhome;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.InputDevice;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.annotation.LooperMode;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

/**
 * Alfie home compact Now Playing: the card is one Home D-pad item; OK enters
 * control mode, Back leaves it, and Play/Pause follows PlaybackState.
 */
@RunWith(org.robolectric.RobolectricTestRunner.class)
@Config(sdk = 30, qualifiers = "w1920dp-h1080dp-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
public class AlfieNowPlayingFocusTest {

    private static final int W = 1920;
    private static final int H = 1080;

    private ActivityController<MainActivity> controller;
    private MainActivity activity;
    private View root;
    private View card;
    private View prev;
    private View play;
    private View next;
    private View ribbon;

    @Before
    public void startAlfie() {
        Activity seed = Robolectric.buildActivity(Activity.class).create().get();
        GlassProfile.set(seed, GlassProfile.ALFIE);
        JarvisBackdrop.skipCodec = true;
        seed.getSharedPreferences(AlfieHome.DOCK_PREFS, 0).edit().clear().commit();
        Intent i = new Intent().putExtra(GlassProfile.EXTRA, GlassProfile.ALFIE);
        controller = Robolectric.buildActivity(MainActivity.class, i);
        activity = controller.create().start().resume().get();
        root = activity.findViewById(R.id.root);
        AlfieHome.bindDock(activity.findViewById(R.id.alfieDock), activity, false);
        card = activity.findViewById(R.id.npBlockAlfie);
        AlfieHome.bindNowPlaying(card, "Play Date", "Melanie Martinez", null, 138_000, 239_000, true);
        AlfieHome.prepareNpFocus(card);
        layout();
        prev = card.findViewById(R.id.npPrevious);
        play = card.findViewById(R.id.npPlay);
        next = card.findViewById(R.id.npNext);
        ribbon = card.findViewById(R.id.npRibbon);
    }

    @After
    public void reset() {
        Activity seed = Robolectric.buildActivity(Activity.class).create().get();
        GlassProfile.set(seed, GlassProfile.DEFAULT);
        JarvisBackdrop.skipCodec = false;
        if (controller != null) controller.destroy();
    }

    @Test
    public void cardIsSingleFocusableUntilOkEntersControl() {
        assertTrue(card.isFocusable());
        assertTrue(card.isFocusableInTouchMode());
        assertFalse(AlfieHome.npInControl(card));
        assertFalse(play.isFocusable());
        assertFalse(prev.isFocusable());
        assertFalse(ribbon.isFocusable());
        assertTrue(card.requestFocus());
        assertTrue(card.hasFocus());

        press(KeyEvent.KEYCODE_DPAD_CENTER);
        assertTrue(AlfieHome.npInControl(card));
        assertTrue("OK must focus play/pause first", play.hasFocus());
        assertTrue(play.isFocusable());
        assertTrue(play.isFocusableInTouchMode());
        assertTrue(AlfieHome.lastNpLog, AlfieHome.lastNpLog.contains("control=enter"));
    }

    @Test
    public void cardFocusPaintsDockMatchingWhiteOutline() {
        card.clearFocus();
        layout();
        assertTrue(card.requestFocus());
        layout();
        assertTrue(card.hasFocus());
        Drawable focusedBg = card.getBackground();
        assertTrue("alfie NP focus ring, was "
                        + (focusedBg == null ? "null" : focusedBg.getClass().getName()),
                focusedBg instanceof GradientDrawable || focusedBg instanceof LayerDrawable);
        int focusedHits = cyanHits(card);
        assertTrue("focused NP card needs the fan cyan glass edge, hits=" + focusedHits, focusedHits > 12);
        assertTrue(AlfieHome.enterNpControl(card));
        layout();
        assertTrue(play.hasFocus());
        int controlHits = cyanHits(card);
        assertTrue("control mode must drop the card ring so play's ring reads, hits=" + controlHits,
                controlHits <= 12);
        press(KeyEvent.KEYCODE_BACK);
        layout();
        assertTrue(card.hasFocus());
        int backHits = cyanHits(card);
        assertTrue("Back to the card must restore the cyan outline, hits=" + backHits, backHits > 12);
    }

    @Test
    public void playPauseDiscIsGreySoWhiteFocusRingReads() {
        assertTrue(AlfieHome.enterNpControl(card));
        layout();
        assertTrue(play.requestFocus());
        layout();
        GradientDrawable disc = discOf(play);
        assertTrue("play background should be a grey disc", disc != null);
        assertEquals(AlfieHome.NP_PLAY_DISC, fillOf(disc));
        int w = play.getWidth();
        int h = play.getHeight();
        assertTrue("play size " + w + "x" + h, w > 16 && h > 16);
        play.setLayerType(View.LAYER_TYPE_SOFTWARE, null);
        Bitmap bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        play.draw(new Canvas(bmp));
        boolean grey = false;
        boolean white = false;
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int p = bmp.getPixel(x, y);
                if (Color.alpha(p) < 80) continue;
                int sum = Color.red(p) + Color.green(p) + Color.blue(p);
                if (sum > 200 && sum < 420) grey = true;
                if (sum > 600) white = true;
            }
        }
        assertTrue("play disc should be medium grey, not white", grey);
        assertTrue("focused play needs a white glyph or ring", white);
    }

    @Test
    public void controlModeClampsLeftOnPreviousAndRightOnNext() {
        assertTrue(AlfieHome.enterNpControl(card));
        layout();
        assertTrue(prev.requestFocus());
        press(KeyEvent.KEYCODE_DPAD_LEFT);
        assertTrue("LEFT past previous must stay on previous, focus=" + id(root.findFocus()),
                prev.hasFocus());
        assertTrue(next.requestFocus());
        press(KeyEvent.KEYCODE_DPAD_RIGHT);
        assertTrue("RIGHT past next must stay on next, focus=" + id(root.findFocus()),
                next.hasFocus());
        press(KeyEvent.KEYCODE_DPAD_UP);
        assertTrue("UP must leave the end button to a neighbour",
                play.hasFocus() || card.hasFocus() || ribbon.hasFocus());
    }

    @Test
    public void controlModeClampsThroughDispatchAfterRebindAndHeldRepeat() {
        assertTrue(AlfieHome.enterNpControl(card));
        layout();
        assertTrue(prev.requestFocus());
        layout();
        pressRemote(KeyEvent.KEYCODE_DPAD_LEFT, 0);
        pressRemote(KeyEvent.KEYCODE_DPAD_LEFT, 1);
        assertTrue("LEFT+repeat stay on previous", prev.hasFocus());
        assertTrue(visibleFocus(prev));
        assertTrue(AlfieHome.lastNpLog, AlfieHome.lastNpLog.contains("consumed=clampNpEnd"));

        AlfieHome.bindNowPlaying(card, "What's Up", "4 Non Blondes", null, 10_000L, 292_000L, true);
        layout();
        prev = card.findViewById(R.id.npPrevious);
        next = card.findViewById(R.id.npNext);
        if (!prev.hasFocus()) assertTrue(prev.requestFocus());
        pressRemote(KeyEvent.KEYCODE_DPAD_LEFT, 0);
        pressRemote(KeyEvent.KEYCODE_DPAD_LEFT, 2);
        assertTrue("LEFT after metadata rebind stays on previous", prev.hasFocus());
        assertTrue(visibleFocus(prev));
        assertTrue(AlfieHome.lastNpLog, AlfieHome.lastNpLog.contains("consumed=clampNpEnd"));

        assertTrue(next.requestFocus());
        pressRemote(KeyEvent.KEYCODE_DPAD_RIGHT, 0);
        pressRemote(KeyEvent.KEYCODE_DPAD_RIGHT, 1);
        assertTrue("RIGHT+repeat stay on next", next.hasFocus());
        assertTrue(visibleFocus(next));
        View focused = root.findFocus();
        assertTrue("focus must stay a shown NP control, was " + AlfieHome.npViewName(focused),
                focused == next && visibleFocus(focused));
    }

    @Test
    public void focusGuardRestoresFromHiddenView() {
        assertTrue(AlfieHome.enterNpControl(card));
        layout();
        assertTrue(prev.requestFocus());
        layout();
        AlfieHome.onGlobalNpFocus(null, prev);
        View shuffle = card.findViewById(R.id.npShuffle);
        shuffle.setVisibility(View.VISIBLE);
        shuffle.setFocusable(true);
        shuffle.setFocusableInTouchMode(true);
        shuffle.setAlpha(0f);
        layout();
        shuffle.requestFocus();
        AlfieHome.onGlobalNpFocus(prev, shuffle);
        shadowOf(activity.getMainLooper()).idle();
        View focused = root.findFocus();
        assertTrue("guard must pull focus off a zero-alpha view, was " + AlfieHome.npViewName(focused),
                focused == prev || focused == play || focused == next);
        assertTrue(visibleFocus(focused));
        assertTrue(AlfieHome.lastNpLog, AlfieHome.lastNpLog.contains("guard"));
    }

    @Test
    public void controlModeTrapsDpadAndBackReturnsToCard() {
        assertTrue(AlfieHome.enterNpControl(card));
        layout();
        assertTrue(play.hasFocus());

        press(KeyEvent.KEYCODE_DPAD_LEFT);
        assertTrue("LEFT from play must land on previous", prev.hasFocus());
        press(KeyEvent.KEYCODE_DPAD_RIGHT);
        assertTrue("RIGHT from previous must land on play", play.hasFocus());
        press(KeyEvent.KEYCODE_DPAD_RIGHT);
        assertTrue("RIGHT from play must land on next", next.hasFocus());
        press(KeyEvent.KEYCODE_DPAD_DOWN);
        assertTrue("DOWN from next must land on the seeker", ribbon.hasFocus());
        press(KeyEvent.KEYCODE_DPAD_UP);
        assertTrue("UP from the seeker must land on play", play.hasFocus());

        ViewGroup dock = activity.findViewById(R.id.alfieDock);
        View tile = dock.getChildAt(0);
        press(KeyEvent.KEYCODE_DPAD_DOWN);
        assertTrue(ribbon.hasFocus() || play.hasFocus() || next.hasFocus());
        assertFalse("D-pad must stay inside the card in control mode", tile.hasFocus());

        press(KeyEvent.KEYCODE_BACK);
        assertFalse(AlfieHome.npInControl(card));
        assertTrue("Back returns focus to the card", card.hasFocus());
        assertTrue(AlfieHome.lastNpLog, AlfieHome.lastNpLog.contains("control=exit"));
    }

    @Test
    public void dpadOkOnPlayPausePrevNextFiresGlassNp() {
        assertTrue(AlfieHome.enterNpControl(card));
        layout();
        MediaTransport.lastLog = "";
        assertTrue(play.requestFocus());
        press(KeyEvent.KEYCODE_DPAD_CENTER);
        assertTrue(MediaTransport.lastLog, MediaTransport.lastLog.contains("press=PLAY_PAUSE"));
        assertTrue(MediaTransport.lastLog, MediaTransport.lastLog.contains("path=mediaKey"));
        assertTrue(MediaTransport.lastLog, MediaTransport.lastLog.contains("bound=false"));

        MediaTransport.lastLog = "";
        assertTrue(prev.requestFocus());
        press(KeyEvent.KEYCODE_ENTER);
        assertTrue(MediaTransport.lastLog, MediaTransport.lastLog.contains("press=PREV"));

        MediaTransport.lastLog = "";
        assertTrue(next.requestFocus());
        press(KeyEvent.KEYCODE_DPAD_CENTER);
        assertTrue(MediaTransport.lastLog, MediaTransport.lastLog.contains("press=NEXT"));
    }

    @Test
    public void controlModeSeekerLeftRightScrubsTenSeconds() {
        assertTrue(AlfieHome.enterNpControl(card));
        layout();
        assertTrue(ribbon.requestFocus());
        long[] got = {-1L};
        ribbon.setOnKeyListener((v, code, event) -> AlfieSeek.onKey(code, event.getAction(),
                v.hasFocus(), 138_000L, 239_000L, 0, ms -> got[0] = ms));
        press(KeyEvent.KEYCODE_DPAD_LEFT);
        assertEquals(128_000L, got[0]);
        press(KeyEvent.KEYCODE_DPAD_RIGHT);
        assertEquals(148_000L, got[0]);
        assertTrue("seeker must keep focus while scrubbing", ribbon.hasFocus());
    }

    @Test
    public void playPauseIconFollowsPlaybackState() {
        assertTrue(String.valueOf(play.getContentDescription()),
                String.valueOf(play.getContentDescription()).toLowerCase().contains("pause"));
        AlfieHome.setNpPlaying(card, false, android.media.session.PlaybackState.STATE_PAUSED);
        assertTrue(String.valueOf(play.getContentDescription()),
                String.valueOf(play.getContentDescription()).toLowerCase().contains("play"));
        assertTrue(AlfieHome.lastNpLog, AlfieHome.lastNpLog.contains("state=PAUSED"));
        assertTrue(AlfieHome.lastNpLog, AlfieHome.lastNpLog.contains("icon=play"));
        AlfieHome.setNpPlaying(card, true, android.media.session.PlaybackState.STATE_PLAYING);
        assertTrue(String.valueOf(play.getContentDescription()),
                String.valueOf(play.getContentDescription()).toLowerCase().contains("pause"));
        assertTrue(AlfieHome.lastNpLog, AlfieHome.lastNpLog.contains("icon=pause"));
        AlfieHome.setNpPlaying(card, false, android.media.session.PlaybackState.STATE_STOPPED);
        assertTrue(String.valueOf(play.getContentDescription()).toLowerCase().contains("play"));
        AlfieHome.setNpPlaying(card, true, android.media.session.PlaybackState.STATE_BUFFERING);
        assertTrue(String.valueOf(play.getContentDescription()).toLowerCase().contains("pause"));
    }

    @Test
    public void playbackPollRequeriesAt150And400Ms() {
        int[] n = {0};
        Handler h = new Handler(Looper.getMainLooper());
        Runnable poll = () -> n[0]++;
        NowPlaying.schedulePlaybackPoll(h, poll);
        shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(149));
        assertEquals(0, n[0]);
        shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(2));
        assertEquals(1, n[0]);
        shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(249));
        assertEquals(2, n[0]);
    }

    @Test
    public void okStillWorksAfterDockTouchMode() {
        assertTrue(AlfieHome.enterNpControl(card));
        layout();
        ViewGroup dock = activity.findViewById(R.id.alfieDock);
        View tile = dock.getChildAt(0);
        assertTrue(tile.isFocusableInTouchMode());
        assertTrue(tile.requestFocus());
        assertTrue(play.requestFocus());
        assertTrue("play must take focus after a touch-mode dock tile", play.hasFocus());
        MediaTransport.lastLog = "";
        press(KeyEvent.KEYCODE_DPAD_CENTER);
        assertTrue(MediaTransport.lastLog, MediaTransport.lastLog.contains("press=PLAY_PAUSE"));
    }

    private void press(int code) {
        assertTrue(activity.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, code)));
        activity.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_UP, code));
        shadowOf(activity.getMainLooper()).idle();
    }

    /** Real-remote shape: SOURCE_DPAD, DOWN then UP, optional held repeat (no UP). */
    private void pressRemote(int code, int repeat) {
        long t = SystemClock.uptimeMillis();
        int source = InputDevice.SOURCE_DPAD;
        KeyEvent down = new KeyEvent(t, t + 40L * Math.max(0, repeat), KeyEvent.ACTION_DOWN,
                code, repeat, 0, -1, 0, 0, source);
        assertTrue(activity.dispatchKeyEvent(down));
        if (repeat == 0) {
            activity.dispatchKeyEvent(new KeyEvent(t, t + 40, KeyEvent.ACTION_UP,
                    code, 0, 0, -1, 0, 0, source));
        }
        shadowOf(activity.getMainLooper()).idle();
    }

    private static boolean visibleFocus(View v) {
        return v != null && v.getVisibility() == View.VISIBLE && v.getAlpha() > 0f
                && v.getWidth() > 0 && v.getHeight() > 0;
    }

    private void layout() {
        shadowOf(activity.getMainLooper()).idle();
        root.measure(View.MeasureSpec.makeMeasureSpec(W, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(H, View.MeasureSpec.EXACTLY));
        root.layout(0, 0, W, H);
        shadowOf(activity.getMainLooper()).idle();
    }

    private static int cyanHits(View v) {
        int w = Math.max(1, v.getWidth());
        int h = Math.max(1, v.getHeight());
        Drawable bg = v.getBackground();
        if (bg == null) return 0;
        Bitmap bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(bmp);
        bg.setBounds(0, 0, w, h);
        bg.draw(c);
        int hits = 0;
        int band = Math.min(4, Math.min(w, h) / 4);
        for (int x = 0; x < w; x += 2) {
            for (int t = 0; t < band; t++) {
                if (cyan(bmp.getPixel(x, t))) hits++;
                if (cyan(bmp.getPixel(x, h - 1 - t))) hits++;
            }
        }
        for (int y = 0; y < h; y += 2) {
            for (int t = 0; t < band; t++) {
                if (cyan(bmp.getPixel(t, y))) hits++;
                if (cyan(bmp.getPixel(w - 1 - t, y))) hits++;
            }
        }
        return hits;
    }

    private static boolean cyan(int p) {
        return Color.alpha(p) > 160
                && Color.green(p) > 180 && Color.blue(p) > 200
                && Color.red(p) < 160;
    }

    private static GradientDrawable discOf(View play) {
        Drawable bg = play.getBackground();
        if (bg instanceof GradientDrawable) return (GradientDrawable) bg;
        if (bg instanceof LayerDrawable) {
            Drawable inner = ((LayerDrawable) bg).getDrawable(0);
            if (inner instanceof GradientDrawable) return (GradientDrawable) inner;
        }
        return null;
    }

    private static String id(View v) {
        if (v == null) return "null";
        try {
            return v.getResources().getResourceEntryName(v.getId());
        } catch (RuntimeException e) {
            return String.valueOf(v.getId());
        }
    }

    private static int fillOf(GradientDrawable g) {
        android.content.res.ColorStateList c = g.getColor();
        return c == null ? 0 : c.getDefaultColor();
    }
}
