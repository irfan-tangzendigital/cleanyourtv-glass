package com.gathin.tvhome;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.os.Looper;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.TextView;

import org.junit.After;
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
 * Render of the Home now-playing strip with the seek bar in scrub mode (enlarged accent thumb).
 */
@RunWith(org.robolectric.RobolectricTestRunner.class)
@Config(sdk = 30, qualifiers = "w1920dp-h1080dp-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
public class NowPlayingScrubScreenshotTest {

    private static final int ACCENT = 0xFF0A84FF;
    private static final int SCREEN_W = 1920;

    private ActivityController<MainActivity> controller;

    @After
    public void tearDown() {
        if (controller != null) {
            try {
                controller.pause().stop().destroy();
            } catch (RuntimeException ignored) {
            }
        }
    }

    @Test
    public void scrubModeScreenshot() throws Exception {
        controller = Robolectric.buildActivity(MainActivity.class);
        MainActivity activity = controller.setup().get();
        shadowOf(Looper.getMainLooper()).idle();
        int pageH = activity.getResources().getDimensionPixelSize(R.dimen.strip_page_height);
        FrameLayout host = new FrameLayout(activity);
        host.setBackgroundColor(0xFF121214);
        View page = LayoutInflater.from(activity).inflate(R.layout.now_playing, host, false);
        page.setVisibility(View.VISIBLE);
        host.addView(page, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, pageH));
        TextView title = page.findViewById(R.id.npTitle);
        TextView artist = page.findViewById(R.id.npArtist);
        TextView elapsed = page.findViewById(R.id.npElapsed);
        TextView remaining = page.findViewById(R.id.npRemaining);
        title.setText("Midnight City");
        artist.setText("M83");
        elapsed.setText("1:24");
        remaining.setText("3:18");
        page.findViewById(R.id.npListen).setVisibility(View.GONE);
        page.findViewById(R.id.npOpen).setVisibility(View.GONE);
        GlassCurrentView ribbon = page.findViewById(R.id.npRibbon);
        ribbon.setAccent(ACCENT);
        ribbon.setProgress(0.42f);
        ribbon.setFocusable(true);
        layout(host, SCREEN_W, pageH);
        ribbon.requestFocus();
        ribbon.setScrub(true);
        shadowOf(Looper.getMainLooper()).idle();

        capture(host, SCREEN_W, pageH, "now-playing-scrub.png");

        NowPlayingBar.Layout bar = NowPlayingBar.layout(ribbon.getWidth(), ribbon.getHeight(),
                activity.getResources().getDisplayMetrics().density, 0.42f);
        int thumbX = Math.round(bar.playedRight);
        int thumbY = Math.round((bar.top + bar.bottom) / 2f);
        Bitmap close = Bitmap.createBitmap(ribbon.getWidth(), ribbon.getHeight(), Bitmap.Config.ARGB_8888);
        ribbon.draw(new Canvas(close));
        int pixel = close.getPixel(Math.min(ribbon.getWidth() - 1, Math.max(0, thumbX)),
                Math.min(ribbon.getHeight() - 1, Math.max(0, thumbY)));
        assertTrue("scrub thumb must use the accent colour, not white",
                Color.blue(pixel) > Color.red(pixel) && Color.blue(pixel) > 80);
        assertTrue(ribbon.isScrub());
        assertEquals(pageH, host.getMeasuredHeight());
    }

    private static void layout(View root, int w, int h) {
        root.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY));
        root.layout(0, 0, w, h);
    }

    private static void capture(View root, int w, int h, String name) throws Exception {
        root.setLayerType(View.LAYER_TYPE_SOFTWARE, null);
        layout(root, w, h);
        Bitmap bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bmp);
        root.draw(canvas);
        File dir = new File("/opt/cursor/artifacts");
        if (!dir.isDirectory() && !dir.mkdirs()) {
            dir = new File("build/reports/now-playing");
            dir.mkdirs();
        }
        File out = new File(dir, name);
        FileOutputStream os = new FileOutputStream(out);
        bmp.compress(Bitmap.CompressFormat.PNG, 100, os);
        os.close();
        assertTrue(out.length() > 0);
        boolean varied = false;
        int first = bmp.getPixel(0, 0);
        for (int y = 0; y < h && !varied; y += 6) {
            for (int x = 0; x < w; x += 6) {
                if (bmp.getPixel(x, y) != first) {
                    varied = true;
                    break;
                }
            }
        }
        assertTrue("blank screenshot " + name, varied);
    }
}
