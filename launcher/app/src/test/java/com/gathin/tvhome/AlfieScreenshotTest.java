package com.gathin.tvhome;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextClock;
import android.widget.TextView;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.annotation.LooperMode;

import java.io.File;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

/**
 * Renders alfie home (Watch Next + recent), alfie clock, and default home.
 * Stub data matches the mock: 31°C Drizzle, Play Date, 7 tiles, 5 continue items.
 */
@RunWith(org.robolectric.RobolectricTestRunner.class)
@Config(sdk = 30, qualifiers = "w1920dp-h1080dp-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
public class AlfieScreenshotTest {

    private static final int W = 1920;
    private static final int H = 1080;
    private static final String WX = "{"
            + "\"current\":{\"time\":\"2026-12-10T14:00\",\"interval\":900,"
            + "\"temperature_2m\":31,\"apparent_temperature\":34,\"weather_code\":51,"
            + "\"wind_speed_10m\":12,\"relative_humidity_2m\":68,\"is_day\":1,\"uv_index\":6},"
            + "\"hourly\":{\"time\":[\"2026-12-10T14:00\",\"2026-12-10T15:00\","
            + "\"2026-12-10T16:00\",\"2026-12-10T17:00\",\"2026-12-10T18:00\",\"2026-12-10T19:00\"],"
            + "\"temperature_2m\":[31,31,30,30,29,28],"
            + "\"weather_code\":[51,51,51,51,51,51],"
            + "\"visibility\":[10000,10000,10000,10000,10000,10000]},"
            + "\"daily\":{\"time\":[\"2026-12-10\"],"
            + "\"temperature_2m_max\":[34],\"temperature_2m_min\":[28],\"uv_index_max\":[6]}}";

    @Before
    public void defaultProfile() {
        Activity seed = Robolectric.buildActivity(Activity.class).create().get();
        GlassProfile.set(seed, GlassProfile.DEFAULT);
        seed.getSharedPreferences(Weather.PREFS, 0).edit().clear().commit();
        WatchNextArt.inline = true;
        WatchNextArt.clearCache();
        JarvisBackdrop.processCold = true;
        JarvisBackdrop.skipCodec = true;
        FanHome.launching = false;
    }

    @After
    public void resetProfile() {
        Activity seed = Robolectric.buildActivity(Activity.class).create().get();
        GlassProfile.set(seed, GlassProfile.DEFAULT);
        seed.getSharedPreferences(Weather.PREFS, 0).edit().clear().commit();
        WatchNextArt.inline = false;
        WatchNextArt.fetch = WatchNextArt::readBytes;
        WatchNextArt.clearCache();
        JarvisBackdrop.processCold = true;
        JarvisBackdrop.skipCodec = false;
        FanHome.launching = false;
    }

    @Test
    public void alfieHome() throws Exception {
        writeWeather();
        Intent i = new Intent().putExtra(GlassProfile.EXTRA, GlassProfile.ALFIE);
        ActivityController<MainActivity> c = Robolectric.buildActivity(MainActivity.class, i);
        MainActivity a = c.create().start().resume().get();
        View root = a.findViewById(R.id.root);
        stampHome(root);
        fillAlfie(root, a, false);
        if (a.jarvis != null) a.jarvis.showStill();
        shadowOf(a.getMainLooper()).idle();
        root.measure(View.MeasureSpec.makeMeasureSpec(W, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(H, View.MeasureSpec.EXACTLY));
        root.layout(0, 0, W, H);
        shadowOf(a.getMainLooper()).idle();
        assertEquals(View.GONE, a.findViewById(R.id.alfieBackdrop).getVisibility());
        assertEquals(View.VISIBLE, a.findViewById(R.id.fanRail).getVisibility());
        assertEquals(View.VISIBLE, a.findViewById(R.id.alfieColumn).getVisibility());
        assertEquals(View.VISIBLE, a.findViewById(R.id.alfieDock).getVisibility());
        ViewGroup dock = (ViewGroup) a.findViewById(R.id.alfieDock);
        assertEquals(7, dock.getChildCount());
        String[] dockLabels = {"Netflix", "YouTube", "Disney+", "HBO Max", "Prime Video", "bilibili", "Apps"};
        TextView dock0 = dock.getChildAt(0).findViewById(R.id.alfieDockLabel);
        assertEquals("Netflix", String.valueOf(dock0.getText()));
        assertTrue("dock label has no height", dock0.getHeight() > 0);
        assertEquals(View.VISIBLE, dock0.getVisibility());
        assertEquals(Gravity.CENTER_HORIZONTAL,
                dock0.getGravity() & Gravity.HORIZONTAL_GRAVITY_MASK);
        for (int d = 0; d < dockLabels.length; d++) {
            TextView lab = dock.getChildAt(d).findViewById(R.id.alfieDockLabel);
            assertEquals(dockLabels[d], String.valueOf(lab.getText()));
            assertEquals(View.VISIBLE, lab.getVisibility());
            assertEquals(Gravity.CENTER_HORIZONTAL,
                    lab.getGravity() & Gravity.HORIZONTAL_GRAVITY_MASK);
            assertDockLabelDrawn(lab);
            assertFalse(AlfieIcons.hideDockLabel(String.valueOf(dock.getChildAt(d).getTag())));
        }
        assertFalse(AlfieIcons.hideDockLabel("com.disney.disneyplus"));
        assertFalse(AlfieIcons.hideDockLabel("com.wbd.stream"));
        assertFalse(AlfieIcons.hideDockLabel("com.amazon.amazonvideo.livingroom"));
        assertFalse(AlfieIcons.hideDockLabel("com.netflix.ninja"));
        assertFalse(AlfieIcons.hideDockLabel("com.google.android.youtube.tv"));
        assertFalse(AlfieIcons.hideDockLabel(AlfieHome.APPS_KEY));
        View continueRow = a.findViewById(R.id.alfieContinue);
        assertEquals(View.VISIBLE, continueRow.getVisibility());
        ViewGroup continueTrack = (ViewGroup) a.findViewById(R.id.alfieContinueTrack);
        assertEquals(5, continueTrack.getChildCount());
        assertTrue("Continue Watching on screen: bottom=" + continueRow.getBottom(),
                continueRow.getBottom() <= H);
        assertTrue("Continue Watching heading only", continueTrack.getHeight() > 80);
        android.widget.ImageView poster0 = continueTrack.getChildAt(0).findViewById(R.id.alfieItemPoster);
        assertTrue("Continue Watching missing poster art",
                poster0.getDrawable() instanceof android.graphics.drawable.BitmapDrawable);
        assertTrue("poster must clip to rounded corners", poster0.getClipToOutline());
        assertTrue(poster0 instanceof RoundImageView);
        assertEquals(AlfieHome.POSTER_RADIUS_DP * a.getResources().getDisplayMetrics().density,
                ((RoundImageView) poster0).cornerRadius(), 0.5f);
        assertTrue("card must clip to rounded outline",
                continueTrack.getChildAt(0).getClipToOutline());
        TextView temp = a.findViewById(R.id.alfieWeather).findViewById(R.id.wxTemp);
        assertTrue(String.valueOf(temp.getText()).contains("31"));
        TextView hl = a.findViewById(R.id.alfieWeather).findViewById(R.id.wxHighLow);
        assertTrue(String.valueOf(hl.getText()), String.valueOf(hl.getText()).contains("H: 34°C"));
        assertTrue(String.valueOf(hl.getText()), String.valueOf(hl.getText()).contains("L: 28°C"));
        TextView uvAqi = a.findViewById(R.id.alfieWeather).findViewById(R.id.wxUvAqi);
        assertEquals(View.VISIBLE, uvAqi.getVisibility());
        assertEquals("UV 6 · AQI 42", String.valueOf(uvAqi.getText()));
        View npBlock = a.findViewById(R.id.npBlockAlfie);
        assertEquals("Play Date", String.valueOf(((TextView) npBlock.findViewById(R.id.npTitle)).getText()));
        assertEquals("Melanie Martinez", String.valueOf(((TextView) npBlock.findViewById(R.id.npArtist)).getText()));
        assertEquals("2:18 / 3:59", String.valueOf(((TextView) npBlock.findViewById(R.id.npElapsed)).getText()));
        assertEquals(View.GONE, npBlock.findViewById(R.id.npRemaining).getVisibility());
        assertNotNull(a.findViewById(R.id.btnInputs));
        assertNotNull(a.findViewById(R.id.btnControlCenter));
        View content = a.findViewById(R.id.homeContent);
        float density = a.getResources().getDisplayMetrics().density;
        assertEquals(Math.round(FanHome.CONTENT_START_DP * density), content.getPaddingStart());
        assertEquals(Math.round(FanHome.CONTENT_TOP_DP * density), content.getPaddingTop());
        View column = a.findViewById(R.id.alfieColumn);
        int colW = column.getLayoutParams().width;
        assertEquals("fan stack width", Math.round(FanHome.STACK_WIDTH_DP * density), colW);
        TextClock clock = a.findViewById(R.id.clock);
        assertEquals(FanHome.CLOCK_SP * a.getResources().getDisplayMetrics().scaledDensity,
                clock.getTextSize(), 1.5f);
        View np = npBlock;
        assertTrue("now playing too tall " + np.getHeight(), np.getHeight() <= 280);
        android.widget.ImageView dockIcon = dock.getChildAt(0).findViewById(R.id.alfieDockIcon);
        assertNotNull(dockIcon.getDrawable());
        assertFalse(dockIcon.getDrawable() instanceof android.graphics.drawable.GradientDrawable);
        float dp = a.getResources().getDisplayMetrics().density;
        assertEquals(AlfieHome.DOCK_ICON_DP * dp, dockIcon.getHeight(), 1f);
        assertEquals(R.drawable.ic_si_netflix, AlfieIcons.resFor("com.netflix.ninja"));
        assertNull(AlfieIcons.wordmark("com.disney.disneyplus"));
        assertNull(AlfieIcons.wordmark("com.amazon.amazonvideo.livingroom"));
        android.widget.ImageView disneyIcon = dock.getChildAt(2).findViewById(R.id.alfieDockIcon);
        assertFalse(disneyIcon.getDrawable() instanceof android.graphics.drawable.BitmapDrawable);
        assertEquals(R.drawable.ic_alfie_disneyplus, AlfieIcons.resFor("com.disney.disneyplus"));
        assertEquals(R.drawable.ic_alfie_hbomax, AlfieIcons.resFor("com.wbd.stream"));
        android.widget.ImageView hboIcon = dock.getChildAt(3).findViewById(R.id.alfieDockIcon);
        assertFalse(hboIcon.getDrawable() instanceof android.graphics.drawable.BitmapDrawable);
        android.widget.ImageView primeIcon = dock.getChildAt(4).findViewById(R.id.alfieDockIcon);
        assertFalse(primeIcon.getDrawable() instanceof android.graphics.drawable.BitmapDrawable);
        assertEquals(AlfieHome.DOCK_ICON_DP * dp, disneyIcon.getHeight(), 1f);
        assertEquals(AlfieHome.DOCK_ICON_DP * dp, hboIcon.getHeight(), 1f);
        assertEquals(AlfieHome.DOCK_ICON_DP * dp, primeIcon.getHeight(), 1f);
        assertWhiteGlyph(dock.getChildAt(0).findViewById(R.id.alfieDockIcon));
        assertWhiteGlyph(disneyIcon);
        assertWhiteGlyph(hboIcon);
        assertWhiteGlyph(primeIcon);
        assertWhiteGlyph(dock.getChildAt(1).findViewById(R.id.alfieDockIcon));
        assertWhiteGlyph(dock.getChildAt(5).findViewById(R.id.alfieDockIcon));
        assertEquals(View.VISIBLE, npBlock.findViewById(R.id.npControls).getVisibility());
        assertWhiteGlyphOnGreyDisc(npBlock.findViewById(R.id.npPlay));
        assertNotNull(a.findViewById(R.id.btnSettings));
        assertTrue(npBlock.requestFocus());
        capture(root, "alfie-np-focus.png");
        assertTrue("home NP focus must paint the fan cyan glass edge", cyanGlassEdge(npBlock));
        c.destroy();
    }

    @Test
    public void alfieContinueFocused() throws Exception {
        writeWeather();
        Intent i = new Intent().putExtra(GlassProfile.EXTRA, GlassProfile.ALFIE);
        ActivityController<MainActivity> c = Robolectric.buildActivity(MainActivity.class, i);
        MainActivity a = c.create().start().resume().get();
        View root = a.findViewById(R.id.root);
        stampHome(root);
        fillAlfie(root, a, false);
        ViewGroup track = root.findViewById(R.id.alfieContinueTrack);
        View card = track.getChildAt(0);
        assertTrue(card.requestFocus());
        capture(root, "alfie-continue-focus.png");
        assertTrue(card.hasFocus());
        assertTrue(card.isFocusableInTouchMode());
        c.destroy();
    }

    @Test
    public void alfieHomeIdle() throws Exception {
        writeWeather();
        Intent i = new Intent().putExtra(GlassProfile.EXTRA, GlassProfile.ALFIE);
        ActivityController<MainActivity> c = Robolectric.buildActivity(MainActivity.class, i);
        MainActivity a = c.create().start().resume().get();
        View root = a.findViewById(R.id.root);
        stampHome(root);
        AlfieHome.bindWeather(root.findViewById(R.id.alfieWeather), a, stubWeather());
        View np = root.findViewById(R.id.npBlockAlfie);
        AlfieHome.bindNowPlayingIdle(np);
        ViewGroup dock = root.findViewById(R.id.alfieDock);
        AlfieHome.bindDock(dock, a, false);
        ViewGroup row = root.findViewById(R.id.alfieContinue);
        AlfieHome.bindContinue(row, a, watchNextItems());
        capture(root, "alfie-home-idle.png");
        assertEquals("Nothing playing", String.valueOf(((TextView) np.findViewById(R.id.npTitle)).getText()));
        assertEquals(View.GONE, np.findViewById(R.id.npArt).getVisibility());
        assertEquals(View.GONE, np.findViewById(R.id.npControls).getVisibility());
        assertTrue("idle now playing not a slim line " + np.getHeight(), np.getHeight() <= 56);
        View continueRow = a.findViewById(R.id.alfieContinue);
        assertTrue("idle Continue Watching on screen: bottom=" + continueRow.getBottom(),
                continueRow.getBottom() <= H);
        c.destroy();
    }

    @Test
    public void alfieAllApps() throws Exception {
        writeWeather();
        Activity seed = Robolectric.buildActivity(Activity.class).create().get();
        GlassProfile.set(seed, GlassProfile.ALFIE);
        seed.getSharedPreferences(AlfieHome.DOCK_PREFS, 0).edit().clear().commit();
        AlfieHome.savePins(seed, AlfieHome.defaultPins(allApps()));
        ActivityController<AlfieAppsActivity> c = Robolectric.buildActivity(AlfieAppsActivity.class);
        AlfieAppsActivity a = c.create().get();
        AlfieAppsActivity.bind(a, allApps(), AlfieHome.defaultPins(allApps()));
        View root = a.findViewById(R.id.alfieAppsRoot);
        capture(root, "alfie-all-apps.png");
        ViewGroup grid = a.findViewById(R.id.alfieAppsGrid);
        assertTrue(grid.getChildCount() > 0);
        ViewGroup firstRow = (ViewGroup) grid.getChildAt(0);
        assertEquals("Netflix", String.valueOf(
                ((TextView) firstRow.getChildAt(0).findViewById(R.id.alfieDockLabel)).getText()));
        assertEquals(View.VISIBLE, firstRow.getChildAt(0).findViewById(R.id.alfieDockPin).getVisibility());
        boolean zeus = false;
        boolean playStore = false;
        boolean bili = false;
        java.util.Set<String> names = new java.util.HashSet<>();
        for (int r = 0; r < grid.getChildCount(); r++) {
            ViewGroup row = (ViewGroup) grid.getChildAt(r);
            for (int i = 0; i < row.getChildCount(); i++) {
                String name = String.valueOf(
                        ((TextView) row.getChildAt(i).findViewById(R.id.alfieDockLabel)).getText());
                names.add(name);
                Object tag = row.getChildAt(i).getTag();
                if ("Zeus".equals(name)) {
                    zeus = true;
                    assertEquals(View.GONE, row.getChildAt(i).findViewById(R.id.alfieDockPin).getVisibility());
                    assertEquals(R.drawable.ic_alfie_cat_browser, AlfieIcons.resFor("com.zeus.browser"));
                }
                if ("Play Store".equals(name)) playStore = true;
                if ("bilibili".equals(name) || "bili".equalsIgnoreCase(name)) bili = true;
                if (tag instanceof String) {
                    assertFalse("system helper in grid: " + tag,
                            AlfieIcons.hideFromAllApps(a, (String) tag));
                    assertTrue("document glyph still used for " + tag,
                            AlfieIcons.resFor((String) tag) != R.drawable.ic_alfie_generic
                                    || AlfieIcons.wordmark((String) tag) != null
                                    || AlfieIcons.letterMark(a, name) != null);
                }
            }
        }
        assertTrue("Zeus belongs in All apps", zeus);
        assertTrue("Play Store belongs in All apps", playStore);
        assertTrue("bilibili belongs in All apps", bili);
        assertFalse(names.contains("Apps"));
        assertFalse(names.contains("Netflix Observer"));
        assertFalse(names.contains("LeanKey Keyboard Pro"));
        boolean plex = false;
        for (int r = 0; r < grid.getChildCount(); r++) {
            ViewGroup row = (ViewGroup) grid.getChildAt(r);
            for (int i = 0; i < row.getChildCount(); i++) {
                String name = String.valueOf(
                        ((TextView) row.getChildAt(i).findViewById(R.id.alfieDockLabel)).getText());
                if ("Plex".equals(name)) {
                    plex = true;
                    android.widget.ImageView icon = row.getChildAt(i).findViewById(R.id.alfieDockIcon);
                    assertEquals(32f * a.getResources().getDisplayMetrics().density,
                            icon.getHeight(), 1f);
                }
                assertFalse("Plex must not be labelled Android", "Android".equals(name));
            }
        }
        assertTrue("Plex belongs in All apps", plex);
        c.destroy();
    }

    @Test
    public void alfieUnpinMenu() throws Exception {
        writeWeather();
        Intent i = new Intent().putExtra(GlassProfile.EXTRA, GlassProfile.ALFIE);
        ActivityController<MainActivity> c = Robolectric.buildActivity(MainActivity.class, i);
        MainActivity a = c.create().start().resume().get();
        View root = a.findViewById(R.id.root);
        stampHome(root);
        fillAlfie(root, a, false);
        root.measure(View.MeasureSpec.makeMeasureSpec(W, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(H, View.MeasureSpec.EXACTLY));
        root.layout(0, 0, W, H);
        ViewGroup dock = (ViewGroup) a.findViewById(R.id.alfieDock);
        AlfieHome.showDockMenu(root, dock.getChildAt(0), 0);
        capture(root, "alfie-unpin-menu.png");
        assertTrue(AlfieHome.menuOpen(root));
        View menu = AlfieHome.findMenu(root);
        assertNotNull(menu);
        LinearLayout rows = menu.findViewById(R.id.rows);
        assertEquals(2, rows.getChildCount());
        assertEquals("Move", String.valueOf(((TextView) rows.getChildAt(0).findViewById(R.id.title)).getText()));
        assertEquals("Unpin", String.valueOf(((TextView) rows.getChildAt(1).findViewById(R.id.title)).getText()));
        AlfieHome.dismissMenu(root);
        c.destroy();
    }

    @Test
    public void alfieHomeReorder() throws Exception {
        writeWeather();
        Intent i = new Intent().putExtra(GlassProfile.EXTRA, GlassProfile.ALFIE);
        ActivityController<MainActivity> c = Robolectric.buildActivity(MainActivity.class, i);
        MainActivity a = c.create().start().resume().get();
        View root = a.findViewById(R.id.root);
        stampHome(root);
        fillAlfie(root, a, false);
        ViewGroup dock = (ViewGroup) a.findViewById(R.id.alfieDock);
        assertTrue(AlfieHome.pickUpDock(0));
        assertTrue(AlfieHome.carrying());
        capture(root, "alfie-home-reorder.png");
        assertTrue("lifted tile", dock.getChildAt(0).getTranslationY() < 0);
        AlfieHome.dropDock();
        c.destroy();
    }

    @Test
    public void alfieHomeRecent() throws Exception {
        writeWeather();
        Intent i = new Intent().putExtra(GlassProfile.EXTRA, GlassProfile.ALFIE);
        ActivityController<MainActivity> c = Robolectric.buildActivity(MainActivity.class, i);
        MainActivity a = c.create().start().resume().get();
        View root = a.findViewById(R.id.root);
        stampHome(root);
        fillAlfie(root, a, true);
        capture(root, "alfie-home-recent.png");
        assertEquals(View.VISIBLE, a.findViewById(R.id.alfieContinue).getVisibility());
        assertEquals(WatchNext.RECENT, AlfieHome.continuePath(recentItems(a)));
        c.destroy();
    }

    @Test
    public void alfieClock() throws Exception {
        writeWeather();
        Activity seed = Robolectric.buildActivity(Activity.class).create().get();
        GlassProfile.set(seed, GlassProfile.ALFIE);
        ActivityController<ClockActivity> c = Robolectric.buildActivity(ClockActivity.class);
        ClockActivity a = c.create().get();
        View root = a.findViewById(android.R.id.content);
        View content = a.findViewById(R.id.dreamContent);
        if (content != null) {
            content.animate().cancel();
            content.setAlpha(1f);
        }
        ClockScene scene = a.scene();
        Weather.Snapshot snap = stubWeather();
        scene.bindWeather(snap);
        scene.bindNowPlaying("Play Date", "Melanie Martinez", art(), 138_000, 239_000);
        stamp(root, R.id.dreamClockHour, "14");
        stamp(root, R.id.dreamClockMinute, "45");
        stamp(root, R.id.dreamDate, "THU, 10 DEC 2026");
        captureClock(scene, root, "alfie-clock.png");
        assertAlfieClockBalanced(a);
        TextView hour = a.findViewById(R.id.dreamClockHour);
        assertEquals(AlfieHome.CLOCK_LOCK_SP * a.getResources().getDisplayMetrics().scaledDensity,
                hour.getTextSize(), 1f);
        assertTrue(a.findViewById(R.id.dreamAlfie) != null);
        assertEquals(View.VISIBLE, a.findViewById(R.id.dreamWeather).getVisibility());
        LinearLayout hours = a.findViewById(R.id.dreamHours);
        assertEquals(View.VISIBLE, hours.getVisibility());
        assertEquals(5, hours.getChildCount());
        assertEquals(View.VISIBLE, a.findViewById(R.id.dreamNowPlayingSlot).getVisibility());
        View np = a.findViewById(R.id.dreamNowPlayingSlot);
        View clockNp = ((ViewGroup) np).getChildCount() > 0 ? ((ViewGroup) np).getChildAt(0) : np;
        assertFalse("lock NP must not take D-pad focus", clockNp.isFocusable());
        assertFalse("lock NP must keep the 1dp glass edge, not a white focus ring",
                brightGlassEdge(clockNp));
        assertEquals("Play Date", String.valueOf(((TextView) np.findViewById(R.id.npTitle)).getText()));
        assertEquals("2:18", String.valueOf(((TextView) np.findViewById(R.id.npElapsed)).getText()));
        assertEquals("3:59", String.valueOf(((TextView) np.findViewById(R.id.npRemaining)).getText()));
        assertTrue("clock remaining clipped", np.findViewById(R.id.npRemaining).getHeight() > 0);
        View cards = a.findViewById(R.id.dreamCards);
        int colW = cards.getLayoutParams().width;
        assertTrue("clock column " + colW, colW <= Math.round(W * 0.45f) && colW >= Math.round(W * 0.40f));
        TextView clockHl = a.findViewById(R.id.dreamWeather).findViewById(R.id.wxHighLow);
        assertTrue(String.valueOf(clockHl.getText()), String.valueOf(clockHl.getText()).contains("H: 34°C"));
        TextView clockUv = a.findViewById(R.id.dreamWeather).findViewById(R.id.wxUvAqi);
        assertEquals(View.VISIBLE, clockUv.getVisibility());
        assertEquals("UV 6 · AQI 42", String.valueOf(clockUv.getText()));
        View clockControls = np.findViewById(R.id.npControls);
        assertTrue("clock lock screen must not show transport",
                clockControls == null || clockControls.getVisibility() == View.GONE);
        assertTrue(np.findViewById(R.id.npPlay) == null
                || np.findViewById(R.id.npPlay).getVisibility() != View.VISIBLE);
        assertTrue(np.findViewById(R.id.npPrevious) == null
                || np.findViewById(R.id.npPrevious).getVisibility() != View.VISIBLE);
        assertTrue(np.findViewById(R.id.npNext) == null
                || np.findViewById(R.id.npNext).getVisibility() != View.VISIBLE);
        assertEquals(View.VISIBLE, np.findViewById(R.id.npArt).getVisibility());
        assertEquals(View.VISIBLE, np.findViewById(R.id.npRibbon).getVisibility());
        assertEquals("Melanie Martinez",
                String.valueOf(((TextView) np.findViewById(R.id.npArtist)).getText()));
        c.destroy();
    }

    @Test
    public void alfieClockIdle() throws Exception {
        writeWeather();
        Activity seed = Robolectric.buildActivity(Activity.class).create().get();
        GlassProfile.set(seed, GlassProfile.ALFIE);
        ActivityController<ClockActivity> c = Robolectric.buildActivity(ClockActivity.class);
        ClockActivity a = c.create().get();
        View root = a.findViewById(android.R.id.content);
        View content = a.findViewById(R.id.dreamContent);
        if (content != null) {
            content.animate().cancel();
            content.setAlpha(1f);
        }
        ClockScene scene = a.scene();
        scene.bindWeather(stubWeather());
        scene.bindNowPlaying("", "", null, 0, 0);
        stamp(root, R.id.dreamClockHour, "17");
        stamp(root, R.id.dreamClockMinute, "26");
        stamp(root, R.id.dreamDate, "THU, 10 DEC 2026");
        captureClock(scene, root, "alfie-clock-idle.png");
        assertAlfieClockBalanced(a);
        View np = a.findViewById(R.id.dreamNowPlayingSlot);
        View clockNp = ((ViewGroup) np).getChildCount() > 0 ? ((ViewGroup) np).getChildAt(0) : np;
        assertFalse("idle lock NP must not take D-pad focus", clockNp.isFocusable());
        assertFalse("idle lock NP must keep the 1dp glass edge, not a white focus ring",
                brightGlassEdge(clockNp));
        assertEquals(View.VISIBLE, np.getVisibility());
        assertEquals("Nothing playing", String.valueOf(((TextView) np.findViewById(R.id.npTitle)).getText()));
        assertTrue("idle times hidden",
                np.findViewById(R.id.npElapsed).getVisibility() != View.VISIBLE
                        || String.valueOf(((TextView) np.findViewById(R.id.npElapsed)).getText()).isEmpty());
        c.destroy();
    }

    @Test
    public void defaultHomeUnchanged() throws Exception {
        ActivityController<MainActivity> c = Robolectric.buildActivity(MainActivity.class);
        MainActivity a = c.create().start().resume().get();
        View root = a.findViewById(R.id.root);
        stamp(root, R.id.clock, "14:45");
        stamp(root, R.id.date, "Thursday, 10 December");
        capture(root, "default-home.png");
        assertEquals(View.GONE, a.findViewById(R.id.alfieBackdrop).getVisibility());
        assertEquals(View.GONE, a.findViewById(R.id.alfieColumn).getVisibility());
        assertEquals(View.GONE, a.findViewById(R.id.alfieDock).getVisibility());
        c.destroy();
    }

    private static void fillAlfie(View root, Activity a, boolean recent) {
        AlfieHome.bindWeather(root.findViewById(R.id.alfieWeather), a, stubWeather());
        View np = root.findViewById(R.id.npBlockAlfie);
        AlfieHome.bindNowPlaying(np, "Play Date", "Melanie Martinez", art(), 138_000, 239_000);
        ViewGroup dock = root.findViewById(R.id.alfieDock);
        AlfieHome.bindDock(dock, a, false);
        ViewGroup row = root.findViewById(R.id.alfieContinue);
        AlfieHome.bindContinue(row, a, recent ? recentItems(a) : watchNextItems());
    }

    private static void stampHome(View root) {
        stamp(root, R.id.clock, "14:45");
        stamp(root, R.id.date, "Thu, 10 Dec 2026");
    }

    private static void writeWeather() {
        android.content.Context ctx = org.robolectric.RuntimeEnvironment.getApplication();
        ctx.getSharedPreferences(Weather.PREFS, 0).edit()
                .putString(Weather.KEY_JSON, WX)
                .putString(Weather.KEY_AQ, "{\"current\":{\"us_aqi\":42}}")
                .putLong(Weather.KEY_AT, System.currentTimeMillis())
                .commit();
    }

    private static Weather.Snapshot stubWeather() {
        return Weather.parse(WX, System.currentTimeMillis()).withAqi(42);
    }

    private static Bitmap art() {
        Bitmap bmp = Bitmap.createBitmap(72, 72, Bitmap.Config.ARGB_8888);
        bmp.eraseColor(0xFFE8A0C8);
        Canvas c = new Canvas(bmp);
        android.graphics.Paint p = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        p.setColor(0xFFC45C9A);
        c.drawCircle(36, 36, 22, p);
        return bmp;
    }

    private static List<String> allApps() {
        List<String> out = new ArrayList<>();
        out.add("com.netflix.ninja");
        out.add("com.google.android.youtube.tv");
        out.add("com.disney.disneyplus");
        out.add("com.wbd.stream");
        out.add("com.amazon.amazonvideo.livingroom");
        out.add("com.bstar.intl");
        out.add("com.spotify.tv.android");
        out.add("com.zeus.browser");
        out.add("org.telegram.messenger");
        out.add("com.plexapp.android");
        out.add("com.android.vending");
        out.add("com.yokee.karaoke");
        out.add("com.karafun.tv");
        out.add("com.mewatch.tv");
        out.add("com.viu.tv");
        out.add("tv.twitch.android.app");
        out.add("com.example.livetv");
        out.add("com.castplay.tv");
        out.add("com.ionitech.airscreen");
        out.add("com.example.bluetooth.audio");
        out.add("com.example.multimedia.player");
        out.add("com.android.browser");
        out.add("com.android.deskclock");
        out.add("com.example.cryptotv");
        out.add("com.example.epop");
        out.add("com.netflix.observer");
        out.add("com.liskovsoft.leankeykeyboard");
        out.add("com.example.disclaimer.customization");
        return out;
    }

    private static List<WatchNext.Item> watchNextItems() {
        List<WatchNext.Item> out = new ArrayList<>();
        String pkg = "com.gathin.tvhome";
        out.add(item("Stranger Things", "S4 E3 · Chapter Three", R.drawable.ic_wx_storm, 1_800_000, 3_600_000));
        out.add(item("Wednesday", "S1 E4 · Woe What a Night", R.drawable.ic_wx_cloud, 900_000, 2_400_000));
        out.add(item("The Bear", "S2 E1 · Beef", R.drawable.ic_wx_rain, 1_200_000, 2_000_000));
        out.add(item("Bluey", "S3 E12 · Relax", R.drawable.ic_wx_sun, 240_000, 420_000));
        out.add(item("Arcane", "S1 E3 · Some Mysteries", R.drawable.ic_apps, 1_500_000, 2_400_000));
        for (WatchNext.Item it : out) {
            assertEquals(pkg, it.pkg);
        }
        return out;
    }

    private static WatchNext.Item item(String title, String episode, int drawable, long pos, long dur) {
        String uri = posterFile(title, posterColor(drawable));
        return new WatchNext.Item(title, episode, uri, null, "com.gathin.tvhome", pos, dur, false);
    }

    private static int posterColor(int drawable) {
        if (drawable == R.drawable.ic_wx_storm) return 0xFF7C4DFF;
        if (drawable == R.drawable.ic_wx_cloud) return 0xFF90A4AE;
        if (drawable == R.drawable.ic_wx_rain) return 0xFF039BE5;
        if (drawable == R.drawable.ic_wx_sun) return 0xFFFFB300;
        return 0xFF546E7A;
    }

    private static String posterFile(String name, int color) {
        try {
            Bitmap bmp = Bitmap.createBitmap(320, 180, Bitmap.Config.ARGB_8888);
            bmp.eraseColor(color);
            Canvas c = new Canvas(bmp);
            android.graphics.Paint p = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
            p.setColor(0x66FFFFFF);
            c.drawCircle(160, 80, 48, p);
            java.io.File f = new java.io.File(System.getProperty("java.io.tmpdir"),
                    "cw-" + name.replace(' ', '_') + ".png");
            java.io.FileOutputStream os = new java.io.FileOutputStream(f);
            bmp.compress(Bitmap.CompressFormat.PNG, 100, os);
            os.close();
            return f.toURI().toString();
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    private static List<WatchNext.Item> recentItems(Activity a) {
        List<WatchNext.Item> out = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            out.add(new WatchNext.Item(AlfieHome.SLOT_LABELS[i], "", null, null,
                    GlassProfile.DOCK_SLOTS[i][0], 0, 0, true));
        }
        return out;
    }

    private static void assertDockLabelDrawn(TextView label) {
        assertNotNull(label);
        assertEquals(View.VISIBLE, label.getVisibility());
        int w = label.getWidth();
        int h = label.getHeight();
        assertTrue("dock label size " + w + "x" + h + " text=" + label.getText(), w > 8 && h > 8);
        Bitmap bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        label.draw(new Canvas(bmp));
        int white = 0;
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int p = bmp.getPixel(x, y);
                if (Color.alpha(p) > 80
                        && Color.red(p) + Color.green(p) + Color.blue(p) > 500) {
                    white++;
                }
            }
        }
        assertTrue("dock label must draw white pixels: " + label.getText() + " hits=" + white,
                white > 8);
    }

    /** True when the glass stroke is Fan HUD cyan (focused Now Playing). */
    private static boolean cyanGlassEdge(View v) {
        if (v == null || v.getBackground() == null) return false;
        int w = Math.max(1, v.getWidth());
        int h = Math.max(1, v.getHeight());
        android.graphics.drawable.Drawable bg = v.getBackground();
        Bitmap bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        bg.setBounds(0, 0, w, h);
        bg.draw(new Canvas(bmp));
        int hits = 0;
        int band = Math.min(4, Math.min(w, h) / 4);
        for (int x = 0; x < w; x += 2) {
            for (int t = 0; t < band; t++) {
                if (cyanPixel(bmp.getPixel(x, t))) hits++;
                if (cyanPixel(bmp.getPixel(x, h - 1 - t))) hits++;
            }
        }
        return hits > 12;
    }

    private static boolean cyanPixel(int p) {
        return Color.alpha(p) > 160
                && Color.green(p) > 180 && Color.blue(p) > 200
                && Color.red(p) < 160;
    }

    /** True when the glass stroke is the 3dp dock-matching white focus ring. */
    private static boolean brightGlassEdge(View v) {
        if (v == null || v.getBackground() == null) return false;
        int w = Math.max(1, v.getWidth());
        int h = Math.max(1, v.getHeight());
        android.graphics.drawable.Drawable bg = v.getBackground();
        Bitmap bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        bg.setBounds(0, 0, w, h);
        bg.draw(new Canvas(bmp));
        int hits = 0;
        int band = Math.min(4, Math.min(w, h) / 4);
        for (int x = 0; x < w; x += 2) {
            for (int t = 0; t < band; t++) {
                if (brightPixel(bmp.getPixel(x, t))) hits++;
                if (brightPixel(bmp.getPixel(x, h - 1 - t))) hits++;
            }
        }
        return hits > 12;
    }

    private static boolean brightPixel(int p) {
        return Color.alpha(p) > 160
                && Color.red(p) + Color.green(p) + Color.blue(p) > 600;
    }

    private static void assertWhiteGlyph(android.widget.ImageView icon) {
        assertNotNull(icon);
        assertNotNull(icon.getDrawable());
        assertFalse(icon.getDrawable() instanceof android.graphics.drawable.BitmapDrawable);
        int w = Math.max(1, icon.getWidth());
        int h = Math.max(1, icon.getHeight());
        Bitmap bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(bmp);
        icon.draw(c);
        int white = 0;
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int p = bmp.getPixel(x, y);
                int sum = Color.red(p) + Color.green(p) + Color.blue(p);
                if (Color.alpha(p) > 80 && sum > 600) white++;
            }
        }
        assertTrue("dock glyph missing white pixels", white > 8);
    }

    private static void assertWhiteGlyphOnGreyDisc(View play) {
        assertNotNull(play);
        int w = Math.max(1, play.getWidth());
        int h = Math.max(1, play.getHeight());
        Bitmap bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(bmp);
        play.draw(c);
        boolean grey = false;
        boolean white = false;
        boolean solidWhiteDisc = true;
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int p = bmp.getPixel(x, y);
                int a = Color.alpha(p);
                if (a < 80) continue;
                int sum = Color.red(p) + Color.green(p) + Color.blue(p);
                if (sum > 200 && sum < 420) grey = true;
                if (sum > 600) white = true;
                if (sum < 600) solidWhiteDisc = false;
            }
        }
        assertTrue("play button missing grey disc", grey);
        assertTrue("play button missing white glyph", white);
        assertFalse("play disc must not be solid white", solidWhiteDisc);
    }

    private static void stamp(View root, int id, String text) {
        View v = root.findViewById(id);
        if (v instanceof TextClock) ((TextClock) v).setText(text);
        else if (v instanceof TextView) ((TextView) v).setText(text);
    }

    private static void captureClock(ClockScene scene, View root, String name) throws Exception {
        shadowOf(root.getContext().getMainLooper()).idle();
        root.measure(View.MeasureSpec.makeMeasureSpec(W, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(H, View.MeasureSpec.EXACTLY));
        root.layout(0, 0, W, H);
        scene.placeAlfieClock();
        shadowOf(root.getContext().getMainLooper()).idle();
        capture(root, name);
        scene.placeAlfieClock();
    }

    /** Distance from the lower glyph's baseline to the upper glyph's cap of {@code below}. */
    private static int visualGap(TextView above, TextView below, float belowCap) {
        android.graphics.Paint.FontMetricsInt afm = above.getPaint().getFontMetricsInt();
        android.graphics.Paint.FontMetricsInt bfm = below.getPaint().getFontMetricsInt();
        int aboveBaseline = above.getTop() - afm.ascent;
        int belowTop = below.getTop() - bfm.ascent - Math.round(below.getTextSize() * belowCap);
        return belowTop - aboveBaseline;
    }

    /** Time+date, divider and cards share a vertical centre near the middle of 1080p. */
    private static void assertAlfieClockBalanced(Activity a) {
        View content = a.findViewById(R.id.dreamContent);
        View time = a.findViewById(R.id.dreamAlfie);
        View cards = a.findViewById(R.id.dreamCards);
        View divider = a.findViewById(R.id.dreamDivider);
        View minute = a.findViewById(R.id.dreamClockMinute);
        View date = a.findViewById(R.id.dreamDate);
        assertNotNull(content);
        assertNotNull(time);
        assertNotNull(cards);
        assertNotNull(divider);
        assertTrue("clock cluster should hug " + content.getWidth(), content.getWidth() < W - 80);
        float contentMid = content.getY() + content.getHeight() / 2f;
        assertTrue("clock cluster mid " + contentMid, Math.abs(contentMid - H / 2f) < 48);
        float contentMidX = content.getX() + content.getWidth() / 2f;
        assertTrue("clock cluster x " + contentMidX, Math.abs(contentMidX - W / 2f) < 48);
        float timeMid = content.getY() + time.getTop() + time.getHeight() / 2f;
        float cardsMid = content.getY() + cards.getTop() + cards.getHeight() / 2f;
        assertTrue("time vs cards " + timeMid + " / " + cardsMid, Math.abs(timeMid - cardsMid) < 36);
        View hour = a.findViewById(R.id.dreamClockHour);
        int dateGap = visualGap((TextView) minute, (TextView) date, 0.80f);
        assertTrue("date gap " + dateGap, dateGap >= 14 && dateGap <= 28);
        int digitGap = visualGap((TextView) hour, (TextView) minute, 0.72f);
        assertTrue("digit gap " + digitGap, digitGap >= 8 && digitGap <= 20);
        float hx = hour.getLeft() + hour.getWidth() / 2f;
        float mx = minute.getLeft() + minute.getWidth() / 2f;
        float dx = date.getLeft() + date.getWidth() / 2f;
        assertTrue("hour vs date x " + hx + "/" + dx, Math.abs(hx - dx) < 8);
        assertTrue("minute vs date x " + mx + "/" + dx, Math.abs(mx - dx) < 8);
        assertEquals(Gravity.CENTER_HORIZONTAL,
                ((TextView) hour).getGravity() & Gravity.HORIZONTAL_GRAVITY_MASK);
        int colH = Math.max(time.getHeight(), cards.getHeight());
        assertTrue("divider " + divider.getHeight() + " vs " + colH,
                divider.getHeight() >= colH - 12);
    }

    private static void capture(View root, String name) throws Exception {
        shadowOf(root.getContext().getMainLooper()).idle();
        root.measure(View.MeasureSpec.makeMeasureSpec(W, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(H, View.MeasureSpec.EXACTLY));
        root.layout(0, 0, W, H);
        FanHome.alignHudAppsToContinue(root);
        root.measure(View.MeasureSpec.makeMeasureSpec(W, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(H, View.MeasureSpec.EXACTLY));
        root.layout(0, 0, W, H);
        root.setLayerType(View.LAYER_TYPE_SOFTWARE, null);
        Bitmap bmp = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bmp);
        root.draw(canvas);
        File dir = new File("/opt/cursor/artifacts");
        if (!dir.isDirectory() && !dir.mkdirs()) {
            dir = new File("build/reports/alfie");
            dir.mkdirs();
        }
        File out = new File(dir, name);
        FileOutputStream os = new FileOutputStream(out);
        bmp.compress(Bitmap.CompressFormat.PNG, 100, os);
        os.close();
        assertTrue(name + " empty", out.length() > 0);
        boolean varied = false;
        int first = bmp.getPixel(0, 0);
        for (int y = 0; y < H && !varied; y += 12) {
            for (int x = 0; x < W; x += 12) {
                if (bmp.getPixel(x, y) != first) {
                    varied = true;
                    break;
                }
            }
        }
        assertTrue("blank screenshot " + name, varied);
        assertTrue("too dark " + name, Color.red(first) + Color.green(first) + Color.blue(first) < 80
                || varied);
    }
}
