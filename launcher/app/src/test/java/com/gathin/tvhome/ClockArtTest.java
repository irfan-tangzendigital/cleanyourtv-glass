package com.gathin.tvhome;

import android.app.Activity;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.os.Handler;
import android.os.Looper;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.ImageView;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.annotation.Config;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * Clock now-playing cover: metadata bitmap, else a local URI, else the music-note tile.
 */
@RunWith(org.robolectric.RobolectricTestRunner.class)
@Config(sdk = 30)
public class ClockArtTest {

    @Test
    public void bitmapWinsOverUri() {
        Bitmap cover = Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888);
        cover.eraseColor(Color.RED);
        assertEquals(ClockArt.BITMAP, ClockArt.source(cover, "content://media/external/images/1"));
        assertEquals(ClockArt.BITMAP, ClockArt.source(cover, null));
        cover.recycle();
    }

    @Test
    public void localUriWhenNoBitmap() {
        assertEquals(ClockArt.URI, ClockArt.source(null, "content://media/external/images/1"));
        assertEquals(ClockArt.URI, ClockArt.source(null, "file:///sdcard/art.jpg"));
        assertEquals(ClockArt.URI, ClockArt.source(null, "android.resource://pkg/1"));
        Bitmap recycled = Bitmap.createBitmap(2, 2, Bitmap.Config.ARGB_8888);
        recycled.recycle();
        assertEquals(ClockArt.URI, ClockArt.source(recycled, "content://media/1"));
    }

    @Test
    public void fallbackWhenNoBitmapAndNoLocalUri() {
        assertEquals(ClockArt.FALLBACK, ClockArt.source(null, null));
        assertEquals(ClockArt.FALLBACK, ClockArt.source(null, ""));
        assertEquals(ClockArt.FALLBACK, ClockArt.source(null, "https://i.scdn.co/image/ab"));
        assertEquals(ClockArt.FALLBACK, ClockArt.source(null, "http://example/art"));
        Bitmap recycled = Bitmap.createBitmap(2, 2, Bitmap.Config.ARGB_8888);
        recycled.recycle();
        assertEquals(ClockArt.FALLBACK, ClockArt.source(recycled, null));
    }

    @Test
    public void stripShowsBitmapOrNoteTileWithoutChangingSize() {
        Activity activity = Robolectric.buildActivity(Activity.class).create().get();
        View root = LayoutInflater.from(activity).inflate(R.layout.clock_now_playing, null, false);
        NowPlayingStrip strip = new NowPlayingStrip(root, new Handler(Looper.getMainLooper()));
        ImageView art = root.findViewById(R.id.npArt);
        int size = activity.getResources().getDimensionPixelSize(R.dimen.clock_np_art_size);
        assertEquals(size, art.getLayoutParams().width);
        assertEquals(size, art.getLayoutParams().height);

        strip.setArt(null);
        assertTrue(strip.artIsFallback());
        assertEquals(Integer.valueOf(ClockArt.FALLBACK), art.getTag());
        assertEquals(ImageView.ScaleType.CENTER, art.getScaleType());

        Bitmap cover = Bitmap.createBitmap(16, 16, Bitmap.Config.ARGB_8888);
        cover.eraseColor(0xFF3366CC);
        strip.setArt(cover);
        assertFalse(strip.artIsFallback());
        assertEquals(Integer.valueOf(ClockArt.BITMAP), art.getTag());
        assertEquals(ImageView.ScaleType.CENTER_CROP, art.getScaleType());
        assertEquals(size, art.getLayoutParams().width);
        assertEquals(size, art.getLayoutParams().height);

        strip.setArt(null);
        assertTrue(strip.artIsFallback());
        assertEquals(size, art.getLayoutParams().width);
    }
}
