package com.gathin.tvhome;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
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

/** 1920×1080 @ 320 dpi (960×540 dp) fan HUD renders, plus alfie rest (same HUD, city bed). */
@RunWith(org.robolectric.RobolectricTestRunner.class)
@Config(sdk = 30, qualifiers = "w960dp-h540dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
public class FanScreenshotTest {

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
    }

    @Test
    public void fanHome() throws Exception {
        writeWeather();
        Intent i = new Intent().putExtra(GlassProfile.EXTRA, GlassProfile.FAN);
        ActivityController<MainActivity> c = Robolectric.buildActivity(MainActivity.class, i);
        MainActivity a = c.create().start().resume().get();
        View root = a.findViewById(R.id.root);
        stamp(root, R.id.clock, "01:08");
        stamp(root, R.id.date, "Thu, 10 Dec 2026");
        fill(root, a);
        if (a.jarvis != null) a.jarvis.showStill();
        capture(root, "fan-home.png");
        TextClock homeClock = a.findViewById(R.id.clock);
        assertEquals(FanHome.TIME_12, String.valueOf(homeClock.getFormat12Hour()));
        assertEquals("01:08", String.valueOf(homeClock.getText()));
        View clockStack = a.findViewById(R.id.clockStack);
        assertNull(clockStack.getBackground());
        assertEquals(0, clockStack.getPaddingStart());
        assertEquals(a.findViewById(R.id.fanRail).getLeft(), clockStack.getLeft());
        assertEquals(View.GONE, a.findViewById(R.id.alfieBackdrop).getVisibility());
        assertEquals(View.VISIBLE, a.findViewById(R.id.alfieColumn).getVisibility());
        assertEquals(View.VISIBLE, a.findViewById(R.id.alfieDock).getVisibility());
        assertEquals(View.VISIBLE, a.findViewById(R.id.alfieContinue).getVisibility());
        assertEquals("Apps", String.valueOf(((TextView) a.findViewById(R.id.fanAppsTitle)).getText()));
        ViewGroup dock = (ViewGroup) a.findViewById(R.id.alfieDock);
        assertEquals(7, dock.getChildCount());
        String[] labels = {"Netflix", "YouTube", "Disney+", "HBO Max", "Prime Video", "bilibili", "Apps"};
        for (int d = 0; d < labels.length; d++) {
            TextView lab = dock.getChildAt(d).findViewById(R.id.alfieDockLabel);
            assertEquals(labels[d], String.valueOf(lab.getText()));
            assertEquals(View.VISIBLE, lab.getVisibility());
            assertTrue(labels[d] + " h=" + lab.getHeight() + " tileH="
                    + dock.getChildAt(d).getHeight(), lab.getHeight() > 0);
        }
        TextView temp = a.findViewById(R.id.wxTemp);
        assertTrue(String.valueOf(temp.getText()).contains("31"));
        TextView uv = a.findViewById(R.id.wxUvAqi);
        assertEquals("UV 6 · AQI 42", String.valueOf(uv.getText()));
        View np = a.findViewById(R.id.npBlockAlfie);
        View controls = np.findViewById(R.id.npControls);
        assertEquals(np, controls.getParent());
        assertTrue("transport under title row t=" + controls.getTop(),
                controls.getTop() > 80);
        assertEquals("Play Date", String.valueOf(((TextView) np.findViewById(R.id.npTitle)).getText()));
        assertTrue("now playing clipped off", np.getWidth() > 80 && np.getHeight() > 24);
        View weather = a.findViewById(R.id.alfieWeather);
        View npSlot = a.findViewById(R.id.alfieNowPlaying);
        android.widget.LinearLayout col = a.findViewById(R.id.alfieColumn);
        assertEquals(android.widget.LinearLayout.VERTICAL, col.getOrientation());
        assertTrue("weather clipped off", weather.getWidth() > 80 && weather.getHeight() > 24);
        assertTrue("weather overflows 960dp", weather.getRight() <= W);
        assertTrue("now playing overflows 960dp", np.getRight() <= W);
        assertEquals("stacked widgets share width", npSlot.getWidth(), weather.getWidth());
        assertTrue("weather must sit above now playing", weather.getBottom() <= npSlot.getTop());
        assertEquals("right-aligned stack", weather.getRight(), npSlot.getRight());
        int npBottom = offsetTop(root, np) + np.getHeight();
        View continueRow = a.findViewById(R.id.alfieContinue);
        int cwTop = offsetTop(root, continueRow);
        assertTrue("now playing overlaps Continue Watching npBottom=" + npBottom + " cwTop=" + cwTop,
                npBottom <= cwTop);
        ViewGroup rail = a.findViewById(R.id.fanRail);
        assertEquals(6, rail.getChildCount());
        assertEquals(View.VISIBLE, a.findViewById(R.id.fanRailWifi).getVisibility());
        assertEquals(View.VISIBLE, a.findViewById(R.id.fanRailInputs).getVisibility());
        View content = a.findViewById(R.id.homeContent);
        float dp = a.getResources().getDisplayMetrics().density;
        assertEquals(Math.round(FanHome.CONTENT_BOTTOM_DP * dp), content.getPaddingBottom());
        assertEquals(View.GONE, a.findViewById(R.id.sky).getVisibility());
        assertEquals(View.GONE, a.findViewById(R.id.widgetRow).getVisibility());
        assertEquals(View.VISIBLE, a.findViewById(R.id.fanRail).getVisibility());
        View dockHost = FanHome.clipHost(a.findViewById(R.id.alfieDockScroll));
        assertTrue(continueRow.getTop() <= dockHost.getTop());
        c.destroy();
    }

    @Test
    public void fanNowPlayingFocus() throws Exception {
        writeWeather();
        Intent i = new Intent().putExtra(GlassProfile.EXTRA, GlassProfile.FAN);
        ActivityController<MainActivity> c = Robolectric.buildActivity(MainActivity.class, i);
        MainActivity a = c.create().start().resume().get();
        View root = a.findViewById(R.id.root);
        stamp(root, R.id.clock, "14:45");
        stamp(root, R.id.date, "Thu, 10 Dec 2026");
        fill(root, a);
        if (a.jarvis != null) a.jarvis.showStill();
        View np = a.findViewById(R.id.npBlockAlfie);
        assertTrue(np.requestFocus());
        capture(root, "fan-np-focus.png");
        assertTrue(np.isFocused());
        c.destroy();
    }

    @Test
    public void fanRailFocus() throws Exception {
        writeWeather();
        Intent i = new Intent().putExtra(GlassProfile.EXTRA, GlassProfile.FAN);
        ActivityController<MainActivity> c = Robolectric.buildActivity(MainActivity.class, i);
        MainActivity a = c.create().start().resume().get();
        View root = a.findViewById(R.id.root);
        stamp(root, R.id.clock, "14:45");
        stamp(root, R.id.date, "Thu, 10 Dec 2026");
        fill(root, a);
        if (a.jarvis != null) a.jarvis.showStill();
        View home = a.findViewById(R.id.fanRailHome);
        assertTrue(home.requestFocus());
        FanHome.topButtonFocus(home, true);
        capture(root, "fan-rail-focus.png");
        assertTrue(home.isFocused());
        View caption = a.findViewById(R.id.topButtonCaption);
        assertNotNull(caption);
        assertEquals(View.GONE, caption.getVisibility());
        assertEquals(Math.round(FanHome.RAIL_BUTTON_DP * a.getResources().getDisplayMetrics().density),
                home.getLayoutParams().width);
        c.destroy();
    }

    @Test
    public void fanRailInputsFocus() throws Exception {
        writeWeather();
        Intent i = new Intent().putExtra(GlassProfile.EXTRA, GlassProfile.FAN);
        ActivityController<MainActivity> c = Robolectric.buildActivity(MainActivity.class, i);
        MainActivity a = c.create().start().resume().get();
        View root = a.findViewById(R.id.root);
        stamp(root, R.id.clock, "14:45");
        stamp(root, R.id.date, "Thu, 10 Dec 2026");
        fill(root, a);
        if (a.jarvis != null) a.jarvis.showStill();
        View inputs = a.findViewById(R.id.fanRailInputs);
        assertTrue(inputs.requestFocus());
        FanHome.topButtonFocus(inputs, true);
        capture(root, "fan-rail-inputs.png");
        assertTrue(inputs.isFocused());
        ViewGroup rail = a.findViewById(R.id.fanRail);
        assertEquals(6, rail.getChildCount());
        assertEquals(R.id.fanRailInputs, rail.getChildAt(1).getId());
        assertEquals(R.id.btnSettings, rail.getChildAt(5).getId());
        View caption = a.findViewById(R.id.topButtonCaption);
        assertNotNull(caption);
        assertEquals(View.GONE, caption.getVisibility());
        assertEquals(Math.round(FanHome.RAIL_BUTTON_DP * a.getResources().getDisplayMetrics().density),
                inputs.getLayoutParams().width);
        c.destroy();
    }

    @Test
    public void fanControlCenter() throws Exception {
        writeWeather();
        Intent i = new Intent().putExtra(GlassProfile.EXTRA, GlassProfile.FAN);
        ActivityController<MainActivity> c = Robolectric.buildActivity(MainActivity.class, i);
        MainActivity a = c.create().start().resume().get();
        View root = a.findViewById(R.id.root);
        stamp(root, R.id.clock, "01:08");
        stamp(root, R.id.date, "Thu, 10 Dec 2026");
        fill(root, a);
        if (a.jarvis != null) a.jarvis.showStill();
        layout(root);
        View np = root.findViewById(R.id.npBlockAlfie);
        int npLeft = offsetIn(root, np);

        ActivityController<ControlCenterActivity> cc =
                Robolectric.buildActivity(ControlCenterActivity.class);
        ControlCenterActivity panel = cc.create().start().resume().get();
        shadowOf(panel.getMainLooper()).idle();
        View cluster = panel.findViewById(R.id.panel);
        View scrim = panel.findViewById(R.id.scrim);
        cluster.setAlpha(1f);
        cluster.setScaleX(1f);
        cluster.setScaleY(1f);
        cluster.setTranslationX(0f);
        cluster.setTranslationY(0f);
        scrim.setAlpha(1f);
        View wifi = panel.findViewById(R.id.tileWifi);
        if (wifi != null) wifi.requestFocus();
        View ccRoot = (View) scrim.getParent();
        ccRoot.measure(View.MeasureSpec.makeMeasureSpec(W, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(H, View.MeasureSpec.EXACTLY));
        ccRoot.layout(0, 0, W, H);
        shadowOf(panel.getMainLooper()).idle();
        ccRoot.measure(View.MeasureSpec.makeMeasureSpec(W, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(H, View.MeasureSpec.EXACTLY));
        ccRoot.layout(0, 0, W, H);
        FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) cluster.getLayoutParams();
        assertEquals(Gravity.START | Gravity.CENTER_VERTICAL, lp.gravity);
        assertTrue("cluster should sit beside the rail", lp.getMarginStart() > 0);
        assertTrue("cluster laid out", cluster.getWidth() > 0 && cluster.getHeight() > 0);
        assertTrue("cluster is on the left half, not covering top-right Now Playing",
                cluster.getRight() < W / 2 && cluster.getRight() < npLeft);
        assertNotNull("60% black plate behind Control Center", cluster.getBackground());
        FanHome.revealHud(root, false);
        assertEquals(1f, FanHome.hudAlpha(root), 0.01f);
        View ccNp = panel.findViewById(R.id.nowPlaying);
        View ccClock = panel.findViewById(R.id.tileScreensaver);
        View ccAircon = panel.findViewById(R.id.tileAircon);
        View ccWifi = panel.findViewById(R.id.tileWifi);
        View ccAudio = panel.findViewById(R.id.tileAudio);
        View ccWallpaper = panel.findViewById(R.id.tileWallpaper);
        assertEquals("col1 left", offsetIn(cluster, ccNp), offsetIn(cluster, ccClock));
        assertEquals("col1 left aircon", offsetIn(cluster, ccNp), offsetIn(cluster, ccAircon));
        assertEquals("col1 width clock", ccNp.getWidth(), ccClock.getWidth());
        assertEquals("col1 width aircon", ccNp.getWidth(), ccAircon.getWidth());
        assertEquals("col2 left", offsetIn(cluster, ccWifi), offsetIn(cluster, ccAudio));
        assertEquals("col2 left wallpaper", offsetIn(cluster, ccWifi), offsetIn(cluster, ccWallpaper));
        assertEquals("col2 width audio", ccWifi.getWidth(), ccAudio.getWidth());
        assertEquals("col2 width wallpaper", ccWifi.getWidth(), ccWallpaper.getWidth());
        int plateRight = cluster.getWidth() - cluster.getPaddingEnd();
        int plateLeft = cluster.getPaddingStart();
        assertTrue("pills start inside plate", offsetIn(cluster, ccNp) >= plateLeft);
        assertTrue("col2 stays inside plate",
                offsetIn(cluster, ccWifi) + ccWifi.getWidth() <= plateRight);
        assertTrue("aircon stays inside plate",
                offsetIn(cluster, ccAircon) + ccAircon.getWidth() <= plateRight);

        Bitmap bmp = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bmp);
        root.draw(canvas);
        ccRoot.draw(canvas);
        java.io.File dir = new java.io.File("/opt/cursor/artifacts");
        if (!dir.isDirectory() && !dir.mkdirs()) {
            dir = new java.io.File("build/reports/alfie");
            dir.mkdirs();
        }
        java.io.File out = new java.io.File(dir, "fan-control-center.png");
        java.io.FileOutputStream os = new java.io.FileOutputStream(out);
        bmp.compress(Bitmap.CompressFormat.PNG, 100, os);
        os.close();
        assertTrue("fan-control-center.png empty", out.length() > 0);
        cc.destroy();
        c.destroy();
    }

    @Test
    public void fanClock() throws Exception {
        writeWeather();
        Activity seed = Robolectric.buildActivity(Activity.class).create().get();
        GlassProfile.set(seed, GlassProfile.FAN);
        ActivityController<ClockActivity> c = Robolectric.buildActivity(ClockActivity.class);
        ClockActivity a = c.create().get();
        View root = a.findViewById(android.R.id.content);
        View content = a.findViewById(R.id.dreamContent);
        if (content != null) {
            content.animate().cancel();
            content.setAlpha(1f);
        }
        ClockScene scene = a.scene();
        Weather.Snapshot snap = Weather.parse(WX, System.currentTimeMillis()).withAqi(42);
        scene.bindWeather(snap);
        scene.bindNowPlaying("Play Date", "Melanie Martinez", art(), 138_000, 239_000);
        stamp(root, R.id.dreamClockHour, "01");
        stamp(root, R.id.dreamClockMinute, "08");
        stamp(root, R.id.dreamDate, "SUN, 13 DEC 2026");
        TextClock hour = a.findViewById(R.id.dreamClockHour);
        TextClock minute = a.findViewById(R.id.dreamClockMinute);
        assertEquals(FanHome.HOUR_12, String.valueOf(hour.getFormat12Hour()));
        assertEquals(FanHome.HOUR_24, String.valueOf(hour.getFormat24Hour()));
        assertEquals("01", String.valueOf(hour.getText()));
        assertEquals("08", String.valueOf(minute.getText()));
        shadowOf(a.getMainLooper()).idle();
        root.measure(View.MeasureSpec.makeMeasureSpec(W, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(H, View.MeasureSpec.EXACTLY));
        root.layout(0, 0, W, H);
        scene.placeAlfieClock();
        capture(root, "fan-clock.png");
        c.destroy();
    }

    @Test
    public void alfieHomeRestUsesFanHudAndCityClips() throws Exception {
        writeWeather();
        Intent i = new Intent().putExtra(GlassProfile.EXTRA, GlassProfile.ALFIE);
        ActivityController<MainActivity> c = Robolectric.buildActivity(MainActivity.class, i);
        MainActivity a = c.create().start().resume().get();
        View root = a.findViewById(R.id.root);
        stamp(root, R.id.clock, "01:08");
        stamp(root, R.id.date, "Thu, 10 Dec 2026");
        fill(root, a);
        if (a.jarvis != null) a.jarvis.showStill();
        capture(root, "alfie-home.png");
        assertTrue(GlassProfile.isAlfie(a));
        assertFalse(GlassProfile.isFan(a));
        assertFalse(GlassProfile.isLiving(a));
        assertTrue(GlassProfile.fanHud(a));
        assertNotNull(a.jarvis);
        assertEquals(0, a.jarvis.assets.still);
        assertEquals(R.raw.city_startup_tv, a.jarvis.assets.startup);
        assertEquals(R.raw.city_bg_loop_tv, a.jarvis.assets.loop);
        assertTrue(a.jarvis.assets.cutToLoop);
        assertEquals(1f, a.jarvis.assets.cropScale, 0.001f);
        assertEquals(View.GONE, a.findViewById(R.id.alfieBackdrop).getVisibility());
        assertEquals(View.VISIBLE, a.findViewById(R.id.fanRail).getVisibility());
        assertEquals(View.VISIBLE, a.findViewById(R.id.alfieColumn).getVisibility());
        assertEquals(View.VISIBLE, a.findViewById(R.id.alfieDock).getVisibility());
        assertEquals(View.VISIBLE, a.findViewById(R.id.alfieContinue).getVisibility());
        TextClock clock = a.findViewById(R.id.clock);
        assertEquals(FanHome.TIME_12, String.valueOf(clock.getFormat12Hour()));
        assertEquals(FanHome.CLOCK_SP * a.getResources().getDisplayMetrics().scaledDensity,
                clock.getTextSize(), 1.5f);
        c.destroy();
    }

    private static void fill(View root, Activity a) {
        AlfieHome.bindWeather(root.findViewById(R.id.alfieWeather), a,
                Weather.parse(WX, System.currentTimeMillis()).withAqi(42));
        View np = root.findViewById(R.id.npBlockAlfie);
        AlfieHome.bindNowPlaying(np, "Play Date", "Melanie Martinez", art(), 138_000, 239_000);
        FanHome.tintSeeker(np);
        AlfieHome.bindDock((ViewGroup) root.findViewById(R.id.alfieDock), a, false);
        AlfieHome.bindContinue((ViewGroup) root.findViewById(R.id.alfieContinue), a, watchNextItems());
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
        return new WatchNext.Item(title, episode, posterFile(title, color), null,
                "com.gathin.tvhome", pos, dur, false);
    }

    private static String posterFile(String name, int color) {
        try {
            Bitmap bmp = Bitmap.createBitmap(320, 180, Bitmap.Config.ARGB_8888);
            bmp.eraseColor(color);
            File f = new File(System.getProperty("java.io.tmpdir"),
                    "fan-cw-" + name.replace(' ', '_') + ".png");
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

    private static int offsetIn(View root, View child) {
        int x = 0;
        View cur = child;
        for (int i = 0; i < 12 && cur != null && cur != root; i++) {
            x += cur.getLeft();
            if (!(cur.getParent() instanceof View)) break;
            cur = (View) cur.getParent();
        }
        return x;
    }

    private static int offsetTop(View root, View child) {
        int y = 0;
        View cur = child;
        for (int i = 0; i < 12 && cur != null && cur != root; i++) {
            y += cur.getTop();
            if (!(cur.getParent() instanceof View)) break;
            cur = (View) cur.getParent();
        }
        return y;
    }

    private static void layout(View root) {
        shadowOf(root.getContext().getMainLooper()).idle();
        root.measure(View.MeasureSpec.makeMeasureSpec(W, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(H, View.MeasureSpec.EXACTLY));
        root.layout(0, 0, W, H);
        FanHome.alignHudAppsToContinue(root);
        shadowOf(root.getContext().getMainLooper()).idle();
        root.measure(View.MeasureSpec.makeMeasureSpec(W, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(H, View.MeasureSpec.EXACTLY));
        root.layout(0, 0, W, H);
        FanHome.alignHudAppsToContinue(root);
    }

    private static void capture(View root, String name) throws Exception {
        FanHome.revealHud(root, false);
        View content = root.findViewById(R.id.homeContent);
        if (content != null) {
            assertEquals(name + " HUD must be fully visible", 1f, content.getAlpha(), 0.01f);
        }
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
        assertTrue(name + " flat " + Integer.toHexString(first), varied || Color.alpha(first) > 0);
        if ("fan-home.png".equals(name)) assertJarvisCoreVisible(bmp);
    }

    /**
     * Open upper-center (≈280..590 dp × 40..240 dp at 320 dpi) must show cyan Arc Reactor
     * pixels from {@code jarvis_bg_clean}, not a solid dark slate/black cover.
     */
    private static void assertJarvisCoreVisible(Bitmap bmp) {
        int density = 2;
        int x0 = 280 * density;
        int x1 = 590 * density;
        int y0 = 40 * density;
        int y1 = 240 * density;
        int cyan = 0;
        int samples = 0;
        for (int y = y0; y < y1; y += 8) {
            for (int x = x0; x < x1; x += 8) {
                int p = bmp.getPixel(x, y);
                samples++;
                int r = Color.red(p);
                int g = Color.green(p);
                int b = Color.blue(p);
                if (b > 70 && g > 40 && b >= r && (g + b) > r + 50) cyan++;
            }
        }
        assertTrue("no Jarvis cyan in open upper-center (" + cyan + "/" + samples + ")",
                cyan >= 8);
    }
}
