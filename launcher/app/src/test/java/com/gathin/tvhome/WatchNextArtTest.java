package com.gathin.tvhome;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.drawable.BitmapDrawable;
import android.widget.ImageView;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;

import java.io.ByteArrayOutputStream;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

@RunWith(org.robolectric.RobolectricTestRunner.class)
@Config(sdk = 30)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class WatchNextArtTest {

    private Context ctx;
    private byte[] png;

    @Before
    public void png() throws Exception {
        ctx = RuntimeEnvironment.getApplication();
        WatchNextArt.inline = true;
        WatchNextArt.clearCache();
        png = png(0xFFE53935, 80, 40);
        WatchNextArt.fetch = (c, u) -> png;
    }

    @After
    public void reset() {
        WatchNextArt.inline = false;
        WatchNextArt.fetch = WatchNextArt::readBytes;
        WatchNextArt.clearCache();
    }

    @Test
    public void sampleSizeDownsamplesLargeSources() {
        assertEquals(1, WatchNextArt.sampleSize(144, 90, 144, 90));
        assertEquals(1, WatchNextArt.sampleSize(100, 50, 144, 90));
        assertTrue(WatchNextArt.sampleSize(2000, 1000, 144, 90) >= 4);
        assertEquals(1, WatchNextArt.sampleSize(0, 0, 144, 90));
    }

    @Test
    public void decodeBytesUsesSampleSize() {
        byte[] big = png(0xFF1565C0, 800, 400);
        Bitmap out = WatchNextArt.decodeBytes(big, 144, 90);
        assertNotNull(out);
        assertTrue("sampled " + out.getWidth() + "x" + out.getHeight(),
                out.getWidth() <= 400 && out.getHeight() <= 200);
        assertNull(WatchNextArt.decodeBytes(null, 144, 90));
        assertNull(WatchNextArt.decodeBytes(new byte[]{1, 2, 3}, 144, 90));
    }

    @Test
    public void bindCachesAndSkipsStaleTag() {
        ImageView view = new ImageView(ctx);
        WatchNext.Item item = new WatchNext.Item("Loki", "S1",
                "https://cdn.example/poster.jpg", null, "com.disney.disneyplus", 0, 0, false);
        int[] calls = {0};
        WatchNextArt.fetch = (c, u) -> {
            calls[0]++;
            return png;
        };
        WatchNextArt.bind(view, ctx, item);
        assertEquals(1, calls[0]);
        assertTrue(WatchNextArt.lastLog, WatchNextArt.lastLog.contains("ok"));
        assertTrue(WatchNextArt.lastLog.contains("https://cdn.example/poster.jpg"));
        assertTrue(view.getDrawable() instanceof BitmapDrawable);
        WatchNextArt.bind(view, ctx, item);
        assertEquals(1, calls[0]);
        assertTrue(WatchNextArt.lastLog, WatchNextArt.lastLog.contains("cache"));

        Bitmap bmp = ((BitmapDrawable) view.getDrawable()).getBitmap();
        view.setTag("other");
        assertFalse(WatchNextArt.applyIfCurrent(view, "https://cdn.example/poster.jpg", bmp));
        view.setTag("https://cdn.example/poster.jpg");
        assertTrue(WatchNextArt.applyIfCurrent(view, "https://cdn.example/poster.jpg", bmp));
    }

    @Test
    public void bindFallsBackToThumbnailThenDarkOnFailure() {
        ImageView view = new ImageView(ctx);
        WatchNext.Item both = new WatchNext.Item("Loki", "S1",
                "https://cdn.example/poster.jpg", "https://cdn.example/thumb.jpg",
                null, "com.disney.disneyplus", 0, 0, false);
        WatchNextArt.fetch = (c, u) -> u.contains("poster") ? null : png;
        WatchNextArt.bind(view, ctx, both);
        assertTrue(WatchNextArt.lastLog, WatchNextArt.lastLog.contains("ok"));
        assertTrue(WatchNextArt.lastLog.contains("thumb.jpg"));
        assertTrue(view.getDrawable() instanceof BitmapDrawable);

        WatchNextArt.clearCache();
        WatchNextArt.fetch = (c, u) -> null;
        WatchNextArt.bind(view, ctx, both);
        assertTrue(WatchNextArt.lastLog, WatchNextArt.lastLog.contains("fail"));
        assertFalse(view.getDrawable() instanceof BitmapDrawable);

        WatchNext.Item none = new WatchNext.Item("Empty", "", null, null, "pkg", 0, 0, false);
        WatchNextArt.bind(view, ctx, none);
        assertTrue(WatchNextArt.lastLog, WatchNextArt.lastLog.contains("empty"));
    }

    private static byte[] png(int color, int w, int h) {
        Bitmap bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        bmp.eraseColor(color);
        new Canvas(bmp).drawColor(color);
        ByteArrayOutputStream os = new ByteArrayOutputStream();
        assertTrue(bmp.compress(Bitmap.CompressFormat.PNG, 100, os));
        assertTrue(Color.red(color) > 0 || Color.blue(color) > 0);
        return os.toByteArray();
    }
}
