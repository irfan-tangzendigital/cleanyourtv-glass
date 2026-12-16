package com.gathin.tvhome;

import android.app.Activity;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.widget.ImageView;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/**
 * Unmapped glyphs: alpha mask → white SRC_IN silhouette; opaque square with a
 * contrasting logo → luminance mask; flat square → letter tile.
 */
@RunWith(org.robolectric.RobolectricTestRunner.class)
@Config(sdk = 30)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class AlfieSilhouetteTest {

    private Activity ctx;

    @Before
    public void setUp() {
        ctx = Robolectric.buildActivity(Activity.class).create().get();
        AlfieSilhouette.inline = true;
        AlfieSilhouette.clearCache();
    }

    @After
    public void tearDown() {
        AlfieSilhouette.inline = false;
        AlfieSilhouette.clearCache();
    }

    @Test
    public void alphaIconBecomesWhiteSilhouette() {
        Bitmap src = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888);
        src.eraseColor(Color.TRANSPARENT);
        Canvas c = new Canvas(src);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(0xFFCC3344);
        c.drawCircle(32, 32, 18, p);
        assertTrue(AlfieSilhouette.hasUsableAlpha(pixels(src)));
        Bitmap sil = AlfieSilhouette.from(src, 32);
        assertNotNull("alpha icon must yield a silhouette", sil);
        assertWhiteOnClear(sil);
        assertTrue("mapped size " + sil.getWidth(), sil.getWidth() == 32 && sil.getHeight() == 32);
    }

    @Test
    public void opaqueSquareWithLogoBecomesSilhouette() {
        Bitmap src = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888);
        src.eraseColor(0xFF1565C0);
        Canvas c = new Canvas(src);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(Color.WHITE);
        c.drawRect(22, 8, 42, 56, p);
        c.drawRect(8, 22, 56, 42, p);
        int[] px = pixels(src);
        assertTrue("fully opaque adaptive-style square", !AlfieSilhouette.hasUsableAlpha(px));
        Bitmap sil = AlfieSilhouette.from(src, 32);
        assertNotNull("luminance mask must pull the plus out of the blue square", sil);
        assertWhiteOnClear(sil);
    }

    @Test
    public void flatSquareFallsBackToLetter() {
        Bitmap src = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888);
        src.eraseColor(0xFFE53935);
        assertNull("flat square has no logo to mask", AlfieSilhouette.from(src, 32));
        String pkg = "tv.glass.sil.flat";
        Drawable letter = AlfieIcons.letterMark(ctx, "Flatcast");
        assertNotNull(letter);
        Drawable glyph = AlfieIcons.glyph(ctx, pkg);
        assertNotNull("letter tile when silhouette misses", glyph);
        assertTrue(glyph instanceof BitmapDrawable);
        ImageView icon = new ImageView(ctx);
        AlfieIcons.bindGlyph(icon, ctx, pkg);
        assertNotNull(icon.getDrawable());
        assertTrue(AlfieSilhouette.missed(pkg) || AlfieSilhouette.cached(pkg) == null);
    }

    private static int[] pixels(Bitmap bmp) {
        int[] px = new int[bmp.getWidth() * bmp.getHeight()];
        bmp.getPixels(px, 0, bmp.getWidth(), 0, 0, bmp.getWidth(), bmp.getHeight());
        return px;
    }

    private static void assertWhiteOnClear(Bitmap sil) {
        int white = 0;
        int ink = 0;
        int n = sil.getWidth() * sil.getHeight();
        int[] px = pixels(sil);
        for (int p : px) {
            int a = (p >>> 24) & 0xff;
            if (a < 8) continue;
            ink++;
            int r = (p >> 16) & 0xff;
            int g = (p >> 8) & 0xff;
            int b = p & 0xff;
            if (r > 200 && g > 200 && b > 200) white++;
        }
        assertTrue("silhouette must not fill the tile " + ink + "/" + n, ink > n * 0.03f && ink < n * 0.85f);
        assertEquals("tinted white, not the source colour", ink, white);
    }
}
