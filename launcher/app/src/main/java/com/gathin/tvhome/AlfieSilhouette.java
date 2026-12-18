package com.gathin.tvhome;

import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.os.Handler;
import android.os.Looper;
import android.widget.ImageView;

import java.lang.ref.WeakReference;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;

/**
 * White silhouette glyphs from a TV app's own icon or banner when Simple Icons has
 * no mark. Off the UI thread; results cached. {@link AlfieIcons} mapped vectors win.
 */
final class AlfieSilhouette {

    static final float MIN_COVER = 0.03f;
    static final float MAX_COVER = 0.85f;
    static final int ALPHA_CUT = 32;
    static final int LUMA_DELTA = 36;

    /** Tests: generate on the caller thread. */
    static boolean inline;

    private static final ConcurrentHashMap<String, Drawable> CACHE = new ConcurrentHashMap<>();
    private static final Set<String> MISS = ConcurrentHashMap.newKeySet();
    private static final Set<String> INFLIGHT = ConcurrentHashMap.newKeySet();
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static Executor bg;

    private AlfieSilhouette() {
    }

    static void clearCache() {
        CACHE.clear();
        MISS.clear();
        INFLIGHT.clear();
    }

    static Drawable cached(String pkg) {
        return pkg == null ? null : CACHE.get(pkg);
    }

    static void put(String pkg, Drawable d) {
        if (pkg == null || d == null) return;
        CACHE.put(pkg, d);
        MISS.remove(pkg);
    }

    static boolean missed(String pkg) {
        return pkg != null && MISS.contains(pkg);
    }

    static void bind(ImageView icon, Context ctx, String pkg, Drawable fallback) {
        if (icon == null) return;
        icon.setTag(pkg);
        Drawable hit = cached(pkg);
        if (hit != null) {
            icon.setImageDrawable(hit);
            return;
        }
        if (fallback != null) icon.setImageDrawable(fallback);
        request(ctx, pkg, icon, fallback);
    }

    static void request(Context ctx, String pkg, ImageView target, Drawable fallback) {
        if (ctx == null || pkg == null || pkg.isEmpty() || AlfieHome.APPS_KEY.equals(pkg)) return;
        if (cached(pkg) != null || MISS.contains(pkg)) return;
        if (inline) {
            Drawable d = generate(ctx, pkg);
            apply(target, pkg, d, fallback);
            return;
        }
        if (!INFLIGHT.add(pkg)) return;
        final WeakReference<ImageView> ref = new WeakReference<>(target);
        final Context app = ctx.getApplicationContext() != null ? ctx.getApplicationContext() : ctx;
        bg().execute(() -> {
            try {
                Drawable d = generate(app, pkg);
                MAIN.post(() -> apply(ref.get(), pkg, d, fallback));
            } finally {
                INFLIGHT.remove(pkg);
            }
        });
    }

    private static synchronized Executor bg() {
        if (bg == null) bg = Executors.newSingleThreadExecutor(r -> {
            Thread t = new Thread(r, "GlassGlyph");
            t.setDaemon(true);
            return t;
        });
        return bg;
    }

    private static void apply(ImageView icon, String pkg, Drawable d, Drawable fallback) {
        if (d != null) CACHE.put(pkg, d);
        else MISS.add(pkg);
        if (icon == null || pkg == null || !pkg.equals(icon.getTag())) return;
        icon.setImageDrawable(d != null ? d : fallback);
    }

    static Drawable generate(Context ctx, String pkg) {
        Bitmap src = loadSource(ctx, pkg);
        if (src == null) return null;
        int out = Math.round(AlfieIcons.GLYPH_DP * ctx.getResources().getDisplayMetrics().density);
        Bitmap sil = from(src, Math.max(24, out));
        if (sil == null) return null;
        BitmapDrawable d = new BitmapDrawable(ctx.getResources(), sil);
        d.setBounds(0, 0, sil.getWidth(), sil.getHeight());
        d.setTargetDensity(ctx.getResources().getDisplayMetrics());
        return d;
    }

    /**
     * White-on-transparent silhouette, or null when the mask is empty, a filled square,
     * or otherwise unusable. Tests call this with synthetic bitmaps.
     *
     * <p>Alpha icons: the source is an alpha mask tinted white with
     * {@link PorterDuff.Mode#SRC_IN}. Opaque squares try a luminance threshold
     * (minority / contrasting tone) and the same white tint. Cover outside
     * {@link #MIN_COVER}…{@link #MAX_COVER} falls through to the letter tile.
     */
    static Bitmap from(Bitmap src, int outPx) {
        if (src == null || src.getWidth() < 2 || src.getHeight() < 2 || outPx < 8) return null;
        Bitmap copy = src.getConfig() == Bitmap.Config.HARDWARE
                ? src.copy(Bitmap.Config.ARGB_8888, false) : src;
        if (copy == null) return null;
        int w = copy.getWidth();
        int h = copy.getHeight();
        int[] px = new int[w * h];
        copy.getPixels(px, 0, w, 0, 0, w, h);
        Bitmap white;
        if (hasUsableAlpha(px)) {
            white = tintWhite(copy);
        } else {
            boolean[] mask = new boolean[px.length];
            if (!lumaMask(px, w, h, mask)) return null;
            white = tintWhite(bitmapFromMask(mask, w, h));
        }
        if (white == null) return null;
        int[] outPxels = new int[w * h];
        white.getPixels(outPxels, 0, w, 0, 0, w, h);
        int on = 0;
        boolean[] mask = new boolean[outPxels.length];
        for (int i = 0; i < outPxels.length; i++) {
            boolean fg = ((outPxels[i] >>> 24) & 0xff) > ALPHA_CUT;
            mask[i] = fg;
            if (fg) on++;
        }
        float cover = on / (float) outPxels.length;
        if (cover < MIN_COVER || cover > MAX_COVER) return null;
        return paintWhite(mask, w, h, outPx);
    }

    /** PorterDuff SRC_IN: keep the mask's alpha, paint it white. */
    static Bitmap tintWhite(Bitmap src) {
        if (src == null) return null;
        Bitmap out = Bitmap.createBitmap(src.getWidth(), src.getHeight(), Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(out);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        p.setColorFilter(new PorterDuffColorFilter(Color.WHITE, PorterDuff.Mode.SRC_IN));
        c.drawBitmap(src, 0, 0, p);
        return out;
    }

    static Bitmap bitmapFromMask(boolean[] mask, int w, int h) {
        Bitmap bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        int[] px = new int[w * h];
        for (int i = 0; i < px.length; i++) {
            if (mask[i]) px[i] = 0xFFFFFFFF;
        }
        bmp.setPixels(px, 0, w, 0, 0, w, h);
        return bmp;
    }

    static boolean hasUsableAlpha(int[] px) {
        if (px == null || px.length == 0) return false;
        int trans = 0;
        for (int p : px) {
            if (((p >>> 24) & 0xff) < 8) trans++;
        }
        return trans > px.length * 0.05f;
    }

    static boolean lumaMask(int[] px, int w, int h, boolean[] mask) {
        if (px == null || mask == null || w < 2 || h < 2) return false;
        int n = w * h;
        int corner = (luma(px[0]) + luma(px[w - 1]) + luma(px[(h - 1) * w]) + luma(px[n - 1])) / 4;
        int on = 0;
        for (int i = 0; i < n; i++) {
            boolean fg = Math.abs(luma(px[i]) - corner) > LUMA_DELTA;
            mask[i] = fg;
            if (fg) on++;
        }
        float cover = on / (float) n;
        if (cover >= MIN_COVER && cover <= MAX_COVER) return true;
        return minorityMask(px, mask);
    }

    /** Split by median luma; keep the smaller (logo) side. */
    static boolean minorityMask(int[] px, boolean[] mask) {
        if (px == null || mask == null || px.length == 0) return false;
        int n = px.length;
        int[] hist = new int[256];
        for (int p : px) hist[luma(p)]++;
        int acc = 0;
        int mid = 128;
        for (int i = 0; i < 256; i++) {
            acc += hist[i];
            if (acc >= n / 2) {
                mid = i;
                break;
            }
        }
        int dark = 0;
        for (int i = 0; i < n; i++) {
            boolean d = luma(px[i]) < mid;
            mask[i] = d;
            if (d) dark++;
        }
        boolean keepDark = dark <= n - dark;
        if (!keepDark) {
            for (int i = 0; i < n; i++) mask[i] = !mask[i];
        }
        int on = 0;
        for (boolean b : mask) if (b) on++;
        float cover = on / (float) n;
        return cover >= MIN_COVER && cover <= MAX_COVER;
    }

    static int luma(int c) {
        int r = (c >> 16) & 0xff;
        int g = (c >> 8) & 0xff;
        int b = c & 0xff;
        return (r * 299 + g * 587 + b * 114) / 1000;
    }

    private static Bitmap paintWhite(boolean[] mask, int w, int h, int outPx) {
        int minX = w, minY = h, maxX = -1, maxY = -1;
        for (int y = 0; y < h; y++) {
            int row = y * w;
            for (int x = 0; x < w; x++) {
                if (!mask[row + x]) continue;
                if (x < minX) minX = x;
                if (x > maxX) maxX = x;
                if (y < minY) minY = y;
                if (y > maxY) maxY = y;
            }
        }
        if (maxX < minX) return null;
        int bw = maxX - minX + 1;
        int bh = maxY - minY + 1;
        int pad = Math.max(1, Math.round(Math.max(bw, bh) * 0.12f));
        int cw = bw + pad * 2;
        int ch = bh + pad * 2;
        Bitmap cropped = Bitmap.createBitmap(cw, ch, Bitmap.Config.ARGB_8888);
        int[] out = new int[cw * ch];
        for (int y = 0; y < bh; y++) {
            int src = (y + minY) * w + minX;
            int dst = (y + pad) * cw + pad;
            for (int x = 0; x < bw; x++) {
                if (mask[src + x]) out[dst + x] = 0xFFFFFFFF;
            }
        }
        cropped.setPixels(out, 0, cw, 0, 0, cw, ch);
        int box = Math.max(8, outPx);
        float scale = Math.min((box * 0.86f) / cw, (box * 0.86f) / ch);
        int dw = Math.max(1, Math.round(cw * scale));
        int dh = Math.max(1, Math.round(ch * scale));
        Bitmap scaled = Bitmap.createScaledBitmap(cropped, dw, dh, true);
        Bitmap canvas = Bitmap.createBitmap(box, box, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(canvas);
        c.drawBitmap(scaled, (box - dw) / 2f, (box - dh) / 2f, null);
        return canvas;
    }

    static Bitmap loadSource(Context ctx, String pkg) {
        if (ctx == null || pkg == null) return null;
        try {
            PackageManager pm = ctx.getPackageManager();
            ApplicationInfo ai = pm.getApplicationInfo(pkg, 0);
            Drawable d = null;
            try {
                d = pm.getApplicationBanner(ai);
            } catch (RuntimeException ignored) {
            }
            if (d == null) {
                try {
                    d = pm.getApplicationLogo(ai);
                } catch (RuntimeException ignored) {
                }
            }
            if (d == null) d = pm.getApplicationIcon(ai);
            return drawableBitmap(d);
        } catch (PackageManager.NameNotFoundException | RuntimeException e) {
            return null;
        }
    }

    static Bitmap drawableBitmap(Drawable d) {
        if (d == null) return null;
        if (d instanceof BitmapDrawable) {
            Bitmap b = ((BitmapDrawable) d).getBitmap();
            if (b != null && !b.isRecycled()) return b;
        }
        int w = d.getIntrinsicWidth();
        int h = d.getIntrinsicHeight();
        if (w <= 0) w = 64;
        if (h <= 0) h = 64;
        w = Math.min(256, w);
        h = Math.min(256, h);
        Bitmap bmp = Bitmap.createBitmap(Math.max(1, w), Math.max(1, h), Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(bmp);
        d.setBounds(0, 0, bmp.getWidth(), bmp.getHeight());
        d.draw(c);
        return bmp;
    }
}
