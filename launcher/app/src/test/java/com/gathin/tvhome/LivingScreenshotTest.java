package com.gathin.tvhome;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.util.DisplayMetrics;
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
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

/** Living home at 960×540 dp (PRISM+) and 1280×720 dp (Xiaomi 240 dpi). */
@RunWith(org.robolectric.RobolectricTestRunner.class)
@Config(sdk = 30)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
public class LivingScreenshotTest {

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
    public void setUp() {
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
    public void tearDown() {
        Activity seed = Robolectric.buildActivity(Activity.class).create().get();
        GlassProfile.set(seed, GlassProfile.DEFAULT);
        seed.getSharedPreferences(Weather.PREFS, 0).edit().clear().commit();
        WatchNextArt.inline = false;
        WatchNextArt.fetch = WatchNextArt::readBytes;
        WatchNextArt.clearCache();
        JarvisBackdrop.processCold = true;
        JarvisBackdrop.skipCodec = false;
        FanHome.launching = false;
        FanHome.resetLaunchPulse(null);
    }

    @Test
    @Config(qualifiers = "w960dp-h540dp-xhdpi")
    public void livingHome960() throws Exception {
        captureLivingHome("living-home.png", true);
    }

    @Test
    @Config(qualifiers = "w960dp-h540dp-xhdpi")
    public void livingHome960ContinueHidden() throws Exception {
        captureLivingHome("living-home-empty.png", false);
    }

    @Test
    @Config(qualifiers = "w960dp-h540dp-xhdpi")
    public void livingClock960() throws Exception {
        captureLivingClock("living-clock.png");
    }

    @Test
    @Config(qualifiers = "w1280dp-h720dp-hdpi")
    public void livingHome1280() throws Exception {
        captureLivingHome("living-home-720.png", true);
    }

    private static void captureLivingHome(String name, boolean continueRow) throws Exception {
        writeWeather();
        Intent i = new Intent().putExtra(GlassProfile.EXTRA, GlassProfile.LIVING);
        ActivityController<MainActivity> c = Robolectric.buildActivity(MainActivity.class, i);
        MainActivity a = c.create().start().resume().get();
        View root = a.findViewById(R.id.root);
        stamp(root, R.id.clock, "01:08");
        stamp(root, R.id.date, "Thu, 10 Dec 2026");
        fill(root, a, continueRow);
        if (a.jarvis != null) {
            a.jarvis.showStill();
            a.jarvis.applyLivingCrop();
        }
        assertTrue(GlassProfile.isLiving(a));
        assertFalse(GlassProfile.isFan(a));
        assertNotNull(a.jarvis);
        assertEquals(R.drawable.cats_bg_clean, a.jarvis.assets.still);
        assertEquals(R.raw.cats_bg_loop_tv, a.jarvis.assets.loop);
        ViewGroup rail = a.findViewById(R.id.fanRail);
        assertEquals(6, rail.getChildCount());
        assertEquals(R.id.fanRailHome, rail.getChildAt(0).getId());
        assertEquals(R.id.fanRailInputs, rail.getChildAt(1).getId());
        assertEquals(R.id.btnSettings, rail.getChildAt(5).getId());
        capture(root, name);
        c.destroy();
    }

    private static void fill(View root, Activity a, boolean continueRow) {
        AlfieHome.bindWeather(root.findViewById(R.id.alfieWeather), a,
                Weather.parse(WX, System.currentTimeMillis()).withAqi(42));
        View np = root.findViewById(R.id.npBlockAlfie);
        AlfieHome.bindNowPlaying(np, "Play Date", "Melanie Martinez", art(), 138_000, 239_000);
        FanHome.tintSeeker(np);
        AlfieHome.bindDock((ViewGroup) root.findViewById(R.id.alfieDock), a, false);
        ViewGroup dock = root.findViewById(R.id.alfieDock);
        assertTrue("living dock must cap at " + FanHome.LIVING_DOCK_MAX,
                dock.getChildCount() <= FanHome.LIVING_DOCK_MAX);
        ViewGroup cw = (ViewGroup) root.findViewById(R.id.alfieContinue);
        if (continueRow) AlfieHome.bindContinue(cw, a, watchNextItems());
        else AlfieHome.bindContinue(cw, a, new ArrayList<>());
        FanHome.clipLivingRows(root, a.getResources().getDisplayMetrics().density);
    }

    private static void captureLivingClock(String name) throws Exception {
        writeWeather();
        android.content.Context seed = org.robolectric.RuntimeEnvironment.getApplication();
        GlassProfile.set(seed, GlassProfile.LIVING);
        ActivityController<ClockActivity> c = Robolectric.buildActivity(ClockActivity.class);
        ClockActivity a = c.create().start().resume().get();
        View root = a.findViewById(android.R.id.content);
        View content = a.findViewById(R.id.dreamContent);
        if (content != null) {
            content.animate().cancel();
            content.setAlpha(1f);
        }
        ClockScene scene = a.scene();
        assertNotNull(scene);
        Weather.Snapshot snap = Weather.parse(WX, System.currentTimeMillis()).withAqi(42);
        scene.bindWeather(snap);
        stamp(root, R.id.dreamClock, "19:32");
        stamp(root, R.id.dreamDate, "Thu, 10 Dec 2026");
        if (scene.jarvis() != null) {
            scene.jarvis().showStill();
            scene.jarvis().applyLivingCrop();
        }
        assertNotNull(root.findViewById(R.id.dreamLiving));
        assertNull(root.findViewById(R.id.dreamAlfie));
        assertEquals(View.GONE, root.findViewById(R.id.dreamHours).getVisibility());
        DisplayMetrics dm = root.getResources().getDisplayMetrics();
        layout(root, dm.widthPixels, dm.heightPixels);
        scene.bindNowPlaying("Play Date", "Melanie Martinez", art(), 138_000, 239_000);
        captureClock(root, name);
        c.destroy();
        GlassProfile.set(seed, GlassProfile.DEFAULT);
    }

    private static void captureClock(View root, String name) throws Exception {
        DisplayMetrics dm = root.getResources().getDisplayMetrics();
        int w = dm.widthPixels;
        int h = dm.heightPixels;
        View content = root.findViewById(R.id.dreamContent);
        if (content != null) {
            content.animate().cancel();
            content.setAlpha(1f);
        }
        root.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY));
        root.layout(0, 0, w, h);
        root.setLayerType(View.LAYER_TYPE_SOFTWARE, null);
        Bitmap bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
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

    private static List<WatchNext.Item> watchNextItems() {
        List<WatchNext.Item> out = new ArrayList<>();
        out.add(item("Stranger Things", "S4 E3 · Chapter Three", 0xFF7C4DFF, 1_800_000, 3_600_000));
        out.add(item("Wednesday", "S1 E4 · Woe What a Night", 0xFF90A4AE, 900_000, 2_400_000));
        out.add(item("The Bear", "S2 E1 · Beef", 0xFF039BE5, 1_200_000, 2_000_000));
        out.add(item("Bluey", "S3 E12 · Relax", 0xFFFFB300, 240_000, 420_000));
        out.add(item("Arcane", "S1 E3 · Some Mysteries", 0xFF546E7A, 1_500_000, 2_400_000));
        return out;
    }

    private static WatchNext.Item item(String title, String episode, int color, long pos, long dur) {
        return new WatchNext.Item(title, episode, posterFile(title, color), null, null,
                "com.netflix.ninja", pos, dur, false, WatchNext.TYPE_CONTINUE, WatchNext.SRC_WATCH_NEXT);
    }

    private static String posterFile(String name, int color) {
        try {
            Bitmap bmp = Bitmap.createBitmap(320, 180, Bitmap.Config.ARGB_8888);
            bmp.eraseColor(color);
            File f = new File(System.getProperty("java.io.tmpdir"),
                    "living-cw-" + name.replace(' ', '_') + ".png");
            FileOutputStream os = new FileOutputStream(f);
            bmp.compress(Bitmap.CompressFormat.PNG, 100, os);
            os.close();
            return f.toURI().toString();
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    private static Bitmap art() {
        Bitmap bmp = Bitmap.createBitmap(72, 72, Bitmap.Config.ARGB_8888);
        bmp.eraseColor(0xFFE8A0C8);
        return bmp;
    }

    private static void writeWeather() {
        android.content.Context ctx = org.robolectric.RuntimeEnvironment.getApplication();
        ctx.getSharedPreferences(Weather.PREFS, 0).edit()
                .putString(Weather.KEY_JSON, WX)
                .putString(Weather.KEY_AQ, "{\"current\":{\"us_aqi\":42}}")
                .putLong(Weather.KEY_AT, System.currentTimeMillis())
                .commit();
    }

    private static void stamp(View root, int id, String text) {
        View v = root.findViewById(id);
        if (v instanceof TextClock) ((TextClock) v).setText(text);
        else if (v instanceof TextView) ((TextView) v).setText(text);
    }

    private static void layout(View root, int w, int h) {
        shadowOf(root.getContext().getMainLooper()).idle();
        root.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY));
        root.layout(0, 0, w, h);
        shadowOf(root.getContext().getMainLooper()).idle();
        root.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY));
        root.layout(0, 0, w, h);
    }

    private static void capture(View root, String name) throws Exception {
        DisplayMetrics dm = root.getResources().getDisplayMetrics();
        int w = dm.widthPixels;
        int h = dm.heightPixels;
        FanHome.revealHud(root, false);
        View content = root.findViewById(R.id.homeContent);
        if (content != null) {
            assertEquals(name + " HUD must be fully visible", 1f, content.getAlpha(), 0.01f);
        }
        layout(root, w, h);
        root.setLayerType(View.LAYER_TYPE_SOFTWARE, null);
        Bitmap bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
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
        for (int y = 0; y < h && !varied; y += 12) {
            for (int x = 0; x < w; x += 12) {
                if (bmp.getPixel(x, y) != first) {
                    varied = true;
                    break;
                }
            }
        }
        assertTrue(name + " flat " + Integer.toHexString(first), varied || Color.alpha(first) > 0);
    }
}
