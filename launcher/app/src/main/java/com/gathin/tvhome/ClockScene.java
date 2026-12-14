package com.gathin.tvhome;

import android.animation.ArgbEvaluator;
import android.content.Context;
import android.content.res.Resources;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Paint;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.media.MediaMetadata;
import android.media.session.MediaController;
import android.media.session.MediaSessionManager;
import android.media.session.PlaybackState;
import android.os.Handler;
import android.os.Looper;
import android.text.format.DateFormat;
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.TextView;

import java.io.File;
import java.util.List;
import java.util.Random;

/**
 * The clock screensaver's scene (layout dream_clock): the clock and date centred on the screen over
 * Home's current wallpaper. Frosted weather and prayer cards sit under the date when there is any.
 * Now playing is a compact frosted block under the cards (art, marquee title, seek) and hides when idle.
 * Shared by ClockDream (the system screensaver) and ClockActivity (Home left idle).
 */
final class ClockScene {

    /** ~60% white so the wallpaper reads through the glyphs. */
    static final int DIGIT_FILL = 0x99FFFFFF;
    /** Offset duplicate behind the digits; low alpha so it cannot fill the glyph interior. */
    static final int DIGIT_SHADOW = 0x26000000;

    private static final long MOVE_MS = 60_000L;
    /** The glow's colour change: 16 steps over 8 s. Animated per frame it redrew the full-screen gradient ~480 times. */
    private static final int GLOW_STEPS = 16;
    private static final long GLOW_STEP_MS = 500L;
    /** Deep, low-brightness glow colours; the glow is drawn at partial alpha on black. */
    private static final int[] PALETTE = {0xFF2B5CFF, 0xFF00A39A, 0xFF8A3FFC, 0xFFE0661B, 0xFFD6336C};

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Random random = new Random();
    private final View content;
    private final View ambient;
    private final View weatherRow;
    private final View prayerRow;
    private final View nowPlayingSlot;
    private final NowPlayingStrip nowPlaying;
    private final TextView hijriView;
    private final String weatherPlace;
    private final GradientDrawable glow;
    private MediaSessionManager sessions;
    private MediaController npController;
    /** Bumps when metadata art is applied so a late URI decode cannot paint a previous track. */
    private int artGeneration;
    private boolean live;
    private final Runnable npProgress = new Runnable() {
        @Override
        public void run() {
            if (!live) return;
            refreshNowPlaying(false);
            handler.postDelayed(this, 200);
        }
    };
    private final MediaSessionManager.OnActiveSessionsChangedListener sessionsChanged = this::onSessionsChanged;
    private final MediaController.Callback npCallback = new MediaController.Callback() {
        @Override public void onPlaybackStateChanged(PlaybackState state) { refreshNowPlaying(true); }
        @Override public void onMetadataChanged(MediaMetadata metadata) { refreshNowPlaying(true); }
        @Override public void onSessionDestroyed() {
            npController = null;
            hideNowPlaying();
        }
    };
    private int colorIndex;
    private int glowColor;
    /** clock_wallpaper or clock_glow false: something else (a picture, or plain black) replaced the coloured glow. */
    private boolean wallpaperShown;
    /** clock_wallpaper: the picture start() decodes, its darkening, and the resources to draw it with. */
    private File wallpaperFile;
    private int wallpaperShade;
    private Resources wallpaperRes;
    /** Bumped by stop(): a decode started before it finds a different number and drops its result. Main thread only. */
    private int wallpaperGeneration;
    private final boolean alfie;
    private final boolean living;
    private JarvisBackdrop jarvis;

    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            placeClock();
            shiftGlow();
            handler.postDelayed(this, MOVE_MS);
        }
    };

    /** root is the inflated dream_clock layout. */
    ClockScene(View root) {
        paintDigits(root);
        alfie = root.findViewById(R.id.dreamAlfie) != null;
        living = root.findViewById(R.id.dreamLiving) != null;
        content = root.findViewById(R.id.dreamContent);
        ambient = root.findViewById(R.id.dreamAmbient);
        weatherRow = root.findViewById(R.id.dreamWeather);
        prayerRow = root.findViewById(R.id.dreamPrayer);
        hijriView = root.findViewById(R.id.dreamHijri);
        nowPlayingSlot = root.findViewById(R.id.dreamNowPlayingSlot);
        NowPlayingStrip strip = null;
        if (nowPlayingSlot instanceof ViewGroup) {
            try {
                LayoutInflater.from(root.getContext())
                        .inflate((alfie || living) ? R.layout.clock_now_playing_alfie
                                        : R.layout.clock_now_playing,
                                (ViewGroup) nowPlayingSlot, true);
                View inner = ((ViewGroup) nowPlayingSlot).getChildAt(0);
                strip = new NowPlayingStrip(inner, handler);
                strip.hideControls();
                strip.roundArt(12f * root.getResources().getDisplayMetrics().density);
                WeatherCard.lockFocus(inner);
                if (alfie || living) {
                    if (living) FanHome.applyGlass(inner, false);
                    else AlfieHome.frost(inner);
                    if (living) {
                        AlfieHome.bindNowPlayingIdle(inner);
                        nowPlayingSlot.setVisibility(View.GONE);
                    } else {
                        AlfieHome.bindNowPlayingIdle(inner);
                        nowPlayingSlot.setVisibility(View.VISIBLE);
                    }
                } else {
                    WeatherCard.frost(inner);
                    strip.hide();
                    nowPlayingSlot.setVisibility(View.GONE);
                }
            } catch (RuntimeException ignored) {
            }
        }
        nowPlaying = strip;
        String place;
        try {
            place = root.getResources().getString(R.string.weather_place);
        } catch (Resources.NotFoundException e) {
            place = "";
        }
        weatherPlace = place;
        try {
            if (weatherRow != null) {
                WeatherCard.lockFocus(weatherRow);
                if (living) FanHome.applyGlass(weatherRow, false);
                else if (alfie) AlfieHome.frost(weatherRow);
                else WeatherCard.frost(weatherRow);
            }
            if (prayerRow != null) {
                WeatherCard.lockFocus(prayerRow);
                PrayerCard.frost(prayerRow, false);
            }
        } catch (RuntimeException ignored) {
        }
        glow = new GradientDrawable();
        glow.setGradientType(GradientDrawable.RADIAL_GRADIENT);
        if (living || alfie) {
            wallpaperShown = true;
            if (living || GlassProfile.fanHud(root.getContext())) {
                if (ambient != null) ambient.setVisibility(View.GONE);
                ViewGroup host = content != null && content.getParent() instanceof ViewGroup
                        ? (ViewGroup) content.getParent() : null;
                if (host instanceof FrameLayout) {
                    FrameLayout bed = new FrameLayout(root.getContext());
                    bed.setBackgroundColor(0xFF000000);
                    host.addView(bed, 0, new ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
                    jarvis = new JarvisBackdrop(bed);
                    jarvis.showStill();
                }
            } else if (ambient instanceof AlfieBackdrop) {
                ((AlfieBackdrop) ambient).setClockLeaves(true);
            }
            if (alfie && !living) {
                AlfieHome.sizeColumn(root.findViewById(R.id.dreamCards),
                        root.getResources().getDisplayMetrics());
            }
        } else {
            // Black until useHomeWallpaper attaches Home's picture. Never the pink glow (PALETTE[4]).
            ambient.setBackground(new ColorDrawable(0xFF000000));
            ambient.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) ->
                    glow.setGradientRadius((r - l) * 0.55f));
            colorIndex = random.nextInt(PALETTE.length);
            setGlow(PALETTE[colorIndex]);
        }
    }

    void start() {
        content.setAlpha(0f);
        content.post(() -> {
            placeClock();
            content.animate().alpha(1f).setDuration(1200).start();
        });
        handler.removeCallbacks(tick);
        handler.postDelayed(tick, MOVE_MS);
        if (wallpaperFile != null && !wallpaperShown) loadWallpaper();
        live = true;
        startNowPlayingWatch();
        if (jarvis != null) jarvis.startMutedLoop();
    }

    void stop() {
        live = false;
        stopNowPlayingWatch();
        if (nowPlaying != null) nowPlaying.setMarqueeEnabled(false);
        handler.removeCallbacksAndMessages(null);   // the tick and any glow steps still queued
        content.animate().cancel();
        wallpaperGeneration++;   // a decode still running must not attach its picture to a stopped scene
        if (jarvis != null) jarvis.close();
    }

    JarvisBackdrop jarvis() {
        return jarvis;
    }

    /** Test and bind path: show the shared now-playing row. Hidden when title is empty. */
    void bindNowPlaying(String title, String artist, Bitmap art, long pos, long dur) {
        if (nowPlaying == null || nowPlayingSlot == null) return;
        if (alfie || living) {
            if (living && (title == null || title.isEmpty())) {
                hideNowPlaying();
                return;
            }
            AlfieHome.bindNowPlaying(nowPlaying.root, title, artist, art, pos, dur);
            nowPlaying.hideControls();
            nowPlayingSlot.setVisibility(View.VISIBLE);
            nowPlaying.setMarqueeEnabled(live && title != null && !title.isEmpty());
            if (living) compactLivingNowPlaying();
            if (content != null) content.post(this::placeClock);
            return;
        }
        if (title == null || title.isEmpty()) {
            hideNowPlaying();
            return;
        }
        nowPlayingSlot.setVisibility(View.VISIBLE);
        nowPlaying.show();
        nowPlaying.setText(title, artist);
        nowPlaying.setArt(art);
        nowPlaying.setProgress(pos, dur);
        nowPlaying.setMarqueeEnabled(live);
        sizeNowPlayingToCards();
        content.post(this::placeClock);
    }

    void hideNowPlaying() {
        if (living && nowPlayingSlot != null) {
            nowPlayingSlot.setVisibility(View.GONE);
            if (content != null) content.post(this::placeClock);
            return;
        }
        if (alfie && nowPlaying != null) {
            Context ctx = nowPlayingSlot == null ? null : nowPlayingSlot.getContext();
            if (ctx != null && !MediaSessions.listenerGranted(ctx)) {
                AlfieHome.bindNowPlayingDenied(nowPlaying.root);
            } else {
                AlfieHome.bindNowPlayingIdle(nowPlaying.root);
            }
            if (nowPlayingSlot != null) nowPlayingSlot.setVisibility(View.VISIBLE);
            if (content != null) content.post(this::placeClock);
            return;
        }
        if (nowPlaying != null) nowPlaying.hide();
        if (nowPlayingSlot != null) nowPlayingSlot.setVisibility(View.GONE);
        if (content != null) content.post(this::placeClock);
    }

    boolean showingNowPlaying() {
        return nowPlayingSlot != null && nowPlayingSlot.getVisibility() == View.VISIBLE
                && nowPlaying != null && nowPlaying.root.getVisibility() == View.VISIBLE;
    }

    boolean nowPlayingArtIsFallback() {
        return nowPlaying != null && nowPlaying.artIsFallback();
    }

    /** After a test lays out the scene, match the now-playing width to the cards. */
    void layoutNowPlaying() {
        if (living) placeLivingClock();
        else if (alfie) placeAlfieClock();
        else sizeNowPlayingToCards();
    }

    /** Living lock: widgets stay pinned; a 4 dp burn-in nudge only. */
    void placeLivingClock() {
        if (content == null) return;
        View parent = content.getParent() instanceof View ? (View) content.getParent() : null;
        if (parent == null) return;
        long t = System.currentTimeMillis() / 60_000L;
        float dp = content.getResources().getDisplayMetrics().density;
        float n = 4f * dp;
        content.setX(((t & 1) == 0 ? 0f : n));
        content.setY(((t & 2) == 0 ? 0f : n));
        compactLivingNowPlaying();
    }

    private void compactLivingNowPlaying() {
        if (nowPlayingSlot == null) return;
        View inner = nowPlayingSlot instanceof ViewGroup && ((ViewGroup) nowPlayingSlot).getChildCount() > 0
                ? ((ViewGroup) nowPlayingSlot).getChildAt(0) : nowPlayingSlot;
        float dp = nowPlayingSlot.getResources().getDisplayMetrics().density;
        int pad = Math.round(8 * dp);
        inner.setPadding(pad, pad, pad, pad);
        View art = inner.findViewById(R.id.npArt);
        if (art != null) {
            ViewGroup.LayoutParams lp = art.getLayoutParams();
            if (lp != null) {
                int s = Math.round(40 * dp);
                lp.width = s;
                lp.height = s;
                art.setLayoutParams(lp);
            }
        }
        FanHome.applyGlass(inner, false);
    }

    /**
     * Alfie lock screen: hug the stacked hour/minute/date, size the divider to the
     * columns, and centre the whole row horizontally and vertically (idle and playing).
     */
    void placeAlfieClock() {
        if (content == null) return;
        tightenAlfieTime(content);
        View parent = content.getParent() instanceof View ? (View) content.getParent() : null;
        View time = content.findViewById(R.id.dreamAlfie);
        View cards = content.findViewById(R.id.dreamCards);
        View divider = content.findViewById(R.id.dreamDivider);
        int colH = 0;
        if (time != null) colH = Math.max(colH, time.getHeight());
        if (cards != null) colH = Math.max(colH, cards.getHeight());
        if (divider != null && colH > 0) {
            ViewGroup.LayoutParams lp = divider.getLayoutParams();
            if (lp != null && lp.height != colH) {
                lp.height = colH;
                divider.setLayoutParams(lp);
            }
        }
        if (parent != null && parent.getWidth() > 0 && content.getWidth() > 0) {
            content.setX((parent.getWidth() - content.getWidth()) / 2f);
        }
        if (parent != null && parent.getHeight() > 0 && content.getHeight() > 0) {
            content.setY((parent.getHeight() - content.getHeight()) / 2f);
        }
    }

    /** Crop ExtraLight leading, then keep a tight hour/minute gap and ~20dp to the date. */
    static void tightenAlfieTime(View root) {
        if (root == null) return;
        TextView hour = root.findViewById(R.id.dreamClockHour);
        TextView minute = root.findViewById(R.id.dreamClockMinute);
        TextView date = root.findViewById(R.id.dreamDate);
        hugFont(hour);
        hugFont(minute);
        hugFont(date);
        if (hour != null) hour.setGravity(Gravity.CENTER_HORIZONTAL);
        if (minute != null) minute.setGravity(Gravity.CENTER_HORIZONTAL);
        if (date != null) date.setGravity(Gravity.CENTER_HORIZONTAL);
        float density = root.getResources().getDisplayMetrics().density;
        if (hour != null) {
            Paint.FontMetricsInt fm = hour.getPaint().getFontMetricsInt();
            int cap = Math.round(hour.getTextSize() * 0.72f);
            int extraAscent = Math.max(0, -fm.ascent - cap);
            setTopMargin(hour, -extraAscent);
        }
        if (hour != null && minute != null) {
            Paint.FontMetricsInt hfm = hour.getPaint().getFontMetricsInt();
            Paint.FontMetricsInt mfm = minute.getPaint().getFontMetricsInt();
            int cap = Math.round(hour.getTextSize() * 0.72f);
            int extraBelow = Math.max(0, hfm.descent);
            int extraAbove = Math.max(0, -mfm.ascent - cap);
            int want = Math.round(hour.getTextSize() * AlfieHome.CLOCK_DIGIT_GAP);
            setTopMargin(minute, want - extraBelow - extraAbove);
        }
        if (minute != null && date != null) {
            Paint.FontMetricsInt mfm = minute.getPaint().getFontMetricsInt();
            Paint.FontMetricsInt dfm = date.getPaint().getFontMetricsInt();
            int extraBelow = Math.max(0, mfm.descent);
            int extraAbove = Math.max(0, -dfm.ascent - Math.round(date.getTextSize() * 0.80f));
            int want = Math.round(AlfieHome.CLOCK_DATE_GAP_DP * density);
            setTopMargin(date, want - extraBelow - extraAbove);
        }
    }

    private static void hugFont(TextView tv) {
        if (tv == null) return;
        tv.setIncludeFontPadding(false);
    }

    private static void setTopMargin(View v, int px) {
        if (v == null) return;
        ViewGroup.LayoutParams lp = v.getLayoutParams();
        if (lp instanceof ViewGroup.MarginLayoutParams) {
            ((ViewGroup.MarginLayoutParams) lp).topMargin = px;
            v.setLayoutParams(lp);
        }
    }

    boolean titleMarqueeRunning() {
        return nowPlaying != null && nowPlaying.titleMarqueeRunning();
    }

    private void startNowPlayingWatch() {
        if (nowPlaying == null || nowPlayingSlot == null) return;
        Context ctx = nowPlayingSlot.getContext();
        sessions = ctx.getSystemService(MediaSessionManager.class);
        MediaSessions.logGlassNp(ctx, sessions);
        if (sessions != null) {
            try {
                sessions.addOnActiveSessionsChangedListener(sessionsChanged,
                        MediaSessions.listener(ctx), handler);
            } catch (RuntimeException e) {
                if (alfie) hideNowPlaying();
            }
        }
        pickNowPlaying();
        handler.removeCallbacks(npProgress);
        handler.post(npProgress);
    }

    private void stopNowPlayingWatch() {
        handler.removeCallbacks(npProgress);
        if (npController != null) {
            try {
                npController.unregisterCallback(npCallback);
            } catch (RuntimeException ignored) {
            }
            npController = null;
        }
        if (sessions != null) {
            try {
                sessions.removeOnActiveSessionsChangedListener(sessionsChanged);
            } catch (RuntimeException ignored) {
            }
            sessions = null;
        }
    }

    private void onSessionsChanged(List<MediaController> list) {
        if (nowPlayingSlot != null) {
            MediaSessions.logGlassNp(nowPlayingSlot.getContext(), sessions);
        }
        pickNowPlaying();
    }

    private void pickNowPlaying() {
        if (nowPlaying == null || nowPlayingSlot == null) return;
        MediaController next = MediaSessions.choose(
                MediaSessions.active(sessions, MediaSessions.listener(nowPlayingSlot.getContext())));
        if (next != npController) {
            if (npController != null) {
                try {
                    npController.unregisterCallback(npCallback);
                } catch (RuntimeException ignored) {
                }
            }
            npController = next;
            if (npController != null) {
                try {
                    npController.registerCallback(npCallback, handler);
                } catch (RuntimeException ignored) {
                }
            }
        }
        if (npController == null) {
            hideNowPlaying();
            return;
        }
        refreshNowPlaying(true);
    }

    private void refreshNowPlaying(boolean meta) {
        if (nowPlaying == null) return;
        if (!live) {
            nowPlaying.setMarqueeEnabled(false);
            return;
        }
        if (!MediaSessions.showable(npController)) {
            nowPlaying.setMarqueeEnabled(false);
            hideNowPlaying();
            return;
        }
        MediaMetadata md = npController.getMetadata();
        if (meta) {
            String title = md == null ? null : md.getString(MediaMetadata.METADATA_KEY_TITLE);
            Bitmap cover = MediaSessions.bitmapArt(md);
            String uri = MediaSessions.artUri(md);
            int gen = ++artGeneration;
            int kind = ClockArt.source(cover, uri);
            Bitmap shown = kind == ClockArt.BITMAP ? cover : null;
            bindNowPlaying(title, MediaSessions.artist(md), shown,
                    MediaSessions.position(npController.getPlaybackState(), MediaSessions.duration(md)),
                    MediaSessions.duration(md));
            if (kind == ClockArt.URI) {
                Context ctx = nowPlayingSlot.getContext();
                MediaSessions.decodeUriAsync(ctx, uri, handler, decoded -> {
                    if (gen != artGeneration || !live) return;
                    if (nowPlaying != null) nowPlaying.setArt(decoded);
                });
            }
        } else {
            nowPlaying.setProgress(
                    MediaSessions.position(npController.getPlaybackState(), MediaSessions.duration(md)),
                    MediaSessions.duration(md));
            nowPlaying.setMarqueeEnabled(true);
        }
    }

    /**
     * Put the wallpaper Home is showing (rotation's current file, first frame of a gif/webp) behind
     * the clock, with a light dim so the text reads. Never album art, never the coloured glow when
     * a picture exists. Call before start().
     */
    void useHomeWallpaper(Context ctx) {
        if (alfie || living) {
            wallpaperShown = true;
            wallpaperFile = null;
            if (!living && !GlassProfile.fanHud(ctx) && ambient instanceof AlfieBackdrop) {
                ((AlfieBackdrop) ambient).setClockLeaves(true);
            }
            return;
        }
        Config cfg;
        try {
            cfg = Config.load(ctx);
        } catch (RuntimeException e) {
            ambient.setBackground(new ColorDrawable(0xFF000000));
            wallpaperShown = true;
            return;
        }
        String saved = ctx.getSharedPreferences("wallpaper_rotation", Context.MODE_PRIVATE)
                .getString("image", "");
        wallpaperFile = WallpaperRotation.current(cfg.wallpapers, cfg.wallpaper, saved);
        int dimPct = cfg.clockWallpaper ? cfg.clockWallpaperDim : 40;
        if (dimPct < 25) dimPct = 25;
        if (dimPct > 70) dimPct = 70;
        wallpaperShade = (dimPct * 255 / 100) << 24;
        wallpaperRes = ctx.getResources();
        ambient.setBackground(new ColorDrawable(0xFF000000));
        if (wallpaperFile == null) {
            wallpaperShown = true;
        }
    }

    /** Cached Open-Meteo snapshot under the date; hidden when there is none. */
    void bindWeather(Weather.Snapshot snap) {
        if (weatherRow == null) return;
        try {
            if (living) {
                AlfieHome.bindClockWeather(weatherRow, snap, weatherPlace);
                FanHome.applyGlass(weatherRow, false);
                android.widget.LinearLayout hours = content.findViewById(R.id.dreamHours);
                if (hours != null) hours.setVisibility(View.GONE);
            } else if (alfie) {
                AlfieHome.bindClockWeather(weatherRow, snap, weatherPlace);
                android.widget.LinearLayout hours = content.findViewById(R.id.dreamHours);
                AlfieHome.bindClockHours(hours, snap);
            } else {
                WeatherCard.bind(weatherRow, snap, weatherPlace, false);
            }
        } catch (RuntimeException e) {
            if (!alfie) weatherRow.setVisibility(View.GONE);
        }
        content.post(this::placeClock);
    }

    /** MUIS times and Hijri date from the disk cache, or a local estimate. Never a live fetch. */
    void bindPrayer(Context ctx) {
        if (alfie || (ctx != null && GlassProfile.hudHome(ctx))) {
            if (prayerRow != null) prayerRow.setVisibility(View.GONE);
            if (hijriView != null) hijriView.setVisibility(View.GONE);
            if (content != null) content.post(this::placeClock);
            return;
        }
        try {
            boolean on = ctx.getResources().getBoolean(R.bool.prayer_widget);
            if (!on) {
                if (prayerRow != null) prayerRow.setVisibility(View.GONE);
                if (hijriView != null) hijriView.setVisibility(View.GONE);
                content.post(this::placeClock);
                return;
            }
            Prayer.Day today = Widgets.cachedPrayer(ctx);
            Prayer.Day tomorrow = Widgets.cachedPrayer(ctx, 1);
            Prayer.Next next = Prayer.next(today, tomorrow, Prayer.nowMinutes(System.currentTimeMillis()));
            boolean h24 = DateFormat.is24HourFormat(ctx);
            if (prayerRow != null) PrayerCard.bind(prayerRow, today, next, false, h24);
            if (hijriView != null) {
                String hijri = PrayerHijri.format(today != null ? today.date : Prayer.todayDate(System.currentTimeMillis()));
                if (hijri.isEmpty()) {
                    hijriView.setVisibility(View.GONE);
                } else {
                    hijriView.setText(hijri);
                    hijriView.setVisibility(View.VISIBLE);
                }
            }
        } catch (RuntimeException e) {
            if (prayerRow != null) prayerRow.setVisibility(View.GONE);
        }
        content.post(this::placeClock);
    }

    private void loadWallpaper() {
        File file = wallpaperFile;
        int shade = wallpaperShade;
        Resources res = wallpaperRes;
        DisplayMetrics dm = res.getDisplayMetrics();
        int w = dm.widthPixels, h = dm.heightPixels;
        int generation = wallpaperGeneration;
        new Thread(() -> {
            Bitmap bmp = decode(file, w, h);
            if (bmp == null) return;
            handler.post(() -> {
                if (generation != wallpaperGeneration || wallpaperShown) {
                    bmp.recycle();   // stopped meanwhile (or already shown): this picture was never attached
                    return;
                }
                wallpaperShown = true;
                ambient.setBackground(new LayerDrawable(new Drawable[]{
                        new BitmapDrawable(res, bmp), new ColorDrawable(shade)}));
            });
        }, "clock-wallpaper").start();
    }

    /** WallpaperPlayer's decode: sampled and scaled down to cover the screen, never bigger than 4K. */
    private static Bitmap decode(File file, int screenW, int screenH) {
        try {
            BitmapFactory.Options options = new BitmapFactory.Options();
            options.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(file.getPath(), options);
            int width = options.outWidth, height = options.outHeight;
            if (width <= 0 || height <= 0) return null;
            int sample = WallpaperSize.sampleSize(width, height, screenW, screenH);
            if (!WallpaperSize.accepted(width / sample, height / sample)) return null;
            options.inJustDecodeBounds = false;
            options.inSampleSize = sample;
            int[] scale = WallpaperSize.coverScale(width / sample, height / sample, screenW, screenH);
            if (scale != null) {
                options.inScaled = true;
                options.inDensity = scale[0];
                options.inTargetDensity = scale[1];
            }
            options.inPreferredConfig = Bitmap.Config.RGB_565;
            return BitmapFactory.decodeFile(file.getPath(), options);
        } catch (Exception | OutOfMemoryError failure) {
            return null;
        }
    }

    /** The clock block sits in the middle of the screen; time and date are centred in it. */
    private void placeClock() {
        if (living) {
            placeLivingClock();
            return;
        }
        if (alfie) {
            placeAlfieClock();
            return;
        }
        sizeNowPlayingToCards();
        View parent = (View) content.getParent();
        if (parent.getWidth() <= 0 || parent.getHeight() <= 0) return;
        float x = (parent.getWidth() - content.getWidth()) / 2f;
        float y = (parent.getHeight() - content.getHeight()) / 2f;
        content.setX(x);
        content.setY(y);
        glow.setGradientCenter(0.5f, 0.5f);
    }

    /**
     * The now-playing block is as wide as the weather + prayer cards together, centred,
     * not full-screen. When the cards are hidden it uses {@code clock_np_min_width}.
     */
    private void sizeNowPlayingToCards() {
        if (alfie) return;
        if (nowPlayingSlot == null || content == null) return;
        View cards = content.findViewById(R.id.dreamCards);
        int cardsW = 0;
        if (cards != null && cards.getVisibility() == View.VISIBLE) {
            cardsW = Math.max(cards.getWidth(), cards.getMeasuredWidth());
        }
        int min = nowPlayingSlot.getResources().getDimensionPixelSize(R.dimen.clock_np_min_width);
        int w = cardsW > 0 ? cardsW : min;
        int max = content.getWidth() > 0 ? content.getWidth() : w;
        if (max > 0) w = Math.min(w, max);
        if (w <= 0) return;
        ViewGroup.LayoutParams lp = nowPlayingSlot.getLayoutParams();
        if (lp == null) return;
        if (lp.width != w) {
            lp.width = w;
            nowPlayingSlot.setLayoutParams(lp);
        }
    }

    private void shiftGlow() {
        if (wallpaperShown) return;
        int from = glowColor;
        colorIndex = (colorIndex + 1) % PALETTE.length;
        int to = PALETTE[colorIndex];
        ArgbEvaluator mix = new ArgbEvaluator();
        for (int i = 1; i <= GLOW_STEPS; i++) {
            float f = (float) i / GLOW_STEPS;
            handler.postDelayed(() -> setGlow((int) mix.evaluate(f, from, to)), i * GLOW_STEP_MS);
        }
    }

    private void setGlow(int color) {
        glowColor = color;
        int c = color & 0x00FFFFFF;
        glow.setColors(new int[]{0x40000000 | c, 0x14000000 | c, 0x00000000 | c});
    }

    /**
     * ClockDream and ClockActivity share this layout. Runtime paint wins over the theme's
     * textColorPrimary (opaque white) and over a TextView shadowLayer, which Android draws
     * under the glyph so a translucent fill would show the shadow instead of the wallpaper.
     */
    static void paintDigits(View root) {
        if (root == null) return;
        boolean alfieDigits = root.findViewById(R.id.dreamAlfie) != null;
        boolean livingDigits = root.findViewById(R.id.dreamLiving) != null;
        boolean fanDigits = GlassProfile.fanHud(root.getContext());
        if (fanDigits) FanHome.padLockClock(root);
        int digitFill = (fanDigits || livingDigits) ? 0xFFFFFFFF : DIGIT_FILL;
        android.graphics.Typeface thin = null;
        android.graphics.Typeface light = null;
        if (alfieDigits || livingDigits) {
            try {
                thin = root.getResources().getFont(R.font.alfie_thin);
                light = root.getResources().getFont(R.font.alfie_light);
            } catch (RuntimeException ignored) {
            }
        }
        TextView clock = root.findViewById(R.id.dreamClock);
        if (clock != null) {
            clock.setTextColor(digitFill);
            clock.setShadowLayer(0f, 0f, 0f, 0);
            if (livingDigits) {
                clock.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, FanHome.CLOCK_SP);
                if (clock instanceof android.widget.TextClock) {
                    FanHome.padHomeClock((android.widget.TextClock) clock);
                }
            }
            if (thin != null) clock.setTypeface(thin);
        }
        TextView shadow = root.findViewById(R.id.dreamClockShadow);
        if (shadow != null) {
            shadow.setTextColor(DIGIT_SHADOW);
            shadow.setShadowLayer(0f, 0f, 0f, 0);
        }
        TextView hour = root.findViewById(R.id.dreamClockHour);
        if (hour != null) {
            hour.setTextColor(digitFill);
            hour.setShadowLayer(0f, 0f, 0f, 0);
            hour.setIncludeFontPadding(false);
            if (alfieDigits && !livingDigits) {
                hour.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, AlfieHome.CLOCK_LOCK_SP);
            }
            if (thin != null) hour.setTypeface(thin);
        }
        TextView minute = root.findViewById(R.id.dreamClockMinute);
        if (minute != null) {
            minute.setTextColor(digitFill);
            minute.setShadowLayer(0f, 0f, 0f, 0);
            minute.setIncludeFontPadding(false);
            if (alfieDigits && !livingDigits) {
                minute.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, AlfieHome.CLOCK_LOCK_SP);
            }
            if (thin != null) minute.setTypeface(thin);
        }
        TextView date = root.findViewById(R.id.dreamDate);
        if (date != null) {
            date.setIncludeFontPadding(false);
            if (livingDigits) {
                date.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, FanHome.DATE_SP);
            }
            if (light != null) date.setTypeface(light);
        }
        if (alfieDigits && !livingDigits) tightenAlfieTime(root);
    }
}
