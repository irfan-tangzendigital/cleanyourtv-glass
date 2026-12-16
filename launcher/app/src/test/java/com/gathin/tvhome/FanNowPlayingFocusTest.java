package com.gathin.tvhome;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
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

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

/**
 * Fan compact Now Playing shares the Round 18 clamp and HUD cyan ring with Alfie.
 * Living is not covered here.
 */
@RunWith(org.robolectric.RobolectricTestRunner.class)
@Config(sdk = 30, qualifiers = "w1920dp-h1080dp-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
public class FanNowPlayingFocusTest {

    private static final int W = 1920;
    private static final int H = 1080;

    private ActivityController<MainActivity> controller;
    private MainActivity activity;
    private View root;
    private View card;
    private View prev;
    private View play;
    private View next;

    @Before
    public void startFan() {
        Activity seed = Robolectric.buildActivity(Activity.class).create().get();
        GlassProfile.set(seed, GlassProfile.FAN);
        JarvisBackdrop.skipCodec = true;
        seed.getSharedPreferences(AlfieHome.DOCK_PREFS, 0).edit().clear().commit();
        Intent i = new Intent().putExtra(GlassProfile.EXTRA, GlassProfile.FAN);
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
    }

    @After
    public void reset() {
        Activity seed = Robolectric.buildActivity(Activity.class).create().get();
        GlassProfile.set(seed, GlassProfile.DEFAULT);
        JarvisBackdrop.skipCodec = false;
        if (controller != null) controller.destroy();
    }

    @Test
    public void cardFocusPaintsHudCyanRing() {
        card.clearFocus();
        layout();
        assertTrue(card.requestFocus());
        layout();
        assertTrue(card.hasFocus());
        Drawable bg = card.getBackground();
        assertTrue("fan NP focus should be a layer or gradient, was "
                        + (bg == null ? "null" : bg.getClass().getName()),
                bg instanceof GradientDrawable || bg instanceof LayerDrawable);
        int hits = cyanHits(card);
        assertTrue("focused fan NP needs a cyan HUD edge, hits=" + hits, hits > 12);
        assertTrue(AlfieHome.enterNpControl(card));
        layout();
        assertTrue(play.hasFocus());
        int controlHits = cyanHits(card);
        assertTrue("control mode drops the card ring, hits=" + controlHits, controlHits <= 12);
    }

    @Test
    public void controlModeClampsLeftOnPreviousAndRightOnNext() {
        assertTrue(AlfieHome.enterNpControl(card));
        layout();
        assertTrue(prev.requestFocus());
        press(KeyEvent.KEYCODE_DPAD_LEFT);
        assertTrue("LEFT past previous must stay on previous", prev.hasFocus());
        assertTrue(next.requestFocus());
        press(KeyEvent.KEYCODE_DPAD_RIGHT);
        assertTrue("RIGHT past next must stay on next", next.hasFocus());
        ViewGroup dock = activity.findViewById(R.id.alfieDock);
        View tile = dock.getChildAt(0);
        assertFalse(tile.hasFocus());
        press(KeyEvent.KEYCODE_BACK);
        assertTrue("Back returns focus to the card", card.hasFocus());
    }

    private void press(int code) {
        assertTrue(activity.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, code)));
        activity.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_UP, code));
        shadowOf(activity.getMainLooper()).idle();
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
        return Color.alpha(p) > 120
                && Color.green(p) > 180 && Color.blue(p) > 200
                && Color.red(p) < 160;
    }
}
