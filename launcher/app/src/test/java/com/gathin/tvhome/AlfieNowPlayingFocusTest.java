package com.gathin.tvhome;

import android.app.Activity;
import android.content.Intent;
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
import org.robolectric.annotation.LooperMode;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

/**
 * Alfie home compact Now Playing: prev / play / next / seeker are focusable in
 * touch mode, reachable by D-pad, and OK/ENTER clicks them.
 */
@RunWith(org.robolectric.RobolectricTestRunner.class)
@Config(sdk = 30, qualifiers = "w1920dp-h1080dp-mdpi")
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
        seed.getSharedPreferences(AlfieHome.DOCK_PREFS, 0).edit().clear().commit();
        Intent i = new Intent().putExtra(GlassProfile.EXTRA, GlassProfile.ALFIE);
        controller = Robolectric.buildActivity(MainActivity.class, i);
        activity = controller.create().start().resume().get();
        root = activity.findViewById(R.id.root);
        AlfieHome.bindDock(activity.findViewById(R.id.alfieDock), activity, false);
        card = activity.findViewById(R.id.npBlockAlfie);
        AlfieHome.bindNowPlaying(card, "Play Date", "Melanie Martinez", null, 138_000, 239_000);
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
        if (controller != null) controller.destroy();
    }

    @Test
    public void controlsAreFocusableInTouchMode() {
        for (View v : new View[] {prev, play, next, ribbon}) {
            assertTrue(v.getClass().getSimpleName(), v.isFocusable());
            assertTrue(v.getClass().getSimpleName(), v.isFocusableInTouchMode());
        }
        assertTrue(prev.isClickable());
        assertTrue(play.isClickable());
        assertTrue(next.isClickable());
        assertEquals(play.getId(), prev.getNextFocusRightId());
        assertEquals(next.getId(), play.getNextFocusRightId());
        assertEquals(play.getId(), next.getNextFocusLeftId());
        assertEquals(prev.getId(), play.getNextFocusLeftId());
        assertTrue(AlfieHome.inNowPlaying(play));
        assertFalse(AlfieHome.inDock(play));
        assertFalse(AlfieHome.inContinue(play));
    }

    @Test
    public void dpadLeftRightUpDownBetweenControls() {
        assertTrue(play.requestFocus());
        assertTrue(play.hasFocus());

        press(KeyEvent.KEYCODE_DPAD_LEFT);
        assertTrue("LEFT from play must land on previous", prev.hasFocus());

        press(KeyEvent.KEYCODE_DPAD_RIGHT);
        assertTrue("RIGHT from previous must land on play", play.hasFocus());

        press(KeyEvent.KEYCODE_DPAD_RIGHT);
        assertTrue("RIGHT from play must land on next", next.hasFocus());

        press(KeyEvent.KEYCODE_DPAD_LEFT);
        assertTrue(play.hasFocus());

        press(KeyEvent.KEYCODE_DPAD_DOWN);
        assertTrue("DOWN from play must land on the seeker", ribbon.hasFocus());

        press(KeyEvent.KEYCODE_DPAD_UP);
        assertTrue("UP from the seeker must land on play", play.hasFocus());
    }

    @Test
    public void dpadOkOnPlayPausePrevNextFiresGlassNp() {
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
        assertTrue(MediaTransport.lastLog, MediaTransport.lastLog.contains("path=mediaKey"));

        MediaTransport.lastLog = "";
        assertTrue(next.requestFocus());
        press(KeyEvent.KEYCODE_DPAD_CENTER);
        assertTrue(MediaTransport.lastLog, MediaTransport.lastLog.contains("press=NEXT"));
        assertTrue(MediaTransport.lastLog, MediaTransport.lastLog.contains("path=mediaKey"));
    }

    @Test
    public void okStillWorksAfterDockTouchMode() {
        ViewGroup dock = activity.findViewById(R.id.alfieDock);
        View tile = dock.getChildAt(0);
        assertTrue(tile.isFocusableInTouchMode());
        assertTrue(tile.requestFocus());
        assertTrue(tile.hasFocus());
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

    private void layout() {
        shadowOf(activity.getMainLooper()).idle();
        root.measure(View.MeasureSpec.makeMeasureSpec(W, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(H, View.MeasureSpec.EXACTLY));
        root.layout(0, 0, W, H);
        shadowOf(activity.getMainLooper()).idle();
    }
}
