package com.gathin.tvhome;

import android.app.ActivityManager;
import android.content.BroadcastReceiver;
import android.content.ComponentCallbacks2;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.ImageDecoder;
import android.graphics.drawable.AnimatedImageDrawable;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.LayerDrawable;
import android.os.Build;
import android.os.PowerManager;
import android.text.TextUtils;
import android.util.DisplayMetrics;
import android.util.Log;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.TextView;

import java.io.File;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Displays and rotates a theme's local wallpaper images while Home is visible. */
final class WallpaperPlayer {
    private final FrameLayout root;
    private final ImageView image;
    private final int backgroundColor;
    private final List<File> files;
    private final long interval;
    private final String order;
    private final SharedPreferences preferences;
    private final ExecutorService decoder = Executors.newSingleThreadExecutor();
    private final Random random = new Random();
    private final int width;
    /** config wallpaper_true_color: ARGB_8888 instead of RGB_565. */
    private final Bitmap.Config bitmapConfig;
    private final int height;
    /** wallpaper_dim as an ARGB black, painted into each picture once instead of a full-screen shade view. */
    private final int dimColor;
    /** The picture on screen, released once the next one has been drawn. */
    private Bitmap current;
    /** Animated gif/webp on screen; stopped while Home is paused or the screen is off. */
    private AnimatedImageDrawable currentAnim;
    /** First frame only: low-RAM TV, OOM, or a memory trim. Decoder thread may set this on OOM. */
    private volatile boolean stillOnly;
    private final boolean lowRam;
    /** False after ACTION_SCREEN_OFF until SCREEN_ON; animation must not run on a dark panel. */
    private boolean screenOn = true;
    private final BroadcastReceiver screen;
    private boolean active;
    private boolean closed;
    private boolean loading;
    private String displayed = "";
    /** wallpaper_captions: the shown picture's name from wallpapers/captions.txt; null when off or there are none. */
    private final TextView caption;
    private final Map<String, String> names;
    /** wallpaper_moods: the collection's groups by time of day; empty rotates through all of it. */
    private final Map<String, Set<String>> moods;
    /** config.xml latitude and longitude for the sun's times, and today's {sunrise, sunset} once worked out. */
    private final String latitude, longitude;
    private LocalDate sunDay;
    private int[] sun;

    WallpaperPlayer(Context context, FrameLayout root, Config config) {
        this.root = root;
        backgroundColor = config.backgroundColor;
        files = new ArrayList<>(config.wallpapers);
        interval = config.wallpaperRotationMinutes * 60_000L;
        bitmapConfig = config.wallpaperTrueColor ? Bitmap.Config.ARGB_8888 : Bitmap.Config.RGB_565;
        // The dim is painted into the picture (decode), so no full-screen shade layer is drawn on every frame.
        dimColor = config.wallpaperDim > 0 ? (config.wallpaperDim * 255 / 100) << 24 : 0;
        order = config.wallpaperOrder;
        preferences = context.getSharedPreferences("wallpaper_rotation", Context.MODE_PRIVATE);
        moods = config.wallpaperMoods;
        latitude = moods.isEmpty() ? "" : context.getString(R.string.latitude);
        longitude = moods.isEmpty() ? "" : context.getString(R.string.longitude);
        // Playback state belongs to one collection. Changing the collection starts from its first
        // picture instead of resuming a filename that belonged to the previous one.
        String collection = collectionKey(files);
        if (!collection.equals(preferences.getString("collection", ""))) {
            preferences.edit().putString("collection", collection)
                    .remove("image").remove("changed").apply();
        }
        DisplayMetrics metrics = context.getResources().getDisplayMetrics();
        width = metrics.widthPixels;
        height = metrics.heightPixels;
        image = new ImageView(context);
        image.setScaleType(ImageView.ScaleType.CENTER_CROP);
        image.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        ActivityManager am = (ActivityManager) context.getSystemService(Context.ACTIVITY_SERVICE);
        lowRam = am != null && am.isLowRamDevice();
        stillOnly = lowRam;
        names = config.wallpaperCaptions && config.wallpaperEnabled && !files.isEmpty()
                ? WallpaperCaptions.read(files.get(0).getParentFile()) : Collections.emptyMap();
        caption = names.isEmpty() ? null : makeCaption(context, root);
        if (config.wallpaperEnabled && !files.isEmpty()) {
            root.addView(image, 0, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            showFirst();
        }
        screen = new BroadcastReceiver() {
            @Override
            public void onReceive(Context c, Intent intent) {
                if (intent == null) return;
                String action = intent.getAction();
                if (Intent.ACTION_SCREEN_OFF.equals(action)) {
                    screenOn = false;
                    if (currentAnim != null) currentAnim.stop();
                } else if (Intent.ACTION_SCREEN_ON.equals(action)) {
                    screenOn = true;
                    if (active && currentAnim != null && !stillOnly) currentAnim.start();
                }
            }
        };
        try {
            IntentFilter filter = new IntentFilter();
            filter.addAction(Intent.ACTION_SCREEN_OFF);
            filter.addAction(Intent.ACTION_SCREEN_ON);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.registerReceiver(screen, filter, Context.RECEIVER_NOT_EXPORTED);
            } else {
                context.registerReceiver(screen, filter);
            }
        } catch (RuntimeException ignored) {
            // SCREEN_OFF is optional; a failed register must not take Home down.
        }
        PowerManager pm = (PowerManager) context.getSystemService(Context.POWER_SERVICE);
        if (pm != null) screenOn = pm.isInteractive();
    }

    /**
     * Decode off the main thread. Home's first frame is the plain background colour; the picture is posted
     * once it is ready. Decoding a 1080p JPEG on the UI thread ANR'd Home after a wallpaper push on Android 11.
     */
    private void showFirst() {
        String previous = preferences.getString("image", "");
        File first = WallpaperRotation.find(playable(), previous);
        if (first == null) first = WallpaperRotation.pick(playable(), previous, order, random);
        if (first == null) return;
        load(first, true, () -> {
            if (!displayed.equals(previous)) {
                preferences.edit().putString("image", displayed)
                        .putLong("changed", System.currentTimeMillis()).apply();
            }
        });
    }

    /** ThemeProvider wrote wallpapers/: pick up the new files without restarting Home. */
    void reload(Config config) {
        if (closed) return;
        files.clear();
        files.addAll(config.wallpapers);
        String collection = collectionKey(files);
        if (!collection.equals(preferences.getString("collection", ""))) {
            preferences.edit().putString("collection", collection)
                    .remove("image").remove("changed").apply();
        }
        displayed = "";
        stopAnim();
        if (files.isEmpty()) {
            image.setImageDrawable(null);
            if (current != null) {
                current.recycle();
                current = null;
            }
            root.setBackgroundColor(backgroundColor);
            return;
        }
        if (image.getParent() == null) {
            root.addView(image, 0, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        }
        showFirst();
    }

    void start() {
        active = true;
        if (currentAnim != null && !stillOnly && screenOn) currentAnim.start();
        update();
    }

    void stop() {
        active = false;
        if (currentAnim != null) currentAnim.stop();
    }

    /** Running low: freeze the gif/webp on its current (first) frame. */
    void onTrimMemory(int level) {
        boolean trim = level == ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW
                || level == ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL;
        if (WallpaperAnim.stillFrameOnly(lowRam, false, trim)) {
            stillOnly = true;
            if (currentAnim != null) currentAnim.stop();
        }
    }

    /** Drops the wallpaper texture when Home is hidden and Android asks the process to free memory. */
    void releaseForMemoryPressure() {
        stopAnim();
        stillOnly = lowRam;
        if (current == null) return;
        image.setImageDrawable(null);
        // The renderer may still have a queued frame that references this hardware bitmap. Drop our references and
        // let Android reclaim its native buffer after rendering releases it instead of recycling it mid-frame.
        current = null;
        displayed = "";
        root.setBackgroundColor(backgroundColor);
    }

    /** The pictures the rotation picks from now: wallpaper_moods' group for the time of day, or the whole collection. */
    private List<File> playable() {
        if (moods.isEmpty()) return files;
        LocalDateTime now = LocalDateTime.now();
        if (!now.toLocalDate().equals(sunDay)) {
            sunDay = now.toLocalDate();
            sun = WallpaperMood.sun(sunDay, latitude, longitude, ZoneId.systemDefault());
        }
        return WallpaperMood.select(files, moods, WallpaperMood.timeOfDay(now.getHour() * 60 + now.getMinute(), sun[0], sun[1]));
    }

    void close() {
        active = false;
        closed = true;
        stopAnim();
        try {
            root.getContext().unregisterReceiver(screen);
        } catch (RuntimeException ignored) {
            // never registered, or already gone
        }
        decoder.shutdownNow();
    }

    void update() {
        if (!active || closed || loading || files.isEmpty()) return;
        String previous = preferences.getString("image", "");
        // A picture outside the time of day's group (the group changed) is replaced at once, not after the interval.
        List<File> playable = playable();
        File selected = WallpaperRotation.find(playable, previous);
        long changed = preferences.getLong("changed", 0);
        if (selected == null || WallpaperRotation.due(changed, System.currentTimeMillis(), interval)) {
            selected = WallpaperRotation.pick(playable, previous, order, random);
        }
        if (selected == null || selected.getName().equals(displayed)) return;
        load(selected, false, () -> {
            if (!displayed.equals(previous) || changed == 0) {
                preferences.edit().putString("image", displayed)
                        .putLong("changed", System.currentTimeMillis()).apply();
            }
        });
    }

    /**
     * The Control Center's Wallpaper tile: the next picture in filename order, shown at once even while Home is
     * paused under the panel. Saved like a timed change so the rotation's timer starts again from it.
     */
    void next(boolean showNow) {
        if (closed || loading || files.isEmpty()) return;
        String previous = preferences.getString("image", "");
        File selected = WallpaperRotation.next(playable(), previous);
        if (selected == null) return;
        if (selected.getName().equals(previous) && playable().size() < 2) return;
        preferences.edit().putString("image", selected.getName())
                .putLong("changed", System.currentTimeMillis()).apply();
        if (showNow) load(selected, true, null);
    }

    /** Decodes {@code next} in the background and shows it; {@code shown} runs once it is on screen. */
    private void load(File next, boolean evenIfStopped, Runnable shown) {
        loading = true;
        decoder.execute(() -> {
            Object picture = decodePicture(next);
            root.post(() -> {
                loading = false;
                if (closed || (!active && !evenIfStopped)) {
                    if (picture instanceof Bitmap) ((Bitmap) picture).recycle();
                    else if (picture instanceof AnimatedImageDrawable) ((AnimatedImageDrawable) picture).stop();
                    return;
                }
                if (picture == null) {
                    files.remove(next);
                    Log.w("TvHome.Wallpaper", "decode failed, skipping " + next.getName()
                            + " (" + next.length() + " B); falling back to the next file or the solid base");
                    if (files.isEmpty()) {
                        stopAnim();
                        image.setImageDrawable(null);
                        if (current != null) {
                            current.recycle();
                            current = null;
                        }
                        root.setBackgroundColor(backgroundColor);
                        displayed = "";
                        return;
                    }
                    if (evenIfStopped || active) {
                        File again = WallpaperRotation.pick(playable(), next.getName(), order, random);
                        if (again != null) load(again, evenIfStopped, shown);
                    }
                    return;
                }
                if (picture instanceof AnimatedImageDrawable) showAnim((AnimatedImageDrawable) picture);
                else show((Bitmap) picture);
                displayed = next.getName();
                showCaption(true);
                if (shown != null) shown.run();
            });
        });
    }

    /**
     * Small light text under the top-right buttons, above everything else and never focusable. It sits where the
     * top bar ends in every layout, so it does not cover the clock, the stats line or the tiles.
     */
    private static TextView makeCaption(Context context, FrameLayout root) {
        float dp = context.getResources().getDisplayMetrics().density;
        TextView text = new TextView(context);
        text.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        text.setTextColor(0xD9FFFFFF);
        text.setShadowLayer(6 * dp, 0, dp, 0xCC000000);
        text.setSingleLine(true);
        text.setEllipsize(TextUtils.TruncateAt.END);
        text.setMaxWidth(Math.round(520 * dp));
        text.setFocusable(false);
        text.setAlpha(0f);
        try {
            text.setTypeface(UiFont.get(context, R.string.font_regular));
        } catch (Exception ignored) {
            // the system font is fine
        }
        FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP | Gravity.END);
        params.topMargin = Math.round(110 * dp);
        params.setMarginEnd(Math.round(62 * dp));
        root.addView(text, params);
        return text;
    }

    /** The displayed picture's name, faded across a change; a picture without a name hides the caption. */
    private void showCaption(boolean fade) {
        if (caption == null) return;
        String name = names.get(displayed);
        caption.animate().cancel();
        if (name == null) {
            caption.setAlpha(0f);
            return;
        }
        caption.setContentDescription(name);
        if (!fade || caption.getAlpha() == 0f) {
            caption.setText(name);
            caption.setAlpha(1f);
            return;
        }
        caption.animate().alpha(0f).setDuration(250).withEndAction(() -> {
            caption.setText(name);
            caption.animate().alpha(1f).setDuration(350).start();
        }).start();
    }

    /** Names plus sizes: enough to notice a different collection without hashing every image. */
    private static String collectionKey(List<File> images) {
        StringBuilder key = new StringBuilder();
        for (File file : images) key.append(file.getName()).append(':').append(file.length()).append(';');
        return key.toString();
    }

    /** Puts a picture on screen and releases the previous one after a frame has drawn the new one. */
    private void show(Bitmap bitmap) {
        stopAnim();
        Bitmap old = current;
        current = bitmap;
        // The wallpaper covers the whole root; avoid drawing the fallback colour under it.
        root.setBackground(null);
        image.setImageBitmap(bitmap);
        if (old != null && old != bitmap) image.postDelayed(old::recycle, 500);
    }

    private void showAnim(AnimatedImageDrawable anim) {
        stopAnim();
        Bitmap old = current;
        current = null;
        currentAnim = anim;
        root.setBackground(null);
        Drawable shown = dimColor != 0
                ? new LayerDrawable(new Drawable[]{anim, new ColorDrawable(dimColor)}) : anim;
        image.setImageDrawable(shown);
        if (active && screenOn && !stillOnly) anim.start();
        if (old != null) image.postDelayed(old::recycle, 500);
    }

    private void stopAnim() {
        if (currentAnim != null) {
            currentAnim.stop();
            currentAnim = null;
        }
    }

    private Object decodePicture(File file) {
        if (Build.VERSION.SDK_INT >= 28 && WallpaperAnim.maybeAnimated(file.getName()) && !stillOnly) {
            try {
                Drawable d = decodeAnimated(file);
                if (d instanceof AnimatedImageDrawable) return d;
                if (d instanceof BitmapDrawable) return ((BitmapDrawable) d).getBitmap();
            } catch (OutOfMemoryError e) {
                stillOnly = true;
                Log.w("TvHome.Wallpaper", "animated decode OOM for " + file.getName() + "; first frame only");
            }
        }
        return decode(file);
    }

    @androidx.annotation.RequiresApi(28)
    private Drawable decodeAnimated(File file) {
        if (Build.VERSION.SDK_INT < 28) return null;
        try {
            ImageDecoder.Source src = ImageDecoder.createSource(file);
            return ImageDecoder.decodeDrawable(src, (decoder, info, s) -> {
                android.util.Size size = info.getSize();
                int[] t = WallpaperAnim.targetSize(size.getWidth(), size.getHeight());
                if (t[0] != size.getWidth() || t[1] != size.getHeight()) decoder.setTargetSize(t[0], t[1]);
                decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
            });
        } catch (Exception | OutOfMemoryError failure) {
            Log.w("TvHome.Wallpaper", "animated decode failed for " + file.getName() + ": " + failure);
            if (failure instanceof OutOfMemoryError) stillOnly = true;
            return null;
        }
    }

    private Bitmap decode(File file) {
        try {
            BitmapFactory.Options options = new BitmapFactory.Options();
            options.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(file.getPath(), options);
            int width = options.outWidth, height = options.outHeight;
            if (width <= 0 || height <= 0) {
                Log.w("TvHome.Wallpaper", "decode bounds failed for " + file.getName()
                        + " (" + file.length() + " B, " + width + "x" + height + ")");
                return null;
            }
            int sample = WallpaperSize.sampleSize(width, height, this.width, this.height);
            if (!WallpaperSize.accepted(width / sample, height / sample)) {
                Log.w("TvHome.Wallpaper", "decode refused " + file.getName() + " as too large after sample "
                        + sample + " (" + width + "x" + height + ")");
                return null;
            }
            options.inJustDecodeBounds = false;
            options.inSampleSize = sample;
            int[] scale = WallpaperSize.coverScale(width / sample, height / sample, this.width, this.height);
            if (scale != null) {
                options.inScaled = true;
                options.inDensity = scale[0];
                options.inTargetDensity = scale[1];
            }
            options.inPreferredConfig = bitmapConfig;
            options.inMutable = dimColor != 0;
            Bitmap decoded = BitmapFactory.decodeFile(file.getPath(), options);
            if (decoded == null) {
                Log.w("TvHome.Wallpaper", "decodeFile returned null for " + file.getName());
                return null;
            }
            if (dimColor != 0) new Canvas(decoded).drawColor(dimColor);
            // Software bitmap: a HARDWARE copy was invisible on some Android 11 TVs, so Home showed only the glow.
            return decoded;
        } catch (Exception | OutOfMemoryError failure) {
            Log.w("TvHome.Wallpaper", "decode threw for " + file.getName() + ": " + failure);
            return null;
        }
    }
}
