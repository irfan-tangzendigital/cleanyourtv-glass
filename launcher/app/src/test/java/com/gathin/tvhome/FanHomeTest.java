package com.gathin.tvhome;

import android.app.Activity;
import android.content.Intent;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.LooperMode;

import java.time.Duration;
import java.util.concurrent.atomic.AtomicBoolean;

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
        FanHome.launching = false;
    }

    @After
    public void tearDown() {
        Activity seed = Robolectric.buildActivity(Activity.class).create().get();
        GlassProfile.set(seed, GlassProfile.DEFAULT);
        JarvisBackdrop.processCold = true;
        JarvisBackdrop.skipCodec = false;
        FanHome.launching = false;
        FanHome.resetLaunchPulse(null);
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
        assertEquals(View.GONE, a.findViewById(R.id.topButtonCaption).getVisibility());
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

    @Test
    public void clockIsBorderlessAndAlignedWithRail() {
        Intent i = new Intent().putExtra(GlassProfile.EXTRA, GlassProfile.FAN);
        ActivityController<MainActivity> c = Robolectric.buildActivity(MainActivity.class, i);
        MainActivity a = c.create().start().resume().get();
        View root = a.findViewById(R.id.root);
        layout(root);
        View clock = a.findViewById(R.id.clockStack);
        View rail = a.findViewById(R.id.fanRail);
        assertNotNull(clock.getBackground() == null ? clock : clock);
        assertNull(clock.getBackground());
        assertEquals(0, clock.getPaddingStart());
        assertEquals(0, clock.getPaddingEnd());
        assertEquals("clock left should match rail left", rail.getLeft(), clock.getLeft());
        c.destroy();
    }

    @Test
    public void railButtonsAreUniformCirclesAndDpadWalksAllFour() {
        Intent i = new Intent().putExtra(GlassProfile.EXTRA, GlassProfile.FAN);
        ActivityController<MainActivity> c = Robolectric.buildActivity(MainActivity.class, i);
        MainActivity a = c.create().start().resume().get();
        View root = a.findViewById(R.id.root);
        layout(root);
        ViewGroup rail = a.findViewById(R.id.fanRail);
        assertEquals(4, rail.getChildCount());
        float dp = a.getResources().getDisplayMetrics().density;
        int side = Math.round(FanHome.RAIL_BUTTON_DP * dp);
        int pad = Math.round((FanHome.RAIL_BUTTON_DP - FanHome.RAIL_ICON_DP) / 2f * dp);
        for (int iBtn = 0; iBtn < 4; iBtn++) {
            View b = rail.getChildAt(iBtn);
            assertTrue(b.isFocusable());
            assertEquals(side, b.getLayoutParams().width);
            assertEquals(side, b.getLayoutParams().height);
            assertEquals(pad, b.getPaddingStart());
            assertEquals(pad, b.getPaddingTop());
            if (b instanceof ImageView) {
                assertEquals(ImageView.ScaleType.CENTER_INSIDE, ((ImageView) b).getScaleType());
            }
        }
        assertTrue(rail.getChildAt(0).requestFocus());
        FanHome.onHomeNavKey(root, down(KeyEvent.KEYCODE_DPAD_DOWN));
        assertEquals(R.id.btnControlCenter, root.findFocus().getId());
        FanHome.onHomeNavKey(root, down(KeyEvent.KEYCODE_DPAD_DOWN));
        assertEquals(R.id.fanRailApps, root.findFocus().getId());
        FanHome.onHomeNavKey(root, down(KeyEvent.KEYCODE_DPAD_DOWN));
        assertEquals(R.id.btnSettings, root.findFocus().getId());
        FanHome.onHomeNavKey(root, down(KeyEvent.KEYCODE_DPAD_UP));
        assertEquals(R.id.fanRailApps, root.findFocus().getId());
        c.destroy();
    }

    @Test
    public void fanNowPlayingStacksTransportUnderTitle() {
        Intent i = new Intent().putExtra(GlassProfile.EXTRA, GlassProfile.FAN);
        ActivityController<MainActivity> c = Robolectric.buildActivity(MainActivity.class, i);
        MainActivity a = c.create().start().resume().get();
        View np = a.findViewById(R.id.npBlockAlfie);
        AlfieHome.bindNowPlaying(np, "What's Up", "4 Non Blondes", null, 10_000L, 292_000L);
        View root = a.findViewById(R.id.root);
        layout(root);
        View controls = np.findViewById(R.id.npControls);
        assertEquals(np, controls.getParent());
        View title = np.findViewById(R.id.npTitle);
        assertEquals(ViewGroup.LayoutParams.MATCH_PARENT, title.getLayoutParams().width);
        assertTrue("transport must sit under title, not beside it t=" + controls.getTop(),
                controls.getParent() == np && controls.getTop() > 80);
        c.destroy();
    }

    @Test
    public void dpadDuplicateDownIsDebouncedOnce() {
        Intent i = new Intent().putExtra(GlassProfile.EXTRA, GlassProfile.FAN);
        ActivityController<MainActivity> c = Robolectric.buildActivity(MainActivity.class, i);
        MainActivity a = c.create().start().resume().get();
        long t = 1_000L;
        KeyEvent first = new KeyEvent(t, t, KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_RIGHT, 0);
        KeyEvent burst = new KeyEvent(t, t + 10, KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_RIGHT, 0);
        KeyEvent up = new KeyEvent(t, t + 20, KeyEvent.ACTION_UP, KeyEvent.KEYCODE_DPAD_RIGHT, 0);
        assertFalse(a.duplicateDpad(first));
        assertTrue(a.duplicateDpad(burst));
        assertFalse(a.duplicateDpad(up));
        assertEquals(50L, MainActivity.DPAD_DEBOUNCE_MS);
        c.destroy();
    }

    @Test
    @LooperMode(LooperMode.Mode.PAUSED)
    public void launchLockOnRunsBeforeStartActivityAndResetsOnResume() {
        Intent i = new Intent().putExtra(GlassProfile.EXTRA, GlassProfile.FAN);
        ActivityController<MainActivity> c = Robolectric.buildActivity(MainActivity.class, i);
        MainActivity a = c.create().start().resume().get();
        View root = a.findViewById(R.id.root);
        View content = a.findViewById(R.id.homeContent);
        content.setAlpha(1f);
        content.setScaleX(1f);
        content.setScaleY(1f);
        AtomicBoolean fired = new AtomicBoolean();
        FanHome.pulseThen(root, () -> fired.set(true));
        assertTrue(FanHome.launching);
        assertFalse("startActivity must wait for the lock-on", fired.get());
        org.robolectric.Shadows.shadowOf(a.getMainLooper())
                .idleFor(Duration.ofMillis(FanHome.LAUNCH_MS + 50));
        assertTrue("lock-on must invoke startActivity at the end", fired.get());
        assertEquals(FanHome.LAUNCH_MS, 320);
        assertTrue("double-tap guard holds until onResume reset", FanHome.launching);
        FanHome.pulseThen(root, () -> fired.set(false));
        assertTrue("second tap while launching is ignored", fired.get());
        FanHome.resetLaunchPulse(root);
        assertFalse(FanHome.launching);
        assertEquals(1f, content.getAlpha(), 0.01f);
        assertEquals(1f, content.getScaleX(), 0.01f);
        assertEquals(1f, content.getScaleY(), 0.01f);
        c.pause();
        c.resume();
        assertEquals(1f, content.getAlpha(), 0.01f);
        assertEquals(1f, content.getScaleX(), 0.01f);
        c.destroy();
    }

    private static KeyEvent down(int code) {
        return new KeyEvent(KeyEvent.ACTION_DOWN, code);
    }

    private static void layout(View root) {
        root.measure(View.MeasureSpec.makeMeasureSpec(1920, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY));
        root.layout(0, 0, 1920, 1080);
    }
}
