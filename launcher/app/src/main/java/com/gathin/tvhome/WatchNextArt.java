package com.gathin.tvhome;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.drawable.ColorDrawable;
import android.net.Uri;
import android.os.Looper;
import android.util.Log;
import android.util.LruCache;
import android.widget.ImageView;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.List;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;

/**
 * Continue Watching posters for the alfie profile. HTTP(S) off the UI thread with short
 * timeouts; content and android.resource via ContentResolver. Default Home never calls this.
 */
final class WatchNextArt {

    static final int TIMEOUT_MS = 5000;
    static final int MAX_BYTES = 1_500_000;
    static final int MAX_REDIRECTS = 5;
    static final int FALLBACK = 0xFF1C1C1C;
    static final int DEFAULT_W_DP = 144;
    static final int DEFAULT_H_DP = 90;

    /** Last GlassCW art line, for tests. */
    static String lastLog = "";

    /** Tests set this so bind() decodes on the caller thread. */
    static boolean inline;

    static Fetch fetch = WatchNextArt::readBytes;

    interface Fetch {
        byte[] get(Context ctx, String uri);
    }

    private static LruCache<String, Bitmap> cache;
    private static Executor bg;

    private WatchNextArt() {
    }

    static synchronized LruCache<String, Bitmap> cache() {
        if (cache == null) {
            int kb = (int) (Runtime.getRuntime().maxMemory() / 1024 / 8);
            cache = new LruCache<String, Bitmap>(Math.max(512, Math.min(kb, 4096))) {
                @Override
                protected int sizeOf(String key, Bitmap value) {
                    return Math.max(1, value.getByteCount() / 1024);
                }
            };
        }
        return cache;
    }

    static void clearCache() {
        cache().evictAll();
        lastLog = "";
    }

    static int sampleSize(int srcW, int srcH, int maxW, int maxH) {
        int sample = 1;
        if (srcW <= 0 || srcH <= 0 || maxW <= 0 || maxH <= 0) return 1;
        int halfW = srcW / 2;
        int halfH = srcH / 2;
        while (halfW / sample >= maxW && halfH / sample >= maxH) {
            sample *= 2;
        }
        return sample;
    }

    static Bitmap decodeBytes(byte[] bytes, int maxW, int maxH) {
        if (bytes == null || bytes.length == 0) return null;
        try {
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            BitmapFactory.decodeByteArray(bytes, 0, bytes.length, bounds);
            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inSampleSize = sampleSize(bounds.outWidth, bounds.outHeight, maxW, maxH);
            opts.inPreferredConfig = Bitmap.Config.RGB_565;
            Bitmap bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.length, opts);
            if (bmp == null || bmp.getWidth() <= 0) return null;
            return bmp;
        } catch (RuntimeException | OutOfMemoryError e) {
            return null;
        }
    }

    static boolean applyIfCurrent(ImageView view, Object request, Bitmap bmp) {
        if (view == null || request == null || !request.equals(view.getTag())) return false;
        if (bmp == null || bmp.isRecycled()) return false;
        view.setScaleType(ImageView.ScaleType.CENTER_CROP);
        view.setImageBitmap(bmp);
        return true;
    }

    static void paintDark(ImageView view) {
        if (view == null) return;
        view.setScaleType(ImageView.ScaleType.CENTER_CROP);
        view.setImageDrawable(null);
        // Keep a rounded XML/RoundImageView background; a square ColorDrawable would poke corners.
        if (view.getBackground() == null) {
            view.setBackground(new ColorDrawable(FALLBACK));
        }
    }

    static void bind(ImageView view, Context ctx, WatchNext.Item item) {
        if (view == null) return;
        paintDark(view);
        List<String> uris = WatchNext.artCandidates(item);
        if (uris.isEmpty()) {
            log(item, "", "empty");
            view.setTag("");
            return;
        }
        final String request = uris.get(0);
        view.setTag(request);
        float dp = view.getResources().getDisplayMetrics().density;
        final int maxW = size(view.getWidth(), Math.round(DEFAULT_W_DP * dp));
        final int maxH = size(view.getHeight(), Math.round(DEFAULT_H_DP * dp));
        Bitmap hit = cached(uris);
        if (hit != null) {
            applyIfCurrent(view, request, hit);
            log(item, request, "cache");
            return;
        }
        Runnable job = () -> {
            Loaded loaded = decodeFirst(ctx, uris, maxW, maxH);
            Runnable apply = () -> {
                if (loaded != null && loaded.bmp != null) {
                    cache().put(loaded.uri, loaded.bmp);
                    if (applyIfCurrent(view, request, loaded.bmp)) {
                        log(item, loaded.uri, "ok");
                    }
                } else {
                    log(item, request, "fail");
                }
            };
            post(view, apply);
        };
        if (inline) job.run();
        else bg().execute(job);
    }

    static Bitmap cached(List<String> uris) {
        if (uris == null) return null;
        for (String uri : uris) {
            Bitmap bmp = cache().get(uri);
            if (bmp != null && !bmp.isRecycled()) return bmp;
        }
        return null;
    }

    static Loaded decodeFirst(Context ctx, List<String> uris, int maxW, int maxH) {
        if (uris == null) return null;
        for (String uri : uris) {
            Bitmap hit = cache().get(uri);
            if (hit != null && !hit.isRecycled()) return new Loaded(uri, hit);
            byte[] bytes = null;
            try {
                bytes = fetch.get(ctx, uri);
            } catch (RuntimeException ignored) {
            }
            Bitmap bmp = decodeBytes(bytes, maxW, maxH);
            if (bmp != null) return new Loaded(uri, bmp);
        }
        return null;
    }

    static byte[] readBytes(Context ctx, String uri) {
        if (uri == null || uri.isEmpty()) return null;
        String scheme;
        try {
            scheme = Uri.parse(uri).getScheme();
        } catch (RuntimeException e) {
            return null;
        }
        if ("http".equals(scheme) || "https".equals(scheme)) return httpBytes(uri);
        if ("file".equals(scheme)) return fileBytes(uri);
        if ("content".equals(scheme) || "android.resource".equals(scheme)) {
            return resolverBytes(ctx, uri);
        }
        return null;
    }

    static byte[] httpBytes(String url) {
        String next = url;
        HttpURLConnection c = null;
        try {
            for (int hop = 0; hop < MAX_REDIRECTS; hop++) {
                if (c != null) c.disconnect();
                c = (HttpURLConnection) new URL(next).openConnection();
                c.setConnectTimeout(TIMEOUT_MS);
                c.setReadTimeout(TIMEOUT_MS);
                c.setInstanceFollowRedirects(true);
                c.setUseCaches(true);
                int code = c.getResponseCode();
                if (code >= 300 && code < 400) {
                    String loc = c.getHeaderField("Location");
                    if (loc == null || loc.isEmpty()) return null;
                    next = loc;
                    continue;
                }
                if (code != HttpURLConnection.HTTP_OK) return null;
                return readStream(c.getInputStream());
            }
            return null;
        } catch (Exception e) {
            return null;
        } finally {
            if (c != null) c.disconnect();
        }
    }

    static byte[] fileBytes(String uri) {
        java.io.FileInputStream in = null;
        try {
            String path = Uri.parse(uri).getPath();
            if (path == null || path.isEmpty()) return null;
            in = new java.io.FileInputStream(path);
            return readStream(in);
        } catch (Exception e) {
            return null;
        } finally {
            if (in != null) {
                try {
                    in.close();
                } catch (Exception ignored) {
                }
            }
        }
    }

    static byte[] resolverBytes(Context ctx, String uri) {
        if (ctx == null) return null;
        InputStream in = null;
        try {
            in = ctx.getContentResolver().openInputStream(Uri.parse(uri));
            return readStream(in);
        } catch (Exception e) {
            return null;
        } finally {
            if (in != null) {
                try {
                    in.close();
                } catch (Exception ignored) {
                }
            }
        }
    }

    static byte[] readStream(InputStream in) throws Exception {
        if (in == null) return null;
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[4096];
        int n, total = 0;
        while ((n = in.read(buf)) != -1) {
            total += n;
            if (total > MAX_BYTES) return null;
            out.write(buf, 0, n);
        }
        return out.size() == 0 ? null : out.toByteArray();
    }

    private static void post(ImageView view, Runnable r) {
        if (inline || Looper.myLooper() == Looper.getMainLooper()) {
            r.run();
            return;
        }
        view.post(r);
    }

    private static synchronized Executor bg() {
        if (bg == null) {
            bg = Executors.newFixedThreadPool(2, r -> {
                Thread t = new Thread(r, "GlassCW-art");
                t.setDaemon(true);
                return t;
            });
        }
        return bg;
    }

    private static int size(int measured, int fallback) {
        return measured > 0 ? measured : fallback;
    }

    static void log(WatchNext.Item item, String uri, String outcome) {
        String title = item == null ? "" : item.title;
        lastLog = "art title=" + title + " uri=" + uri + " " + outcome;
        try {
            Log.i(WatchNext.TAG, lastLog);
        } catch (RuntimeException ignored) {
        }
    }

    static final class Loaded {
        final String uri;
        final Bitmap bmp;

        Loaded(String uri, Bitmap bmp) {
            this.uri = uri;
            this.bmp = bmp;
        }
    }
}
