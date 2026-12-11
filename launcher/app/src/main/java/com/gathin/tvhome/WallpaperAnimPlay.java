package com.gathin.tvhome;

import android.graphics.ImageDecoder;
import android.graphics.drawable.AnimatedImageDrawable;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.util.Size;

import androidx.annotation.RequiresApi;

import java.io.File;
import java.io.IOException;

/**
 * ImageDecoder + AnimatedImageDrawable for gif/webp. Callers must already be on API 28+
 * ({@code Build.VERSION.SDK_INT >= Build.VERSION_CODES.P}). Below that, {@link WallpaperPlayer}
 * shows the first frame through BitmapFactory.
 */
@RequiresApi(Build.VERSION_CODES.P)
final class WallpaperAnimPlay {

    private WallpaperAnimPlay() {
    }

    @RequiresApi(Build.VERSION_CODES.P)
    static boolean isAnimated(Object picture) {
        return picture instanceof AnimatedImageDrawable;
    }

    @RequiresApi(Build.VERSION_CODES.P)
    static void start(Drawable drawable) {
        if (drawable instanceof AnimatedImageDrawable) ((AnimatedImageDrawable) drawable).start();
    }

    @RequiresApi(Build.VERSION_CODES.P)
    static void stop(Drawable drawable) {
        if (drawable instanceof AnimatedImageDrawable) ((AnimatedImageDrawable) drawable).stop();
    }

    @RequiresApi(Build.VERSION_CODES.P)
    static Drawable decode(File file) throws IOException {
        ImageDecoder.Source src = ImageDecoder.createSource(file);
        return ImageDecoder.decodeDrawable(src, new Header());
    }

    /** Named class so lint applies {@code @RequiresApi} to the ImageDecoder callbacks (lambdas do not). */
    @RequiresApi(Build.VERSION_CODES.P)
    private static final class Header implements ImageDecoder.OnHeaderDecodedListener {
        @Override
        public void onHeaderDecoded(ImageDecoder decoder, ImageDecoder.ImageInfo info, ImageDecoder.Source source) {
            Size size = info.getSize();
            int[] t = WallpaperAnim.targetSize(size.getWidth(), size.getHeight());
            if (t[0] != size.getWidth() || t[1] != size.getHeight()) decoder.setTargetSize(t[0], t[1]);
            decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
        }
    }
}
