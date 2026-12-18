package com.gathin.tvhome;

import android.os.Looper;
import android.view.KeyEvent;
import android.view.View;

import org.junit.After;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.LooperMode;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

/**
 * Home now-playing strip: inner D-pad walks previous / play / next / seek; the seek bar only
 * seeks after OK enters scrub.
 */
@RunWith(org.robolectric.RobolectricTestRunner.class)
@Config(sdk = 30, qualifiers = "w1920dp-h1080dp-mdpi")
@LooperMode(LooperMode.Mode.PAUSED)
public class NowPlayingSeekScrubTest {

    private static final int SCREEN_W = 1920;
    private static final int SCREEN_H = 1080;

    private ActivityController<MainActivity> controller;
    private MainActivity activity;

    @After
    public void tearDown() {
        if (controller != null) {
            try {
                controller.pause().stop().destroy();
            } catch (RuntimeException ignored) {
            }
        }
    }

    @Test
    public void innerKeysWalkControlsThenScrubSeeks() {
        controller = Robolectric.buildActivity(MainActivity.class);
        activity = controller.create().start().resume().visible().get();
        shadowOf(Looper.getMainLooper()).idle();
        Widgets widgets = activity.widgets;
        widgets.setNowPlaying(true);
        layoutHome(activity, widgets);
        View page = widgets.pageView(0);
        assertEquals(StripModel.PAGE_NOW_PLAYING, widgets.pageKind(0));

        View prev = page.findViewById(R.id.npPrevious);
        View play = page.findViewById(R.id.npPlay);
        View next = page.findViewById(R.id.npNext);
        GlassCurrentView ribbon = page.findViewById(R.id.npRibbon);
        prev.setVisibility(View.VISIBLE);
        play.setVisibility(View.VISIBLE);
        next.setVisibility(View.VISIBLE);
        prev.setFocusable(true);
        play.setFocusable(true);
        next.setFocusable(true);
        ribbon.setFocusable(true);

        View strip = activity.findViewById(R.id.widgetRow);
        assertTrue(widgets.focusStrip());
        assertTrue(strip.hasFocus());

        assertTrue(widgets.dispatchKey(down(KeyEvent.KEYCODE_DPAD_CENTER)));
        shadowOf(Looper.getMainLooper()).idle();
        assertTrue("OK opens inner on play/pause", play.isFocused());
        assertFalse(ribbon.isScrub());

        assertTrue(widgets.dispatchKey(down(KeyEvent.KEYCODE_DPAD_LEFT)));
        shadowOf(Looper.getMainLooper()).idle();
        assertTrue("left from play must land on previous", prev.isFocused());
        assertTrue(widgets.dispatchKey(down(KeyEvent.KEYCODE_DPAD_RIGHT)));
        shadowOf(Looper.getMainLooper()).idle();
        assertTrue(play.isFocused());
        assertTrue(widgets.dispatchKey(down(KeyEvent.KEYCODE_DPAD_RIGHT)));
        shadowOf(Looper.getMainLooper()).idle();
        assertTrue("right from play must land on next", next.isFocused());
        assertTrue(widgets.dispatchKey(down(KeyEvent.KEYCODE_DPAD_RIGHT)));
        shadowOf(Looper.getMainLooper()).idle();
        assertTrue("right from next must land on the seek bar", ribbon.isFocused());
        assertFalse(ribbon.isScrub());

        assertTrue(widgets.dispatchKey(down(KeyEvent.KEYCODE_DPAD_LEFT)));
        shadowOf(Looper.getMainLooper()).idle();
        assertTrue("left on a focused seek bar must return to next", next.isFocused());
        assertFalse(ribbon.isScrub());

        assertTrue(widgets.dispatchKey(down(KeyEvent.KEYCODE_DPAD_RIGHT)));
        shadowOf(Looper.getMainLooper()).idle();
        assertTrue(ribbon.isFocused());
        assertTrue(widgets.dispatchKey(down(KeyEvent.KEYCODE_DPAD_CENTER)));
        shadowOf(Looper.getMainLooper()).idle();
        assertTrue("OK on the focused seek bar enters scrub", ribbon.isScrub());
        assertTrue(ribbon.isFocused());

        assertTrue(widgets.dispatchKey(down(KeyEvent.KEYCODE_DPAD_LEFT)));
        shadowOf(Looper.getMainLooper()).idle();
        assertTrue("left in scrub keeps the seek bar", ribbon.isFocused());
        assertTrue(ribbon.isScrub());
        assertTrue(widgets.dispatchKey(down(KeyEvent.KEYCODE_DPAD_RIGHT)));
        assertTrue(ribbon.isScrub());

        assertTrue(widgets.dispatchKey(down(KeyEvent.KEYCODE_DPAD_CENTER)));
        shadowOf(Looper.getMainLooper()).idle();
        assertFalse(ribbon.isScrub());
        assertTrue(ribbon.isFocused());

        assertTrue(widgets.dispatchKey(down(KeyEvent.KEYCODE_DPAD_CENTER)));
        shadowOf(Looper.getMainLooper()).idle();
        assertTrue(ribbon.isScrub());
        assertTrue(widgets.dispatchKey(down(KeyEvent.KEYCODE_BACK)));
        shadowOf(Looper.getMainLooper()).idle();
        assertFalse("Back must leave scrub without leaving the widget", ribbon.isScrub());
        assertTrue(ribbon.isFocused());
        assertTrue(widgets.dispatchKey(down(KeyEvent.KEYCODE_DPAD_LEFT)));
        shadowOf(Looper.getMainLooper()).idle();
        assertTrue(next.isFocused());
    }

    private static KeyEvent down(int code) {
        return new KeyEvent(KeyEvent.ACTION_DOWN, code);
    }

    private static void layoutHome(MainActivity activity, Widgets widgets) {
        View home = activity.findViewById(R.id.homeContent);
        home.measure(View.MeasureSpec.makeMeasureSpec(SCREEN_W, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(SCREEN_H, View.MeasureSpec.EXACTLY));
        home.layout(0, 0, SCREEN_W, SCREEN_H);
        shadowOf(Looper.getMainLooper()).idle();
        widgets.layoutPages();
        shadowOf(Looper.getMainLooper()).idle();
    }
}
