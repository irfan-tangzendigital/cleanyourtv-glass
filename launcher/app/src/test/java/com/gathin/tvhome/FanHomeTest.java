package com.gathin.tvhome;

import android.app.Activity;
import android.content.Intent;
import android.text.format.DateFormat;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextClock;
import android.widget.TextView;

import java.util.Calendar;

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
        assertEquals(View.VISIBLE, a.findViewById(R.id.fanRailWifi).getVisibility());
        assertEquals(View.VISIBLE, a.findViewById(R.id.fanRailInputs).getVisibility());
        ViewGroup rail = a.findViewById(R.id.fanRail);
        assertEquals(6, rail.getChildCount());
        assertEquals(R.id.fanRailHome, rail.getChildAt(0).getId());
        assertEquals(R.id.fanRailInputs, rail.getChildAt(1).getId());
        assertEquals(R.id.btnControlCenter, rail.getChildAt(2).getId());
        assertEquals(R.id.fanRailApps, rail.getChildAt(3).getId());
        assertEquals(R.id.fanRailWifi, rail.getChildAt(4).getId());
        assertEquals(R.id.btnSettings, rail.getChildAt(5).getId());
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
        View dockScroll = FanHome.clipHost(a.findViewById(R.id.alfieDockScroll));
        assertTrue("continue must sit above the dock", continueRow.getTop() <= dockScroll.getTop());
        View weather = a.findViewById(R.id.alfieWeather);
        View np = a.findViewById(R.id.npBlockAlfie);
        View npSlot = a.findViewById(R.id.alfieNowPlaying);
        android.widget.LinearLayout col = a.findViewById(R.id.alfieColumn);
        assertEquals(android.widget.LinearLayout.VERTICAL, col.getOrientation());
        assertTrue("weather clipped w=" + weather.getWidth() + " r=" + weather.getRight()
                        + " vis=" + weather.getVisibility()
                        + " col=" + col.getWidth(),
                weather.getRight() <= 1920 && weather.getWidth() > 40);
        assertTrue("now playing clipped", np.getRight() <= 1920 && np.getWidth() > 40);
        assertEquals("weather and now playing share the right-column width",
                npSlot.getWidth(), weather.getWidth());
        assertTrue("weather must sit above now playing", weather.getBottom() <= npSlot.getTop());
        assertEquals("right-aligned stack", weather.getRight(), npSlot.getRight());
        int npBottom = offsetTop(root, np) + np.getHeight();
        int cwTop = offsetTop(root, continueRow);
        assertTrue("now playing overlaps Continue Watching npBottom=" + npBottom + " cwTop=" + cwTop,
                npBottom <= cwTop);
        View content = a.findViewById(R.id.homeContent);
        float dp = a.getResources().getDisplayMetrics().density;
        assertEquals(Math.round(FanHome.CONTENT_BOTTOM_DP * dp), content.getPaddingBottom());
        assertTrue("apps row needs bottom breathing room",
                dockScroll.getBottom() <= content.getHeight() - content.getPaddingBottom() + 1);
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
    public void railButtonsAreUniformCirclesAndDpadWalksAllSix() {
        Intent i = new Intent().putExtra(GlassProfile.EXTRA, GlassProfile.FAN);
        ActivityController<MainActivity> c = Robolectric.buildActivity(MainActivity.class, i);
        MainActivity a = c.create().start().resume().get();
        View root = a.findViewById(R.id.root);
        layout(root);
        ViewGroup rail = a.findViewById(R.id.fanRail);
        assertEquals(6, rail.getChildCount());
        float dp = a.getResources().getDisplayMetrics().density;
        int side = Math.round(FanHome.RAIL_BUTTON_DP * dp);
        int pad = Math.round((FanHome.RAIL_BUTTON_DP - FanHome.RAIL_ICON_DP) / 2f * dp);
        int[] ids = {R.id.fanRailHome, R.id.fanRailInputs, R.id.btnControlCenter, R.id.fanRailApps,
                R.id.fanRailWifi, R.id.btnSettings};
        for (int iBtn = 0; iBtn < 6; iBtn++) {
            View b = rail.getChildAt(iBtn);
            assertTrue(b.isFocusable());
            assertEquals(ids[iBtn], b.getId());
            assertEquals(side, b.getLayoutParams().width);
            assertEquals(side, b.getLayoutParams().height);
            assertEquals(pad, b.getPaddingStart());
            assertEquals(pad, b.getPaddingTop());
            if (b instanceof ImageView) {
                assertEquals(ImageView.ScaleType.CENTER_INSIDE, ((ImageView) b).getScaleType());
            }
        }
        assertTrue("6 rail buttons must fit 540dp",
                rail.getHeight() <= Math.round(540 * dp) || rail.getMeasuredHeight() <= Math.round(540 * dp));
        assertEquals(View.GONE, a.findViewById(R.id.btnInputs).getVisibility());
        View anchor = a.inputsAnchor(false);
        assertNotNull(anchor);
        assertEquals(R.id.fanRailInputs, anchor.getId());
        assertTrue(rail.getChildAt(0).requestFocus());
        FanHome.onHomeNavKey(root, down(KeyEvent.KEYCODE_DPAD_DOWN));
        assertEquals(R.id.fanRailInputs, root.findFocus().getId());
        FanHome.onHomeNavKey(root, down(KeyEvent.KEYCODE_DPAD_DOWN));
        assertEquals(R.id.btnControlCenter, root.findFocus().getId());
        FanHome.onHomeNavKey(root, down(KeyEvent.KEYCODE_DPAD_DOWN));
        assertEquals(R.id.fanRailApps, root.findFocus().getId());
        FanHome.onHomeNavKey(root, down(KeyEvent.KEYCODE_DPAD_DOWN));
        assertEquals(R.id.fanRailWifi, root.findFocus().getId());
        FanHome.onHomeNavKey(root, down(KeyEvent.KEYCODE_DPAD_DOWN));
        assertEquals(R.id.btnSettings, root.findFocus().getId());
        FanHome.onHomeNavKey(root, down(KeyEvent.KEYCODE_DPAD_UP));
        assertEquals(R.id.fanRailWifi, root.findFocus().getId());
        FanHome.onHomeNavKey(root, down(KeyEvent.KEYCODE_DPAD_UP));
        assertEquals(R.id.fanRailApps, root.findFocus().getId());
        InputsLaunch.lastFired = "";
        InputsLaunch.open(a);
        assertTrue("shared Inputs must fire a spec, got " + InputsLaunch.lastFired,
                InputsLaunch.lastFired.contains(InputsLaunch.PICKER)
                        || InputsLaunch.lastFired.contains(InputsLaunch.VIEW_INPUTS)
                        || InputsLaunch.lastFired.contains(InputsLaunch.TVLAUNCHER)
                        || InputsLaunch.lastFired.contains(InputsLaunch.LAUNCHERX));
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
        assertEquals("zoom must stay opaque at the start", 1f, content.getAlpha(), 0.01f);
        assertEquals(1f, root.getAlpha(), 0.01f);
        org.robolectric.Shadows.shadowOf(a.getMainLooper())
                .idleFor(Duration.ofMillis(FanHome.LAUNCH_MS + 50));
        assertTrue("lock-on must invoke startActivity at the end", fired.get());
        assertEquals(FanHome.LAUNCH_MS, 320);
        assertEquals(1.18f, FanHome.LAUNCH_SCALE, 0.001f);
        assertTrue("double-tap guard holds until onResume reset", FanHome.launching);
        FanHome.pulseThen(root, () -> fired.set(false));
        assertTrue("second tap while launching is ignored", fired.get());
        FanHome.resetLaunchPulse(root);
        assertFalse(FanHome.launching);
        assertEquals(1f, content.getAlpha(), 0.01f);
        assertEquals(1f, content.getScaleX(), 0.01f);
        assertEquals(1f, content.getScaleY(), 0.01f);
        assertEquals(1f, root.getScaleX(), 0.01f);
        assertEquals(1f, root.getScaleY(), 0.01f);
        assertEquals(1f, root.getAlpha(), 0.01f);
        c.pause();
        c.resume();
        assertEquals(1f, content.getAlpha(), 0.01f);
        assertEquals(1f, content.getScaleX(), 0.01f);
        assertEquals(1f, root.getScaleX(), 0.01f);
        c.destroy();
    }

    @Test
    @LooperMode(LooperMode.Mode.PAUSED)
    public void dockAndContinueWatchingLaunchThroughZoomHelper() {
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
        layout(root);
        FanHome.resetLaunchPulse(root);
        assertFalse(FanHome.launching);
        assertTrue(dock.getChildCount() > 0);
        dock.getChildAt(0).performClick();
        assertTrue("app dock launch must use the zoom helper", FanHome.launching);
        assertEquals(FanHome.LAUNCH_SCALE, 1.18f, 0.001f);
        FanHome.resetLaunchPulse(root);
        assertFalse(FanHome.launching);
        ViewGroup track = a.findViewById(R.id.alfieContinueTrack);
        assertTrue(track.getChildCount() > 0);
        track.getChildAt(0).performClick();
        assertTrue("Continue Watching launch must use the zoom helper", FanHome.launching);
        FanHome.resetLaunchPulse(root);
        c.destroy();
    }

    @Test
    public void zeroPadsSingleDigitHoursOnHomeAndClock() {
        Calendar cal = Calendar.getInstance();
        cal.set(2026, Calendar.DECEMBER, 13, 1, 8, 0);
        cal.set(Calendar.MILLISECOND, 0);
        assertEquals("01:08", DateFormat.format(FanHome.TIME_12, cal).toString());
        assertEquals("01:08", DateFormat.format(FanHome.TIME_24, cal).toString());
        assertEquals("01", DateFormat.format(FanHome.HOUR_12, cal).toString());
        assertEquals("01", DateFormat.format(FanHome.HOUR_24, cal).toString());
        assertEquals("08", DateFormat.format(FanHome.MINUTE, cal).toString());

        Intent i = new Intent().putExtra(GlassProfile.EXTRA, GlassProfile.FAN);
        ActivityController<MainActivity> c = Robolectric.buildActivity(MainActivity.class, i);
        MainActivity a = c.create().start().resume().get();
        TextClock home = a.findViewById(R.id.clock);
        assertEquals(FanHome.TIME_12, String.valueOf(home.getFormat12Hour()));
        assertEquals(FanHome.TIME_24, String.valueOf(home.getFormat24Hour()));
        assertEquals("01:08", DateFormat.format(home.getFormat12Hour(), cal).toString());
        c.destroy();

        Activity seed = Robolectric.buildActivity(Activity.class).create().get();
        GlassProfile.set(seed, GlassProfile.FAN);
        ActivityController<ClockActivity> clock = Robolectric.buildActivity(ClockActivity.class);
        ClockActivity lock = clock.create().get();
        TextClock hour = lock.findViewById(R.id.dreamClockHour);
        TextClock minute = lock.findViewById(R.id.dreamClockMinute);
        assertEquals(FanHome.HOUR_12, String.valueOf(hour.getFormat12Hour()));
        assertEquals(FanHome.HOUR_24, String.valueOf(hour.getFormat24Hour()));
        assertEquals("01", DateFormat.format(hour.getFormat12Hour(), cal).toString());
        assertEquals("08", DateFormat.format(minute.getFormat12Hour(), cal).toString());
        clock.destroy();
    }

    private static KeyEvent down(int code) {
        return new KeyEvent(KeyEvent.ACTION_DOWN, code);
    }

    private static void layout(View root) {
        root.measure(View.MeasureSpec.makeMeasureSpec(1920, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY));
        root.layout(0, 0, 1920, 1080);
        FanHome.alignHudAppsToContinue(root);
        root.measure(View.MeasureSpec.makeMeasureSpec(1920, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY));
        root.layout(0, 0, 1920, 1080);
    }

    private static int offsetTop(View root, View v) {
        int t = 0;
        View cur = v;
        while (cur != null && cur != root) {
            t += cur.getTop();
            if (!(cur.getParent() instanceof View)) break;
            cur = (View) cur.getParent();
        }
        return t;
    }
}
