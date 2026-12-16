package com.gathin.tvhome;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.view.View;
import android.view.ViewGroup;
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
 * Round 18: Alfie Apps row right edge matches Continue Watching from measured
 * width. Fan is aligned only when the natural offset is over 1dp or a tile is
 * clipped; living is never aligned here.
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
    }

    @After
    public void tearDown() {
        Activity seed = Robolectric.buildActivity(Activity.class).create().get();
        GlassProfile.set(seed, GlassProfile.DEFAULT);
        JarvisBackdrop.skipCodec = false;
        FanHome.launching = false;
        WatchNextArt.inline = false;
        WatchNextArt.clearCache();
    }

    @Test
    public void fanNaturalOffsetIsReportedAndAlignedOnlyIfNeeded() throws Exception {
        MainActivity a = start(GlassProfile.FAN);
        View root = a.findViewById(R.id.root);
        fill(root, a, fewPins());
        layout(root);
        float dp = a.getResources().getDisplayMetrics().density;
        int slop = Math.max(1, Math.round(FanHome.APPS_ALIGN_DP * dp));
        int natural = FanHome.lastNaturalAppsOffsetPx;
        boolean clipped = FanHome.lastNaturalAppsClipped;
        int after = FanHome.hudAppsOffsetPx(root);
        // Report values via the assertion message; Fan 21:52 SGT: fix fan only if >1dp or clipped.
        if (Math.abs(natural) <= slop && !clipped) {
            assertTrue("fan Apps already lined up, offset=" + natural + "px clipped=" + clipped,
                    Math.abs(after) <= slop);
        } else {
            assertTrue("fan Apps offset after align=" + after + "px natural=" + natural
                            + "px clipped=" + clipped + " log=" + FanHome.lastAlignLog,
                    Math.abs(after) <= slop);
            assertTrue("fan Apps must not clip after align", !FanHome.hudAppsClipped(root));
        }
        capture(root, "fan-apps-measure.png");
        destroy(a);
    }

    @Test
    public void alfieFewPinsRightEdgesMatch() throws Exception {
        MainActivity a = start(GlassProfile.ALFIE);
        View root = a.findViewById(R.id.root);
        fill(root, a, fewPins());
        layout(root);
        float dp = a.getResources().getDisplayMetrics().density;
        int slop = Math.max(1, Math.round(FanHome.APPS_ALIGN_DP * dp));
        int offset = FanHome.hudAppsOffsetPx(root);
        assertTrue("alfie few-pin Apps vs CW offset=" + offset + "px natural="
                        + FanHome.lastNaturalAppsOffsetPx + " log=" + FanHome.lastAlignLog,
                Math.abs(offset) <= slop);
        assertTrue(!FanHome.hudAppsClipped(root));
        ViewGroup dock = root.findViewById(R.id.alfieDock);
        assertEquals(fewPins().size(), dock.getChildCount());
        capture(root, "alfie-apps-few.png");
        destroy(a);
    }

    @Test
    public void alfieManyPinsRightEdgesMatch() throws Exception {
        MainActivity a = start(GlassProfile.ALFIE);
        View root = a.findViewById(R.id.root);
        fill(root, a, manyPins());
        layout(root);
        float dp = a.getResources().getDisplayMetrics().density;
        int slop = Math.max(1, Math.round(FanHome.APPS_ALIGN_DP * dp));
        int offset = FanHome.hudAppsOffsetPx(root);
        assertTrue("alfie many-pin Apps vs CW offset=" + offset + "px natural="
                        + FanHome.lastNaturalAppsOffsetPx + " log=" + FanHome.lastAlignLog,
                Math.abs(offset) <= slop);
        assertTrue("alfie many pins must not clip", !FanHome.hudAppsClipped(root));
        ViewGroup dock = root.findViewById(R.id.alfieDock);
        assertEquals(manyPins().size(), dock.getChildCount());
        capture(root, "alfie-apps-many.png");
        destroy(a);
    }

    @Test
    public void livingDoesNotUseHudAppsAlign() {
        Intent i = new Intent().putExtra(GlassProfile.EXTRA, GlassProfile.LIVING);
        ActivityController<MainActivity> c = Robolectric.buildActivity(MainActivity.class, i);
        MainActivity a = c.create().start().resume().get();
        View root = a.findViewById(R.id.root);
        AlfieHome.bindDock((ViewGroup) root.findViewById(R.id.alfieDock), a, manyPins());
        AlfieHome.bindContinue((ViewGroup) root.findViewById(R.id.alfieContinue), a, watchNextItems());
        FanHome.compactContinue(root.findViewById(R.id.alfieContinue),
                a.getResources().getDisplayMetrics().density);
        FanHome.clipLivingRows(root, a.getResources().getDisplayMetrics().density);
        layout(root);
        ViewGroup dock = root.findViewById(R.id.alfieDock);
        View first = dock.getChildAt(0);
        int livingW = Math.round(FanHome.LIVING_DOCK_TILE_W_DP
                * a.getResources().getDisplayMetrics().density);
        assertEquals("living dock tiles stay 96dp", livingW, first.getLayoutParams().width);
        c.destroy();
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

    private static void fill(View root, Activity a, List<String> pins) {
        AlfieHome.bindWeather(root.findViewById(R.id.alfieWeather), a,
                Weather.parse(WX, System.currentTimeMillis()).withAqi(42));
        View np = root.findViewById(R.id.npBlockAlfie);
        AlfieHome.bindNowPlaying(np, "Play Date", "Melanie Martinez", null, 138_000, 239_000);
        FanHome.tintSeeker(np);
        AlfieHome.bindDock((ViewGroup) root.findViewById(R.id.alfieDock), a, pins);
        AlfieHome.bindContinue((ViewGroup) root.findViewById(R.id.alfieContinue), a, watchNextItems());
        FanHome.compactContinue((ViewGroup) root.findViewById(R.id.alfieContinue),
                a.getResources().getDisplayMetrics().density);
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

    private static List<String> fewPins() {
        List<String> out = new ArrayList<>();
        out.add("com.netflix.ninja");
        out.add("com.google.android.youtube.tv");
        out.add(AlfieHome.APPS_KEY);
        return out;
    }

    private static List<String> manyPins() {
        List<String> out = new ArrayList<>();
        out.add("com.netflix.ninja");
        out.add("com.google.android.youtube.tv");
        out.add("com.disney.disneyplus");
        out.add("com.wbd.stream");
        out.add("com.amazon.amazonvideo.livingroom");
        out.add("com.bilibili.bilithv");
        out.add("com.spotify.tv.android");
        out.add("tv.twitch.android.app");
        out.add("com.plexapp.android");
        out.add(AlfieHome.APPS_KEY);
        return out;
    }

    private static List<WatchNext.Item> watchNextItems() {
        List<WatchNext.Item> out = new ArrayList<>();
        out.add(new WatchNext.Item("Stranger Things", "S4 E3", null, null,
                "com.gathin.tvhome", 1_800_000, 3_600_000, false));
        out.add(new WatchNext.Item("Wednesday", "S1 E4", null, null,
                "com.gathin.tvhome", 900_000, 2_400_000, false));
        out.add(new WatchNext.Item("The Bear", "S2 E1", null, null,
                "com.gathin.tvhome", 1_200_000, 2_000_000, false));
        out.add(new WatchNext.Item("Bluey", "S3 E12", null, null,
                "com.gathin.tvhome", 240_000, 420_000, false));
        out.add(new WatchNext.Item("Arcane", "S1 E3", null, null,
                "com.gathin.tvhome", 1_500_000, 2_400_000, false));
        return out;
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
