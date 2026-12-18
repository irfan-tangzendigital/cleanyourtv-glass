package com.gathin.tvhome;

import android.app.Activity;
import android.content.Intent;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.LooperMode;

import java.util.ArrayList;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

/**
 * D-pad: dock DOWN into Continue Watching, LEFT/RIGHT on cards, UP back to dock, OK launches.
 */
@RunWith(org.robolectric.RobolectricTestRunner.class)
@Config(sdk = 30, qualifiers = "w1920dp-h1080dp-mdpi")
@LooperMode(LooperMode.Mode.PAUSED)
public class AlfieContinueFocusTest {

    private static final int W = 1920;
    private static final int H = 1080;

    private ActivityController<MainActivity> controller;
    private MainActivity activity;
    private View root;
    private ViewGroup dock;
    private ViewGroup track;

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
        AlfieHome.bindContinue(activity.findViewById(R.id.alfieContinue), activity, items());
        layout();
        dock = activity.findViewById(R.id.alfieDock);
        track = activity.findViewById(R.id.alfieContinueTrack);
    }

    @After
    public void reset() {
        Activity seed = Robolectric.buildActivity(Activity.class).create().get();
        GlassProfile.set(seed, GlassProfile.DEFAULT);
        JarvisBackdrop.skipCodec = false;
        if (controller != null) controller.destroy();
    }

    @Test
    public void cardsAreFocusableWithAlfieRingAndExplicitDownUp() {
        assertEquals(3, track.getChildCount());
        View card0 = track.getChildAt(0);
        View card1 = track.getChildAt(1);
        assertTrue(card0.isFocusable());
        assertTrue(card0.isFocusableInTouchMode());
        assertTrue(card0.isClickable());
        View hsv = activity.findViewById(R.id.alfieContinueScroll);
        assertFalse(hsv.isFocusable());
        assertEquals(card0.getId(), dock.getChildAt(0).getNextFocusDownId());
        assertEquals(dock.getChildAt(0).getId(), card0.getNextFocusUpId());
        assertEquals(card1.getId(), card0.getNextFocusRightId());
        assertEquals(card0.getId(), card1.getNextFocusLeftId());
        assertTrue(card0.requestFocus());
        assertTrue(card0.hasFocus());
    }

    @Test
    public void dpadUpFromDockToContinueLeftRightDownAndOkLaunches() {
        View tile = dock.getChildAt(0);
        View card0 = track.getChildAt(0);
        View card1 = track.getChildAt(1);
        assertTrue(tile.requestFocus());
        assertTrue(tile.hasFocus());

        press(KeyEvent.KEYCODE_DPAD_UP);
        assertTrue("UP from dock must land on Continue Watching (fan HUD)", card0.hasFocus());
        assertFalse(tile.hasFocus());

        press(KeyEvent.KEYCODE_DPAD_RIGHT);
        assertTrue("RIGHT must move to the next card", card1.hasFocus());
        assertFalse(card0.hasFocus());

        press(KeyEvent.KEYCODE_DPAD_LEFT);
        assertTrue("LEFT must return to the first card", card0.hasFocus());

        press(KeyEvent.KEYCODE_DPAD_DOWN);
        assertTrue("DOWN from Continue Watching must return to the dock", tile.hasFocus());
        assertFalse(card0.hasFocus());

        press(KeyEvent.KEYCODE_DPAD_UP);
        assertTrue(card0.hasFocus());
        shadowOf(activity).clearNextStartedActivities();
        card0.performClick();
        shadowOf(activity.getMainLooper()).idle();
        Intent started = shadowOf(activity).getNextStartedActivity();
        assertNotNull("OK must launch the Watch Next intent", started);
        assertEquals(ClockActivity.class.getName(), started.getComponent().getClassName());
        assertEquals("Show A", ((TextView) card0.findViewById(R.id.alfieItemTitle)).getText().toString());
    }

    @Test
    public void helpersMatchKeyPath() {
        assertTrue(dock.getChildAt(0).requestFocus());
        assertTrue(AlfieHome.inDock(dock.getChildAt(0)));
        assertFalse(AlfieHome.inContinue(dock.getChildAt(0)));
        assertTrue(AlfieHome.focusContinueFromDock(root));
        assertTrue(track.getChildAt(0).hasFocus());
        assertTrue(AlfieHome.inContinue(track.getChildAt(0)));
        assertTrue(AlfieHome.moveContinue(track.getChildAt(0), true));
        assertTrue(track.getChildAt(1).hasFocus());
        assertTrue(AlfieHome.focusDockFromContinue(root));
        assertTrue(dock.getChildAt(0).hasFocus());
        assertFalse(AlfieHome.focusContinueFromDock(null));
        assertFalse(AlfieHome.focusDockFromContinue(null));
        assertFalse(AlfieHome.onHomeNavKey(null, null));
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

    private List<WatchNext.Item> items() {
        String uri = new Intent(activity, ClockActivity.class).toUri(Intent.URI_INTENT_SCHEME);
        List<WatchNext.Item> out = new ArrayList<>();
        out.add(new WatchNext.Item("Show A", "S1", null, uri, activity.getPackageName(), 1_000, 2_000, false));
        out.add(new WatchNext.Item("Show B", "S2", null, uri, activity.getPackageName(), 500, 2_000, false));
        out.add(new WatchNext.Item("Show C", "S3", null, uri, activity.getPackageName(), 100, 2_000, false));
        return out;
    }
}
