package com.gathin.tvhome;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.HorizontalScrollView;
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
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

/**
 * Round 19/21: HUD Apps viewport clips to the last visible Continue Watching
 * card (Fan TV: 6 cards, 7+ pins including Crunchyroll and Prime Video). Living
 * uses the same clip with 96dp tiles (4 visible at rest).
 */
@RunWith(org.robolectric.RobolectricTestRunner.class)
@Config(sdk = 30, qualifiers = "w960dp-h540dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
public class HudAppsAlignTest {

    private static final int W = 1920;
    private static final int H = 1080;
    private static final String WX = "{"
            + "\"current\":{\"time\":\"2026-12-10T14:00\",\"interval\":900,"
            + "\"temperature_2m\":31,\"apparent_temperature\":34,\"weather_code\":51,"
            + "\"wind_speed_10m\":12,\"relative_humidity_2m\":68,\"is_day\":1,\"uv_index\":6},"
            + "\"hourly\":{\"time\":[\"2026-12-10T14:00\"],\"temperature_2m\":[31],"
            + "\"weather_code\":[51],\"visibility\":[10000]},"
            + "\"daily\":{\"time\":[\"2026-12-10\"],"
            + "\"temperature_2m_max\":[34],\"temperature_2m_min\":[28],\"uv_index_max\":[6]}}";

    @Before
    public void setUp() {
        Activity seed = Robolectric.buildActivity(Activity.class).create().get();
        GlassProfile.set(seed, GlassProfile.DEFAULT);
        seed.getSharedPreferences(Weather.PREFS, 0).edit().clear().commit();
        WatchNextArt.inline = true;
        WatchNextArt.clearCache();
        JarvisBackdrop.processCold = true;
        JarvisBackdrop.skipCodec = true;
        FanHome.launching = false;
        FanHome.lastNaturalAppsOffsetPx = 0;
        FanHome.lastNaturalAppsClipped = false;
        FanHome.lastAlignLog = "";
        WeatherWidget.io = Runnable::run;
        WeatherWidget.urlGet = url -> null;
    }

    @After
    public void tearDown() {
        Activity seed = Robolectric.buildActivity(Activity.class).create().get();
        GlassProfile.set(seed, GlassProfile.DEFAULT);
        JarvisBackdrop.skipCodec = false;
        FanHome.launching = false;
        WatchNextArt.inline = false;
        WatchNextArt.clearCache();
        WeatherWidget.resetForTests();
    }

    @Test
    public void fanTvAppsViewportMatchesContinue() throws Exception {
        MainActivity a = start(GlassProfile.FAN);
        View root = a.findViewById(R.id.root);
        fill(root, a, tvPins(), tvWatchNext());
        layout(root);
        assertTvFixture(root, "fan");
        capture(root, "fan-apps-rest.png");
        focusLastApp(root);
        assertLastAppFullyVisible(root, "fan");
        captureDrawn(root, "fan-apps-scrolled.png");
        destroy(a);
    }

    @Test
    public void alfieTvAppsViewportMatchesContinue() throws Exception {
        MainActivity a = start(GlassProfile.ALFIE);
        View root = a.findViewById(R.id.root);
        fill(root, a, tvPins(), tvWatchNext());
        layout(root);
        assertTvFixture(root, "alfie");
        capture(root, "alfie-apps-rest.png");
        focusLastApp(root);
        assertLastAppFullyVisible(root, "alfie");
        captureDrawn(root, "alfie-apps-scrolled.png");
        destroy(a);
    }

    @Test
    public void fanReAlignsWhenWatchNextArrives() {
        MainActivity a = start(GlassProfile.FAN);
        View root = a.findViewById(R.id.root);
        fill(root, a, tvPins(), new ArrayList<WatchNext.Item>());
        layout(root);
        AlfieHome.bindContinue((ViewGroup) root.findViewById(R.id.alfieContinue), a, tvWatchNext());
        layout(root);
        assertTvFixture(root, "fan-watchnext");
        destroy(a);
    }

    @Test
    public void livingTvAppsViewportMatchesContinue() throws Exception {
        MainActivity a = start(GlassProfile.LIVING);
        View root = a.findViewById(R.id.root);
        fill(root, a, tvPins(), tvWatchNext());
        layout(root);
        assertTvFixture(root, "living");
        ViewGroup dock = root.findViewById(R.id.alfieDock);
        int livingW = Math.round(FanHome.LIVING_DOCK_TILE_W_DP
                * a.getResources().getDisplayMetrics().density);
        assertEquals("living dock tiles stay 96dp", livingW, dock.getChildAt(0).getLayoutParams().width);
        capture(root, "living-apps-rest.png");
        focusLastApp(root);
        assertLastAppFullyVisible(root, "living");
        captureDrawn(root, "living-apps-scrolled.png");
        destroy(a);
    }

    @Test
    public void livingFourCardAppsViewport() throws Exception {
        MainActivity a = start(GlassProfile.LIVING);
        View root = a.findViewById(R.id.root);
        fill(root, a, livingPins(), livingWatchNext());
        layout(root);
        ViewGroup track = root.findViewById(R.id.alfieContinueTrack);
        ViewGroup dock = root.findViewById(R.id.alfieDock);
        assertEquals(4, track.getChildCount());
        assertEquals(6, dock.getChildCount());
        assertEquals(AlfieHome.APPS_KEY, dock.getChildAt(dock.getChildCount() - 1).getTag());
        int livingW = Math.round(FanHome.LIVING_DOCK_TILE_W_DP
                * a.getResources().getDisplayMetrics().density);
        assertEquals("living dock tiles stay 96dp", livingW, dock.getChildAt(0).getLayoutParams().width);
        assertAligned(root, "living-4");
        assertTrue("living-4 partial tile at rest log=" + FanHome.lastAlignLog,
                !FanHome.hudAppsPartialAtRest(root));
        capture(root, "living-apps-four.png");
        destroy(a);
    }

    @Test
    public void livingSixCardsStayClippedToFourOnInflate() throws Exception {
        MainActivity a = start(GlassProfile.LIVING);
        View root = a.findViewById(R.id.root);
        fill(root, a, tvPins(), tvWatchNext());
        layout(root);
        assertLivingFourVisible(root, "inflate");
        capture(root, "living-apps-six-clipped.png");
        destroy(a);
    }

    @Test
    public void livingRefreshHudMediaKeepsFourVisible() throws Exception {
        MainActivity a = start(GlassProfile.LIVING);
        View root = a.findViewById(R.id.root);
        AlfieHome.bindDock((ViewGroup) root.findViewById(R.id.alfieDock), a, tvPins());
        AlfieHome.bindContinue((ViewGroup) root.findViewById(R.id.alfieContinue), a,
                new ArrayList<WatchNext.Item>());
        layout(root);
        // Empty -> 6 items (Watch Next arriving after resume), then pin + align.
        AlfieHome.bindContinue((ViewGroup) root.findViewById(R.id.alfieContinue), a, tvWatchNext());
        FanHome.compactContinue((ViewGroup) root.findViewById(R.id.alfieContinue),
                a.getResources().getDisplayMetrics().density);
        FanHome.clipLivingRows(root, a.getResources().getDisplayMetrics().density);
        layout(root);
        assertLivingFourVisible(root, "empty-to-six");
        // Populated -> repopulated with 6 items again.
        AlfieHome.bindContinue((ViewGroup) root.findViewById(R.id.alfieContinue), a, tvWatchNext());
        FanHome.refreshHudMedia(a, root);
        AlfieHome.bindContinue((ViewGroup) root.findViewById(R.id.alfieContinue), a, tvWatchNext());
        FanHome.compactContinue((ViewGroup) root.findViewById(R.id.alfieContinue),
                a.getResources().getDisplayMetrics().density);
        FanHome.clipLivingRows(root, a.getResources().getDisplayMetrics().density);
        layout(root);
        assertLivingFourVisible(root, "six-to-six");
        stamp(root, R.id.clock, "01:08");
        stamp(root, R.id.date, "Thu, 10 Dec 2026");
        View np = root.findViewById(R.id.npBlockAlfie);
        AlfieHome.bindNowPlaying(np, "Play Date", "Melanie Martinez", null, 138_000, 239_000);
        FanHome.tintSeeker(np);
        capture(root, "living-apps-repopulate.png");
        destroy(a);
    }

    @Test
    public void livingWideAlignCannotUnlockFourCap() throws Exception {
        MainActivity a = start(GlassProfile.LIVING);
        View root = a.findViewById(R.id.root);
        fill(root, a, tvPins(), tvWatchNext());
        layout(root);
        View hsv = root.findViewById(R.id.alfieDockScroll);
        FanHome.wrapHudAppsClip(hsv, 2000);
        FanHome.alignHudAppsToContinue(root);
        layout(root);
        int cap = FanHome.livingViewportPx(root);
        View host = FanHome.clipHost(hsv);
        assertTrue("living Apps host after fake-wide wrap hostW=" + host.getWidth() + " cap=" + cap,
                host.getWidth() <= cap + 2);
        assertLivingFourVisible(root, "wide-unlock");
        destroy(a);
    }

    @Test
    public void livingLastFullyVisibleIsFourthOfSix() {
        MainActivity a = start(GlassProfile.LIVING);
        View root = a.findViewById(R.id.root);
        fill(root, a, tvPins(), tvWatchNext());
        layout(root);
        ViewGroup track = root.findViewById(R.id.alfieContinueTrack);
        assertEquals(6, track.getChildCount());
        assertEquals(3, track.indexOfChild(FanHome.lastFullyVisibleCw(root, track)));
        destroy(a);
    }

    @Test
    public void fanUnmeasuredContinueDoesNotTreatEveryCardVisible() {
        assertUnmeasuredContinueDoesNotExpand(GlassProfile.FAN);
    }

    @Test
    public void alfieUnmeasuredContinueDoesNotTreatEveryCardVisible() {
        assertUnmeasuredContinueDoesNotExpand(GlassProfile.ALFIE);
    }

    /**
     * HSV width 0 used to fall back to the 1920px screen, so every CW card
     * counted as visible and Apps expanded to the full track.
     */
    private void assertUnmeasuredContinueDoesNotExpand(String profile) {
        MainActivity a = start(profile);
        View root = a.findViewById(R.id.root);
        fill(root, a, tvPins(), tvWatchNext());
        layout(root);
        View appsHost = FanHome.clipHost(root.findViewById(R.id.alfieDockScroll));
        int before = Math.max(appsHost.getWidth(), appsHost.getMeasuredWidth());
        View hsv = root.findViewById(R.id.alfieContinueScroll);
        View cwHost = FanHome.clipHost(hsv);
        int zero = View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.EXACTLY);
        hsv.measure(zero, zero);
        hsv.layout(0, 0, 0, 0);
        if (cwHost != hsv) {
            cwHost.measure(zero, zero);
            cwHost.layout(0, 0, 0, 0);
        }
        ViewGroup track = root.findViewById(R.id.alfieContinueTrack);
        assertEquals(profile + " unmeasured lastCw", null,
                FanHome.lastFullyVisibleCw(root, track));
        FanHome.alignHudAppsToContinue(root);
        int after = Math.max(appsHost.getWidth(), appsHost.getMeasuredWidth());
        assertTrue(profile + " Apps grew from " + before + " to " + after,
                after <= before + 2);
        destroy(a);
    }

    private ActivityController<MainActivity> controller;

    private MainActivity start(String profile) {
        writeWeather();
        Intent i = new Intent().putExtra(GlassProfile.EXTRA, profile);
        controller = Robolectric.buildActivity(MainActivity.class, i);
        return controller.create().start().resume().get();
    }

    private void destroy(MainActivity a) {
        if (controller != null) controller.destroy();
        controller = null;
    }

    private static void fill(View root, Activity a, List<String> pins, List<WatchNext.Item> cw) {
        AlfieHome.bindWeather(root.findViewById(R.id.alfieWeather), a,
                Weather.parse(WX, System.currentTimeMillis()).withAqi(42));
        View np = root.findViewById(R.id.npBlockAlfie);
        AlfieHome.bindNowPlaying(np, "Play Date", "Melanie Martinez", null, 138_000, 239_000);
        FanHome.tintSeeker(np);
        AlfieHome.bindDock((ViewGroup) root.findViewById(R.id.alfieDock), a, pins);
        AlfieHome.bindContinue((ViewGroup) root.findViewById(R.id.alfieContinue), a, cw);
        stamp(root, R.id.clock, "01:08");
        stamp(root, R.id.date, "Thu, 10 Dec 2026");
        if (a instanceof MainActivity && ((MainActivity) a).jarvis != null) {
            ((MainActivity) a).jarvis.showStill();
        }
    }

    private static void stamp(View root, int id, String text) {
        View v = root.findViewById(id);
        if (v instanceof TextClock) ((TextClock) v).setFormat12Hour("'" + text + "'");
        if (v instanceof TextView) ((TextView) v).setText(text);
    }

    private static void layout(View root) {
        root.measure(View.MeasureSpec.makeMeasureSpec(W, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(H, View.MeasureSpec.EXACTLY));
        root.layout(0, 0, W, H);
        FanHome.alignHudAppsToContinue(root);
        shadowOf(root.getContext().getMainLooper()).idle();
        root.measure(View.MeasureSpec.makeMeasureSpec(W, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(H, View.MeasureSpec.EXACTLY));
        root.layout(0, 0, W, H);
        FanHome.alignHudAppsToContinue(root);
        shadowOf(root.getContext().getMainLooper()).idle();
        root.measure(View.MeasureSpec.makeMeasureSpec(W, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(H, View.MeasureSpec.EXACTLY));
        root.layout(0, 0, W, H);
    }

    private static void capture(View root, String name) throws Exception {
        FanHome.revealHud(root, false);
        layout(root);
        captureDrawn(root, name);
    }

    private static void captureDrawn(View root, String name) throws Exception {
        FanHome.revealHud(root, false);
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
    }

    private static void assertTvFixture(View root, String who) {
        ViewGroup track = root.findViewById(R.id.alfieContinueTrack);
        ViewGroup dock = root.findViewById(R.id.alfieDock);
        assertEquals(who + " CW count", 6, track.getChildCount());
        assertTrue(who + " pins " + dock.getChildCount(), dock.getChildCount() >= 8);
        assertEquals(AlfieHome.APPS_KEY, dock.getChildAt(dock.getChildCount() - 1).getTag());
        boolean crunchy = false;
        boolean prime = false;
        for (int i = 0; i < dock.getChildCount(); i++) {
            Object tag = dock.getChildAt(i).getTag();
            String s = tag == null ? "" : String.valueOf(tag);
            if (s.contains("crunchyroll")) crunchy = true;
            if (s.contains("amazonvideo") || s.contains("prime")) prime = true;
        }
        assertTrue(who + " missing Crunchyroll", crunchy);
        assertTrue(who + " missing Prime Video", prime);
        assertAligned(root, who);
        assertTrue(who + " partial tile at rest log=" + FanHome.lastAlignLog,
                !FanHome.hudAppsPartialAtRest(root));
    }

    private static void assertLivingFourVisible(View root, String who) {
        ViewGroup track = root.findViewById(R.id.alfieContinueTrack);
        ViewGroup dock = root.findViewById(R.id.alfieDock);
        assertTrue(who + " CW items " + track.getChildCount(), track.getChildCount() > 4);
        assertTrue(who + " Apps items " + dock.getChildCount(), dock.getChildCount() > 4);
        View cwHsv = root.findViewById(R.id.alfieContinueScroll);
        View cwHost = FanHome.clipHost(cwHsv);
        View appsHsv = root.findViewById(R.id.alfieDockScroll);
        View appsHost = FanHome.clipHost(appsHsv);
        int cap = FanHome.livingViewportPx(root);
        assertTrue(who + " CW hostW=" + cwHost.getWidth() + " cap=" + cap,
                cwHost.getWidth() <= cap + 2);
        assertTrue(who + " Apps hostW=" + appsHost.getWidth() + " cap=" + cap,
                appsHost.getWidth() <= cap + 2);
        int cwVis = FanHome.fullyVisibleCount(root, track, cwHost);
        int appsVis = FanHome.fullyVisibleCount(root, dock, appsHost);
        assertTrue(who + " CW visible=" + cwVis + " log=" + FanHome.lastAlignLog,
                cwVis <= FanHome.LIVING_VISIBLE_APPS && cwVis >= 1);
        assertTrue(who + " Apps visible=" + appsVis + " log=" + FanHome.lastAlignLog,
                appsVis <= FanHome.LIVING_VISIBLE_APPS && appsVis >= 1);
        assertEquals(who + " Apps clip tag", FanHome.HUD_APPS_CLIP_TAG, appsHost.getTag());
        assertTrue(who + " CW clip host clips",
                cwHost instanceof ViewGroup && ((ViewGroup) cwHost).getClipChildren());
        assertTrue(who + " Apps clip host clips",
                appsHost instanceof ViewGroup && ((ViewGroup) appsHost).getClipChildren());
        assertTrue(who + " partial Apps at rest log=" + FanHome.lastAlignLog,
                !FanHome.hudAppsPartialAtRest(root));
        View lastCw = FanHome.lastFullyVisibleCw(root, track);
        int hostRight = FanHome.offsetX(root, appsHost, false) + appsHost.getWidth();
        int cwRight = FanHome.offsetX(root, lastCw, false) + lastCw.getWidth();
        int slop = Math.max(2, Math.round(FanHome.APPS_ALIGN_DP
                * root.getResources().getDisplayMetrics().density));
        assertTrue(who + " Apps vs 4th CW offset=" + (hostRight - cwRight),
                Math.abs(hostRight - cwRight) <= slop);
    }

    private static void assertAligned(View root, String who) {
        float dp = root.getResources().getDisplayMetrics().density;
        int slop = Math.max(1, Math.round(FanHome.APPS_ALIGN_DP * dp));
        View hsv = root.findViewById(R.id.alfieDockScroll);
        View host = FanHome.clipHost(hsv);
        ViewGroup track = root.findViewById(R.id.alfieContinueTrack);
        View lastCw = FanHome.lastFullyVisibleCw(root, track);
        int hostRight = FanHome.offsetX(root, host, false) + host.getWidth();
        int cwRight = FanHome.offsetX(root, lastCw, false) + lastCw.getWidth();
        int offset = hostRight - cwRight;
        assertTrue(who + " viewport vs last CW offset=" + offset + "px hostRight=" + hostRight
                        + " cwRight=" + cwRight + " hostW=" + host.getWidth()
                        + " log=" + FanHome.lastAlignLog,
                Math.abs(offset) <= slop);
        assertEquals(who + " clip tag", FanHome.HUD_APPS_CLIP_TAG, host.getTag());
    }

    private static void focusLastApp(View root) {
        ViewGroup dock = root.findViewById(R.id.alfieDock);
        View first = dock.getChildAt(0);
        if (first != null) first.requestFocus();
        View last = dock.getChildAt(dock.getChildCount() - 1);
        int guards = 0;
        while (last != null && root.findFocus() != last && guards++ < 24) {
            root.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_RIGHT));
            root.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_DPAD_RIGHT));
            shadowOf(root.getContext().getMainLooper()).idle();
        }
        if (root.findFocus() != last && last != null) last.requestFocus();
        HorizontalScrollView hsv = root.findViewById(R.id.alfieDockScroll);
        FanHome.scrollHudTileIntoView(hsv, last);
        if (hsv != null && last != null) {
            int w = hsv.getWidth();
            if (last.getRight() > hsv.getScrollX() + w) {
                hsv.scrollTo(Math.max(0, last.getRight() - w), 0);
            }
        }
        shadowOf(root.getContext().getMainLooper()).idle();
    }

    private static void assertLastAppFullyVisible(View root, String who) {
        ViewGroup dock = root.findViewById(R.id.alfieDock);
        View last = dock.getChildAt(dock.getChildCount() - 1);
        View hsv = root.findViewById(R.id.alfieDockScroll);
        View host = FanHome.clipHost(hsv);
        int slop = 1;
        int visLeft = FanHome.offsetX(root, host, true);
        int visRight = visLeft + host.getWidth();
        int left = FanHome.offsetX(root, last, true);
        int right = left + last.getWidth();
        assertTrue(who + " last app left=" + left + " visLeft=" + visLeft
                        + " right=" + right + " visRight=" + visRight
                        + " scroll=" + ((HorizontalScrollView) hsv).getScrollX()
                        + " log=" + FanHome.lastAlignLog,
                left >= visLeft - slop && right <= visRight + slop);
        assertEquals(last, root.findFocus());
        TextView lab = last.findViewById(R.id.alfieDockLabel);
        assertEquals("Apps", lab != null ? String.valueOf(lab.getText()) : "");
    }

    /** Living room photo: Netflix, YouTube, Disney+, HBO Max, Prime Video. */
    private static List<String> livingPins() {
        List<String> out = new ArrayList<>();
        out.add("com.netflix.ninja");
        out.add("com.google.android.youtube.tv");
        out.add("com.disney.disneyplus");
        out.add("com.wbd.stream");
        out.add("com.amazon.amazonvideo.livingroom");
        return out;
    }

    /** Four Watch Next cards Fan sees on every TV. */
    private static List<WatchNext.Item> livingWatchNext() {
        List<WatchNext.Item> out = new ArrayList<>();
        out.add(cw("Lanterns", "S1 E1"));
        out.add(cw("Jurassic Park", "1h 58m"));
        out.add(cw("Adventure Time", "S1 E2"));
        out.add(cw("Fool Me Once", "S1 E1"));
        return out;
    }

    /** Fan TV 16 Dec 22:58 SGT: Netflix … Prime Video, Apps last. */
    private static List<String> tvPins() {
        List<String> out = new ArrayList<>();
        out.add("com.netflix.ninja");
        out.add("com.google.android.youtube.tv");
        out.add("com.disney.disneyplus");
        out.add("com.crunchyroll.crunchyroidtv");
        out.add("com.spotify.tv.android");
        out.add("com.wbd.stream");
        out.add("com.amazon.amazonvideo.livingroom");
        out.add(AlfieHome.APPS_KEY);
        return out;
    }

    /** Six Watch Next cards with the titles on Fan's TV. */
    private static List<WatchNext.Item> tvWatchNext() {
        List<WatchNext.Item> out = new ArrayList<>();
        out.add(cw("Rascal Does Not Dream of Bunny Girl Senpai", "S1 E1"));
        out.add(cw("My Dress-Up Darling", "S2 E4"));
        out.add(cw("Frieren", "S1 E16"));
        out.add(cw("Thunderbolts*", "1h 56m"));
        out.add(cw("The Fantastic Four", "1h 48m"));
        out.add(cw("The Martian", "2h 24m"));
        return out;
    }

    private static WatchNext.Item cw(String title, String episode) {
        return new WatchNext.Item(title, episode, "https://cdn/poster.jpg", null, null,
                "com.netflix.ninja", 1_200_000, 2_400_000, false,
                WatchNext.TYPE_CONTINUE, WatchNext.SRC_WATCH_NEXT);
    }

    private static void writeWeather() {
        android.content.Context ctx = org.robolectric.RuntimeEnvironment.getApplication();
        ctx.getSharedPreferences(Weather.PREFS, 0).edit()
                .putString(Weather.KEY_JSON, WX)
                .putString(Weather.KEY_AQ, "{\"current\":{\"us_aqi\":42}}")
                .putLong(Weather.KEY_AT, System.currentTimeMillis())
                .commit();
    }
}
