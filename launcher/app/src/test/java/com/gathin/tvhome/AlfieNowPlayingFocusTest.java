package com.gathin.tvhome;

import android.app.Activity;
import android.content.Intent;
import android.os.Handler;
import android.os.Looper;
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
 * Alfie home compact Now Playing: the card is one Home D-pad item; OK enters
 * control mode, Back leaves it, and Play/Pause follows PlaybackState.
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

    private void layout() {
        shadowOf(activity.getMainLooper()).idle();
        root.measure(View.MeasureSpec.makeMeasureSpec(W, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(H, View.MeasureSpec.EXACTLY));
        root.layout(0, 0, W, H);
        shadowOf(activity.getMainLooper()).idle();
    }
}
