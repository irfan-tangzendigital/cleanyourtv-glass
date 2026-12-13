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

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/** Fan HUD home: layout, labels, no MUIS, Watch Next cache cap, D-pad order. */
@RunWith(org.robolectric.RobolectricTestRunner.class)
@Config(sdk = 30, qualifiers = "w960dp-h540dp-xhdpi")
public class FanHomeTest {

    @Before
    public void setUp() {
        Activity seed = Robolectric.buildActivity(Activity.class).create().get();
        GlassProfile.set(seed, GlassProfile.DEFAULT);
        JarvisBackdrop.processCold = true;
        JarvisBackdrop.skipCodec = true;
    }

    @After
    public void tearDown() {
        Activity seed = Robolectric.buildActivity(Activity.class).create().get();
        GlassProfile.set(seed, GlassProfile.DEFAULT);
        JarvisBackdrop.processCold = true;
        JarvisBackdrop.skipCodec = false;
    }

    @Test
    public void fanHomeLayoutLabelsAndNoPrayer() {
        Intent i = new Intent().putExtra(GlassProfile.EXTRA, GlassProfile.FAN);
        ActivityController<MainActivity> c = Robolectric.buildActivity(MainActivity.class, i);
        MainActivity a = c.create().start().resume().get();
        View root = a.findViewById(R.id.root);
        org.robolectric.Shadows.shadowOf(a.getMainLooper()).idle();
        root.measure(View.MeasureSpec.makeMeasureSpec(1920, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY));
        root.layout(0, 0, 1920, 1080);
        org.robolectric.Shadows.shadowOf(a.getMainLooper()).idle();
        root.measure(View.MeasureSpec.makeMeasureSpec(1920, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY));
        root.layout(0, 0, 1920, 1080);
        assertTrue(GlassProfile.isFan(a));
        assertFalse(GlassProfile.isAlfie(a));
        assertEquals(View.GONE, a.findViewById(R.id.alfieBackdrop).getVisibility());
        assertEquals(View.GONE, a.findViewById(R.id.sky).getVisibility());
        assertEquals(View.GONE, a.findViewById(R.id.greeting).getVisibility());
        assertEquals(View.GONE, a.findViewById(R.id.widgetRow).getVisibility());
        assertEquals(View.GONE, a.findViewById(R.id.gridWrap).getVisibility());
        assertEquals(View.GONE, a.findViewById(R.id.topButtons).getVisibility());
        assertEquals(View.VISIBLE, a.findViewById(R.id.alfieColumn).getVisibility());
        assertEquals(View.VISIBLE, a.findViewById(R.id.alfieDock).getVisibility());
        assertEquals(View.VISIBLE, a.findViewById(R.id.alfieContinue).getVisibility());
        assertEquals(View.VISIBLE, a.findViewById(R.id.fanRail).getVisibility());
        assertEquals(View.VISIBLE, a.findViewById(R.id.fanRailHome).getVisibility());
        assertEquals(View.VISIBLE, a.findViewById(R.id.btnControlCenter).getVisibility());
        assertEquals(View.VISIBLE, a.findViewById(R.id.fanRailApps).getVisibility());
        assertEquals(View.VISIBLE, a.findViewById(R.id.btnSettings).getVisibility());
        assertEquals(View.VISIBLE, a.findViewById(R.id.jarvisStill).getVisibility());
        assertEquals(View.VISIBLE, a.findViewById(R.id.jarvisVideo).getVisibility());
        assertNull(a.findViewById(R.id.widgetRow).findViewById(R.id.ptCard));
        TextView apps = a.findViewById(R.id.fanAppsTitle);
        assertNotNull(apps);
        assertEquals("Apps", String.valueOf(apps.getText()));
        TextView continueTitle = a.findViewById(R.id.alfieContinueTitle);
        assertTrue(String.valueOf(continueTitle.getText()).contains("Continue")
                || String.valueOf(continueTitle.getText()).contains("Recent"));
        View continueRow = a.findViewById(R.id.alfieContinue);
        View dockScroll = a.findViewById(R.id.alfieDockScroll);
        assertTrue("continue must sit above the dock", continueRow.getTop() <= dockScroll.getTop());
        View weather = a.findViewById(R.id.alfieWeather);
        View np = a.findViewById(R.id.npBlockAlfie);
        assertTrue("weather clipped w=" + weather.getWidth() + " r=" + weather.getRight()
                        + " vis=" + weather.getVisibility()
                        + " col=" + a.findViewById(R.id.alfieColumn).getWidth(),
                weather.getRight() <= 1920 && weather.getWidth() > 40);
        assertTrue("now playing clipped", np.getRight() <= 1920 && np.getWidth() > 40);
        assertTrue("weather still inside leftBlock",
                weather.getParent() != a.findViewById(R.id.leftBlock)
                        && a.findViewById(R.id.alfieColumn).getParent() != a.findViewById(R.id.leftBlock));
        assertNotNull(a.findViewById(R.id.btnInputs));
        assertNotNull(a.findViewById(R.id.btnSettings));
        assertNotNull(a.jarvis);
        assertTrue(a.jarvis.playerReleased());
        c.pause().stop();
        assertTrue(a.jarvis.playerReleased());
        c.start().resume();
        assertTrue(a.jarvis.showingStill);
        assertEquals(R.raw.jarvis_bg_loop_tv, a.jarvis.playingRaw);
        c.destroy();
    }

    @Test
    public void watchNextCacheStaysAtFourMb() {
        assertTrue(WatchNextArt.cache().maxSize() <= 4096);
        assertEquals(144, WatchNextArt.DEFAULT_W_DP);
        assertEquals(90, WatchNextArt.DEFAULT_H_DP);
    }

    @Test
    public void fanContinueDownReachesDock() {
        Intent i = new Intent().putExtra(GlassProfile.EXTRA, GlassProfile.FAN);
        ActivityController<MainActivity> c = Robolectric.buildActivity(MainActivity.class, i);
        MainActivity a = c.create().start().resume().get();
        View root = a.findViewById(R.id.root);
        ViewGroup dock = a.findViewById(R.id.alfieDock);
        AlfieHome.bindDock(dock, a, false);
        ViewGroup row = a.findViewById(R.id.alfieContinue);
        java.util.List<WatchNext.Item> items = new java.util.ArrayList<>();
        items.add(new WatchNext.Item("Show", "S1 E1", null, null, "com.gathin.tvhome", 10, 100, false));
        AlfieHome.bindContinue(row, a, items);
        ViewGroup track = a.findViewById(R.id.alfieContinueTrack);
        assertTrue(track.getChildCount() > 0);
        track.getChildAt(0).requestFocus();
        assertTrue(AlfieHome.inContinue(root.findFocus()));
        FanHome.onHomeNavKey(root, new KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_DOWN));
        assertTrue(AlfieHome.inDock(root.findFocus()) || dock.getChildCount() == 0);
        c.destroy();
    }
}
