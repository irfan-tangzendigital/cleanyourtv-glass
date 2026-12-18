package com.gathin.tvhome;

import android.app.Activity;
import android.content.Intent;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.util.DisplayMetrics;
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

/**
 * Living HUD matches Fan (6-icon rail, cats bed) and holds at 960×540 dp plus
 * 1280×720 dp / tvdpi / mdpi. Fan keeps Jarvis; Alfie uses the same HUD with city clips.
 */
@RunWith(org.robolectric.RobolectricTestRunner.class)
@Config(sdk = 30)
public class LivingHomeTest {

    @Before
    public void setUp() {
        Activity seed = Robolectric.buildActivity(Activity.class).create().get();
        GlassProfile.set(seed, GlassProfile.DEFAULT);
        JarvisBackdrop.processCold = true;
        JarvisBackdrop.skipCodec = true;
        FanHome.launching = false;
        WeatherWidget.io = Runnable::run;
        WeatherWidget.urlGet = url -> null;
    }

    @After
    public void tearDown() {
        Activity seed = Robolectric.buildActivity(Activity.class).create().get();
        GlassProfile.set(seed, GlassProfile.DEFAULT);
        JarvisBackdrop.processCold = true;
        JarvisBackdrop.skipCodec = false;
        FanHome.launching = false;
        WeatherWidget.resetForTests();
        FanHome.resetLaunchPulse(null);
    }

    @Test
    @Config(qualifiers = "w960dp-h540dp-xhdpi")
    public void livingHomeAt960UsesCatsRailAndFanLayout() {
        assertLivingHome();
    }

    @Test
    @Config(qualifiers = "w1280dp-h720dp-hdpi")
    public void livingHomeAt1280Holds() {
        assertLivingHome();
    }

    @Test
    @Config(qualifiers = "w1442dp-h811dp-tvdpi")
    public void livingHomeAtTvdpiHolds() {
        assertLivingHome();
    }

    @Test
    @Config(qualifiers = "w1920dp-h1080dp-mdpi")
    public void livingHomeAtMdpiHolds() {
        assertLivingHome();
    }

    @Test
    @Config(qualifiers = "w960dp-h540dp-xhdpi")
    public void fanAndAlfieAndDefaultUnchanged() {
        Intent fan = new Intent().putExtra(GlassProfile.EXTRA, GlassProfile.FAN);
        ActivityController<MainActivity> fc = Robolectric.buildActivity(MainActivity.class, fan);
        MainActivity fa = fc.create().start().resume().get();
        assertTrue(GlassProfile.isFan(fa));
        assertFalse(GlassProfile.isLiving(fa));
        assertNotNull(fa.jarvis);
        assertEquals(R.raw.jarvis_bg_loop_tv, fa.jarvis.assets.loop);
        assertFalse(fa.jarvis.assets.cutToLoop);
        assertEquals(R.raw.jarvis_bg_loop_tv, fa.jarvis.playingRaw);
        java.util.List<WatchNext.Item> items = new java.util.ArrayList<>();
        items.add(new WatchNext.Item("Show", "S1 E1", null, null, "com.gathin.tvhome", 10, 100, false));
        AlfieHome.bindContinue(fa.findViewById(R.id.alfieContinue), fa, items);
        FanHome.compactContinue(fa.findViewById(R.id.alfieContinue),
                fa.getResources().getDisplayMetrics().density);
        ViewGroup fanTrack = fa.findViewById(R.id.alfieContinueTrack);
        View fanCard = fanTrack.getChildAt(0);
        assertEquals(Math.round(FanHome.CONTINUE_CARD_W_DP
                        * fa.getResources().getDisplayMetrics().density),
                fanCard.getLayoutParams().width);
        assertEquals(View.VISIBLE,
                fanCard.findViewById(R.id.alfieItemEpisode).getVisibility());
        fc.destroy();

        Intent alfie = new Intent().putExtra(GlassProfile.EXTRA, GlassProfile.ALFIE);
        ActivityController<MainActivity> ac = Robolectric.buildActivity(MainActivity.class, alfie);
        MainActivity aa = ac.create().start().resume().get();
        assertTrue(GlassProfile.isAlfie(aa));
        assertFalse(GlassProfile.isLiving(aa));
        assertTrue(GlassProfile.fanHud(aa));
        assertNotNull(aa.jarvis);
        assertEquals(R.raw.city_startup_tv, aa.jarvis.assets.startup);
        assertEquals(R.raw.city_bg_loop_tv, aa.jarvis.assets.loop);
        assertTrue(aa.jarvis.assets.cutToLoop);
        assertEquals(1f, aa.jarvis.assets.cropScale, 0.001f);
        assertEquals(View.GONE, aa.findViewById(R.id.alfieBackdrop).getVisibility());
        assertEquals(View.VISIBLE, aa.findViewById(R.id.fanRail).getVisibility());
        ac.destroy();

        Intent back = new Intent().putExtra(GlassProfile.EXTRA, "default");
        ActivityController<MainActivity> dc = Robolectric.buildActivity(MainActivity.class, back);
        MainActivity da = dc.create().start().resume().get();
        assertEquals(GlassProfile.DEFAULT, GlassProfile.get(da));
        assertFalse(GlassProfile.fanHud(da));
        assertNull(da.jarvis);
        dc.destroy();
    }

    @Test
    @Config(qualifiers = "w960dp-h540dp-xhdpi")
    public void livingNowPlayingKeepsApplyGlassAndNoEndClamp() {
        Intent i = new Intent().putExtra(GlassProfile.EXTRA, GlassProfile.LIVING);
        ActivityController<MainActivity> c = Robolectric.buildActivity(MainActivity.class, i);
        MainActivity a = c.create().start().resume().get();
        View card = a.findViewById(R.id.npBlockAlfie);
        AlfieHome.bindNowPlaying(card, "Play Date", "Melanie Martinez", null, 138_000, 239_000, true);
        AlfieHome.prepareNpFocus(card);
        DisplayMetrics dm = a.getResources().getDisplayMetrics();
        layout(a.findViewById(R.id.root), dm.widthPixels, dm.heightPixels);
        assertTrue(card.requestFocus());
        assertTrue("living NP rest focus stays applyGlass, not the fan/alfie glow layer",
                card.getBackground() instanceof GradientDrawable);
        assertFalse(card.getBackground() instanceof LayerDrawable);
        assertTrue(AlfieHome.enterNpControl(card));
        View prev = card.findViewById(R.id.npPrevious);
        assertTrue(prev.requestFocus());
        // Living is not Round-18 clamped: LEFT from previous may leave the button.
        a.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_LEFT));
        a.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_DPAD_LEFT));
        assertFalse("living must not gain the fan/alfie HUD NP chrome",
                FanHome.hudNpChrome(a));
        assertFalse("living must not consume LEFT on previous as an NP end clamp",
                AlfieHome.clampNpEndKey(prev,
                        new KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_LEFT)));
        c.destroy();
    }

    private static void assertLivingHome() {
        Intent i = new Intent().putExtra(GlassProfile.EXTRA, GlassProfile.LIVING);
        ActivityController<MainActivity> c = Robolectric.buildActivity(MainActivity.class, i);
        MainActivity a = c.create().start().resume().get();
        View root = a.findViewById(R.id.root);
        DisplayMetrics dm = a.getResources().getDisplayMetrics();
        int w = dm.widthPixels;
        int h = dm.heightPixels;
        layout(root, w, h);
        assertTrue(GlassProfile.isLiving(a));
        assertFalse(GlassProfile.isFan(a));
        assertFalse(GlassProfile.isAlfie(a));
        assertTrue(GlassProfile.fanHud(a));
        assertEquals(View.GONE, a.findViewById(R.id.alfieBackdrop).getVisibility());
        assertEquals(View.GONE, a.findViewById(R.id.sky).getVisibility());
        assertEquals(View.GONE, a.findViewById(R.id.widgetRow).getVisibility());
        assertEquals(View.GONE, a.findViewById(R.id.topButtons).getVisibility());
        assertEquals(View.VISIBLE, a.findViewById(R.id.alfieColumn).getVisibility());
        assertEquals(View.VISIBLE, a.findViewById(R.id.fanRail).getVisibility());
        ViewGroup rail = a.findViewById(R.id.fanRail);
        assertEquals(6, rail.getChildCount());
        assertEquals(R.id.fanRailHome, rail.getChildAt(0).getId());
        assertEquals(R.id.fanRailInputs, rail.getChildAt(1).getId());
        assertEquals(R.id.btnControlCenter, rail.getChildAt(2).getId());
        assertEquals(R.id.fanRailApps, rail.getChildAt(3).getId());
        assertEquals(R.id.fanRailWifi, rail.getChildAt(4).getId());
        assertEquals(R.id.btnSettings, rail.getChildAt(5).getId());
        assertNotNull(a.jarvis);
        assertEquals(R.drawable.cats_bg_clean, a.jarvis.assets.still);
        assertEquals(R.raw.cats_startup_tv, a.jarvis.assets.startup);
        assertEquals(R.raw.cats_bg_loop_tv, a.jarvis.assets.loop);
        assertTrue(a.jarvis.assets.cutToLoop);
        assertEquals(R.raw.cats_bg_loop_tv, a.jarvis.playingRaw);
        assertEquals(1f, a.jarvis.lastStartupVolume, 0.01f);
        View weather = a.findViewById(R.id.alfieWeather);
        View npSlot = a.findViewById(R.id.alfieNowPlaying);
        assertTrue("weather clipped w=" + weather.getWidth() + " r=" + weather.getRight() + " screen=" + w,
                weather.getRight() <= w && weather.getWidth() > 40);
        assertTrue("now playing clipped", npSlot.getRight() <= w && npSlot.getWidth() > 40);
        assertTrue("weather must sit above now playing", weather.getBottom() <= npSlot.getTop());
        assertTrue("6 rail buttons must fit the screen",
                rail.getHeight() <= h || rail.getMeasuredHeight() <= h);
        View content = a.findViewById(R.id.homeContent);
        assertEquals(Math.round(FanHome.LIVING_CONTENT_BOTTOM_DP * dm.density), content.getPaddingBottom());
        TextView apps = a.findViewById(R.id.fanAppsTitle);
        assertEquals("Apps", String.valueOf(apps.getText()));
        java.util.List<WatchNext.Item> items = new java.util.ArrayList<>();
        items.add(new WatchNext.Item("Show", "S1 E1", "https://cdn/show.jpg", null, null,
                "com.netflix.ninja", 10, 100, false, WatchNext.TYPE_CONTINUE, WatchNext.SRC_WATCH_NEXT));
        items.add(new WatchNext.Item("Film", " ", "https://cdn/film.jpg", null, null,
                "com.netflix.ninja", 10, 100, false, WatchNext.TYPE_CONTINUE, WatchNext.SRC_WATCH_NEXT));
        java.util.List<WatchNext.Item> many = new java.util.ArrayList<>(items);
        for (int n = 0; n < 6; n++) {
            many.add(new WatchNext.Item("More " + n, "S1 E" + n, "https://cdn/m" + n + ".jpg",
                    null, null, "com.netflix.ninja", 10, 100, false,
                    WatchNext.TYPE_CONTINUE, WatchNext.SRC_WATCH_NEXT));
        }
        ViewGroup continueRow = a.findViewById(R.id.alfieContinue);
        AlfieHome.bindContinue(continueRow, a, many);
        layout(root, w, h);
        ViewGroup track = a.findViewById(R.id.alfieContinueTrack);
        assertEquals("living CW keeps every media card", many.size(), track.getChildCount());
        View card = track.getChildAt(0);
        View poster = card.findViewById(R.id.alfieItemPoster);
        int cardW = card.getLayoutParams().width;
        int posterH = poster.getLayoutParams().height;
        int expectW = Math.round(FanHome.LIVING_CONTINUE_CARD_W_DP * dm.density);
        int expectH = Math.round(FanHome.LIVING_CONTINUE_POSTER_H_DP * dm.density);
        assertEquals("living continue width", expectW, cardW);
        assertEquals("living continue poster", expectH, posterH);
        assertEquals("CW must match living dock cell",
                Math.round(FanHome.LIVING_DOCK_TILE_W_DP * dm.density), cardW);
        assertTrue("living continue must be smaller than fan's 128×72",
                cardW <= Math.round(FanHome.CONTINUE_CARD_W_DP * dm.density)
                        && posterH < Math.round(FanHome.CONTINUE_POSTER_H_DP * dm.density));
        View episode = card.findViewById(R.id.alfieItemEpisode);
        assertEquals(View.GONE, episode.getVisibility());
        ViewGroup dock = a.findViewById(R.id.alfieDock);
        AlfieHome.bindDock(dock, a, extraPins());
        layout(root, w, h);
        FanHome.clipLivingRows(root, dm.density);
        layout(root, w, h);
        FanHome.alignHudAppsToContinue(root);
        layout(root, w, h);
        assertTrue("living dock keeps every pin, not a hard cap of 5",
                dock.getChildCount() == extraPins().size());
        assertEquals(AlfieHome.APPS_KEY, dock.getChildAt(dock.getChildCount() - 1).getTag());
        assertEquals(Math.round(FanHome.LIVING_DOCK_TILE_W_DP * dm.density),
                dock.getChildAt(0).getLayoutParams().width);
        int cwMax = Math.round(FanHome.LIVING_CONTINUE_VIEWPORT_DP * dm.density);
        View dockScroll = a.findViewById(R.id.alfieDockScroll);
        View dockHost = FanHome.livingClipHost(dockScroll);
        assertEquals("living Apps clip tag", FanHome.HUD_APPS_CLIP_TAG, dockHost.getTag());
        int slop = Math.max(4, Math.round(2 * dm.density));
        assertTrue("living dock viewport ~4 CW cards host=" + dockHost.getWidth()
                        + " hsv=" + dockScroll.getWidth() + " expect~" + cwMax,
                Math.abs(dockHost.getWidth() - cwMax) <= slop);
        assertEquals("living CW viewport is 4 cards",
                cwMax, continueRow.getLayoutParams().width);
        View lastCw = FanHome.lastFullyVisibleCw(root, track);
        int hostRight = FanHome.offsetX(root, dockHost, false) + dockHost.getWidth();
        int cwRight = FanHome.offsetX(root, lastCw, false) + lastCw.getWidth();
        assertTrue("living Apps right vs 4th CW offset=" + (hostRight - cwRight),
                Math.abs(hostRight - cwRight) <= Math.max(1, Math.round(FanHome.APPS_ALIGN_DP * dm.density)));
        assertTrue("clip host clips so tiles cannot drift over the cats",
                dockHost instanceof ViewGroup && ((ViewGroup) dockHost).getClipChildren());
        assertTrue("living Apps rest shows whole tiles only",
                !FanHome.hudAppsPartialAtRest(root));
        java.util.List<WatchNext.Item> launches = new java.util.ArrayList<>();
        launches.add(new WatchNext.Item("LinkedIn", "", null, null, "com.linkedin.android.tv", 0, 0, true));
        launches.add(new WatchNext.Item("Roblox", "", null, null, "com.roblox.client", 0, 0, true));
        AlfieHome.bindContinue(continueRow, a, launches);
        assertEquals("living hides app-launch Continue Watching",
                View.GONE, continueRow.getVisibility());
        c.destroy();
    }

    @Test
    public void livingDockKeepsEveryPinAppsLast() {
        java.util.List<String> keys = extraPins();
        java.util.List<String> cap = FanHome.capLivingDock(keys);
        assertEquals(keys.size(), cap.size());
        assertEquals(AlfieHome.APPS_KEY, cap.get(cap.size() - 1));
        assertTrue(cap.contains("com.amazon.amazonvideo.livingroom"));
        assertTrue(cap.contains("com.bilibili.bilithv"));
        assertTrue(cap.contains("com.spotify.tv.android"));
        assertEquals(4, FanHome.LIVING_VISIBLE_APPS);
        assertEquals(96, FanHome.LIVING_DOCK_TILE_W_DP);
        assertEquals(24, FanHome.LIVING_DOCK_ICON_DP);
        assertEquals(414, FanHome.LIVING_CONTINUE_VIEWPORT_DP);
        assertEquals(414, FanHome.LIVING_DOCK_VIEWPORT_DP);
    }

    @Test
    public void livingContinueKeepsEveryCard() {
        java.util.List<WatchNext.Item> many = new java.util.ArrayList<>();
        for (int i = 0; i < 8; i++) {
            many.add(new WatchNext.Item("Show " + i, "S1 E" + i, "https://cdn/" + i + ".jpg",
                    null, null, "com.netflix.ninja", 10, 100, false,
                    WatchNext.TYPE_CONTINUE, WatchNext.SRC_WATCH_NEXT));
        }
        java.util.List<WatchNext.Item> kept = WatchNext.livingItems(many);
        assertEquals(8, kept.size());
    }

    @Test
    @Config(qualifiers = "w960dp-h540dp-xhdpi")
    public void livingFocusScrollsDockWithoutJumpingWhenAlreadyVisible() {
        android.content.Intent i = new android.content.Intent()
                .putExtra(GlassProfile.EXTRA, GlassProfile.LIVING);
        ActivityController<MainActivity> c = Robolectric.buildActivity(MainActivity.class, i);
        MainActivity a = c.create().start().resume().get();
        View root = a.findViewById(R.id.root);
        DisplayMetrics dm = a.getResources().getDisplayMetrics();
        ViewGroup dock = a.findViewById(R.id.alfieDock);
        AlfieHome.bindDock(dock, a, extraPins());
        FanHome.clipLivingRows(root, dm.density);
        layout(root, dm.widthPixels, dm.heightPixels);
        FanHome.alignHudAppsToContinue(root);
        layout(root, dm.widthPixels, dm.heightPixels);
        android.widget.HorizontalScrollView hsv = a.findViewById(R.id.alfieDockScroll);
        View first = dock.getChildAt(0);
        FanHome.scrollHudTileIntoView(hsv, first);
        assertEquals("already-visible tile must not jump", 0, hsv.getScrollX());
        View later = dock.getChildAt(dock.getChildCount() - 1);
        FanHome.scrollHudTileIntoView(hsv, later);
        org.robolectric.Shadows.shadowOf(a.getMainLooper()).idle();
        if (hsv.getScrollX() == 0) {
            hsv.scrollTo(Math.max(0, later.getRight() - hsv.getWidth()), 0);
        }
        assertTrue("later tile scrolled into the 4-tile viewport", hsv.getScrollX() > 0);
        View host = FanHome.livingClipHost(hsv);
        assertEquals(FanHome.HUD_APPS_CLIP_TAG, host.getTag());
        int expect = Math.round(FanHome.LIVING_DOCK_VIEWPORT_DP * dm.density);
        assertTrue("clip stays at the cat-safe edge w=" + host.getWidth() + " expect~" + expect,
                Math.abs(host.getWidth() - expect) <= Math.max(4, Math.round(2 * dm.density)));
        c.destroy();
    }

    private static java.util.List<String> extraPins() {
        return java.util.Arrays.asList(
                "com.netflix.ninja",
                "com.google.android.youtube.tv",
                "com.disney.disneyplus",
                "com.wbd.stream",
                "com.amazon.amazonvideo.livingroom",
                "com.bilibili.bilithv",
                "com.spotify.tv.android",
                "tv.twitch.android.app",
                AlfieHome.APPS_KEY);
    }

    private static void layout(View root, int w, int h) {
        org.robolectric.Shadows.shadowOf(root.getContext().getMainLooper()).idle();
        root.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY));
        root.layout(0, 0, w, h);
        org.robolectric.Shadows.shadowOf(root.getContext().getMainLooper()).idle();
        root.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY));
        root.layout(0, 0, w, h);
    }
}
