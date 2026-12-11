package com.gathin.tvhome;

import android.app.Activity;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextClock;
import android.widget.TextView;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.annotation.LooperMode;

import java.io.File;
import java.io.FileOutputStream;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

/**
 * Clock page now-playing renders at 960×540: cover art, the music-note fallback, and a long title.
 */
@RunWith(org.robolectric.RobolectricTestRunner.class)
@Config(sdk = 30, qualifiers = "w960dp-h540dp-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
public class ClockNowPlayingScreenshotTest {

    private static final int W = 960;
    private static final int H = 540;
    private static final String WEATHER = "{"
            + "\"current\":{\"time\":\"2026-12-08T13:00\",\"interval\":900,"
            + "\"temperature_2m\":29.2,\"weather_code\":2,"
            + "\"wind_speed_10m\":12.4,\"relative_humidity_2m\":74,\"is_day\":1},"
            + "\"hourly\":{\"time\":[\"2026-12-08T13:00\"],\"temperature_2m\":[29.2],"
            + "\"weather_code\":[2],\"visibility\":[10000]},"
            + "\"daily\":{\"time\":[\"2026-12-08\"],"
            + "\"temperature_2m_max\":[31.2],\"temperature_2m_min\":[24.1]}}";
    private static final String AQ = "{\"current\":{\"time\":\"2026-12-08T13:00\",\"us_aqi\":42}}";
    private static final String PRAYER = "{\"Date\":\"2026-12-08\",\"Subuh\":\"05:33\","
            + "\"Syuruk\":\"06:56\",\"Zohor\":\"12:58\",\"Asar\":\"16:22\","
            + "\"Maghrib\":\"18:59\",\"Isyak\":\"20:14\"}";

    @Test
    public void clockPageWithArt() throws Exception {
        capture("clock-now-playing-art.png", "The Subway", "Chappell Roan", albumArt(), 100_000, 252_000);
    }

    @Test
    public void clockPageWithFallbackArt() throws Exception {
        capture("clock-now-playing-fallback.png", "The Subway", "Chappell Roan", null, 100_000, 252_000);
    }

    @Test
    public void clockPageWithLongTitle() throws Exception {
        capture("clock-now-playing-long-title.png",
                "Let Her Go (feat. Ed Sheeran) - Acoustic Version from the Royal Albert Hall",
                "Passenger, Ed Sheeran", albumArt(), 170_000, 241_000);
    }

    private static void capture(String name, String title, String artist, Bitmap art, long pos, long dur)
            throws Exception {
        ActivityController<Activity> controller = Robolectric.buildActivity(Activity.class).setup();
        Activity activity = controller.get();
        activity.setContentView(R.layout.dream_clock);
        ViewGroup content = activity.findViewById(android.R.id.content);
        View root = content.getChildCount() > 0 ? content.getChildAt(0) : content;
        ClockScene scene = new ClockScene(root);
        root.findViewById(R.id.dreamAmbient).setBackgroundColor(0xFF1B3358);
        TextClock clock = root.findViewById(R.id.dreamClock);
        clock.setText("2:07");
        TextClock shadow = root.findViewById(R.id.dreamClockShadow);
        if (shadow != null) shadow.setText("2:07");
        TextClock date = root.findViewById(R.id.dreamDate);
        date.setText("TUESDAY  8 DECEMBER  2026");
        bindCards(root);
        scene.bindNowPlaying(title, artist, art, pos, dur);
        layout(root, scene);
        shadowOf(Looper.getMainLooper()).idle();
        layout(root, scene);
        TextView remaining = root.findViewById(R.id.npRemaining);
        assertEquals(View.VISIBLE, remaining.getVisibility());
        assertTrue("duration must layout", remaining.getWidth() > 0 && remaining.getHeight() > 0);

        root.setLayerType(View.LAYER_TYPE_SOFTWARE, null);
        Bitmap bmp = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bmp);
        root.draw(canvas);
        File dir = new File("/opt/cursor/artifacts");
        if (!dir.isDirectory() && !dir.mkdirs()) {
            dir = new File("build/reports/clock-now-playing");
            dir.mkdirs();
        }
        File out = new File(dir, name);
        FileOutputStream os = new FileOutputStream(out);
        bmp.compress(Bitmap.CompressFormat.PNG, 100, os);
        os.close();
        assertTrue(out.length() > 0);
        boolean varied = false;
        int first = bmp.getPixel(0, 0);
        for (int y = 0; y < H && !varied; y += 6) {
            for (int x = 0; x < W; x += 6) {
                if (bmp.getPixel(x, y) != first) {
                    varied = true;
                    break;
                }
            }
        }
        assertTrue("blank screenshot " + name, varied);
        scene.stop();
        controller.destroy();
    }

    private static Bitmap albumArt() {
        Bitmap cover = Bitmap.createBitmap(128, 128, Bitmap.Config.ARGB_8888);
        int[] px = new int[128 * 128];
        for (int y = 0; y < 128; y++) {
            for (int x = 0; x < 128; x++) {
                int r = 40 + (x * 140) / 128;
                int g = 30 + (y * 80) / 128;
                int b = 90 + ((x + y) * 70) / 256;
                px[y * 128 + x] = Color.rgb(r, g, b);
            }
        }
        cover.setPixels(px, 0, 128, 0, 0, 128, 128);
        return cover;
    }

    private static void bindCards(View root) {
        View weather = root.findViewById(R.id.dreamWeather);
        View prayer = root.findViewById(R.id.dreamPrayer);
        Weather.Snapshot snap = Weather.parse(WEATHER, System.currentTimeMillis()).withAqi(Weather.parseAqi(AQ));
        WeatherCard.bind(weather, snap, "Singapore", false);
        Prayer.Day day = Prayer.parseRecord(PRAYER);
        Prayer.Next next = Prayer.next(day, day, 15 * 60 + 10);
        PrayerCard.bind(prayer, day, next, false, true);
        weather.setVisibility(View.VISIBLE);
        prayer.setVisibility(View.VISIBLE);
    }

    private static void layout(View root, ClockScene scene) {
        root.measure(View.MeasureSpec.makeMeasureSpec(W, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(H, View.MeasureSpec.EXACTLY));
        root.layout(0, 0, W, H);
        if (scene != null) scene.layoutNowPlaying();
        root.measure(View.MeasureSpec.makeMeasureSpec(W, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(H, View.MeasureSpec.EXACTLY));
        root.layout(0, 0, W, H);
        View content = root.findViewById(R.id.dreamContent);
        if (content != null && content.getParent() instanceof ViewGroup) {
            content.layout(content.getLeft(), content.getTop(),
                    content.getLeft() + content.getMeasuredWidth(),
                    content.getTop() + content.getMeasuredHeight());
        }
    }
}
