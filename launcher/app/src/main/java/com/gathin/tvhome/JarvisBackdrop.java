package com.gathin.tvhome;

import android.content.Context;
import android.graphics.Matrix;
import android.graphics.SurfaceTexture;
import android.graphics.drawable.ColorDrawable;
import android.media.AudioAttributes;
import android.media.AudioDeviceCallback;
import android.media.AudioDeviceInfo;
import android.media.AudioFocusRequest;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;
import android.view.Surface;
import android.view.TextureView;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;

/**
 * Fan / living / Alfie video wallpaper. Cold start / standby wake / Home-rail replay:
 * pure black, play the profile's startup clip (Jarvis chime, cats or city with AAC),
 * then muted looping bed. Profiles with {@link Assets#cutToLoop} hard-cut startup's
 * last frame into the loop's first frame (no fade). Warm app-switch / screensaver
 * return: static frame immediately, then the muted loop. Pause/stop always release
 * the decoder. A daydream does not fire SCREEN_OFF, so return rebinds a fresh Surface
 * to the current TextureView and rebuilds the loop — it does not replay startup.
 * ClockDream on fan/living/alfie calls {@link #startMutedLoop()} so the loop also
 * plays inside the dream window. Default never constructs this.
 *
 * TextureView stays {@link View#VISIBLE} (alpha 0 until the first decoded frame) so Android
 * attaches a SurfaceTexture. The still is always underneath as the fallback.
 */
final class JarvisBackdrop {

    static final int BLACK = 0xFF000000;
    static final String TAG = "JarvisBg";
    static final long BLACK_TIMEOUT_MS = 2500L;
    /** Startup counts as seen once this much of {@code jarvis_startup_tv} has actually rendered. */
    static final long MIN_STARTUP_RENDER_MS = 3000L;
    /** Reveal the home HUD around this far into startup, as the clip settles into the loop. */
    static final long HUD_REVEAL_MS = 3800L;
    static final long HUD_FADE_MS = 450L;
    /**
     * Cold boot only: wait this long for HDMI / ARC / eARC before starting the
     * unmuted clip. Inferred: ARC often attaches after Glass's process, so audio
     * started immediately is dropped. Measured: YouTube later plays through ARC.
     */
    static final long OUTPUT_WAIT_MS = 3500L;
    /** Living: stay black this long before treating a missing first frame as failure. */
    static final long STARTUP_FAIL_MS = 12_000L;
    /** Living: if setLooping never wraps, restart this long after duration. */
    static final long LOOP_END_SLACK_MS = 400L;
    /** Living: rebuild the loop if the playhead does not move for this long. */
    static final long LOOP_STALL_MS = 2500L;
    /** {@code adb shell am start -n com.gathin.tvhome/.MainActivity --ez jarvis_replay_startup true} */
    static final String EXTRA_REPLAY = "jarvis_replay_startup";

    /** First launch in this process still owes the 5s startup. Tests reset this. */
    static boolean processCold = true;
    /** Robolectric / unit tests: skip MediaPlayer, keep stage tracking. */
    static boolean skipCodec;

    /**
     * Still / startup / loop ids, whether startup's last frame cuts into the loop,
     * and an optional bottom-pivot crop (living cats 1.16; city and Jarvis stay 1).
     */
    static final class Assets {
        final int still;
        final int startup;
        final int loop;
        final boolean cutToLoop;
        final float cropScale;

        Assets(int still, int startup, int loop, boolean cutToLoop) {
            this(still, startup, loop, cutToLoop, 1f);
        }

        Assets(int still, int startup, int loop, boolean cutToLoop, float cropScale) {
            this.still = still;
            this.startup = startup;
            this.loop = loop;
            this.cutToLoop = cutToLoop;
            this.cropScale = cropScale;
        }

        static Assets jarvis() {
            return new Assets(R.drawable.jarvis_bg_clean, R.raw.jarvis_startup_tv,
                    R.raw.jarvis_bg_loop_tv, false, 1f);
        }

        static Assets cats() {
            return new Assets(R.drawable.cats_bg_clean, R.raw.cats_startup_tv,
                    R.raw.cats_bg_loop_tv, true, LIVING_VIDEO_SCALE);
        }

        static Assets city() {
            return new Assets(0, R.raw.city_startup_tv, R.raw.city_bg_loop_tv, true, 1f);
        }

        static Assets forProfile(Context ctx) {
            if (GlassProfile.isLiving(ctx)) return cats();
            if (GlassProfile.isAlfie(ctx)) return city();
            return jarvis();
        }
    }

    private final Context ctx;
    private final FrameLayout host;
    final Assets assets;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final View black;
    private final ImageView still;
    private final TextureView video;
    private MediaPlayer player;
    private Surface surface;
    private boolean surfaceReady;
    private int pendingRaw;
    private boolean pendingLoop;
    private boolean released = true;
    private boolean startupQueued;
    private boolean rendered;
    private boolean blackTimeoutArmed;
    /** True until startup has completed, or has rendered for {@link #MIN_STARTUP_RENDER_MS}. */
    boolean startupPending;
    boolean startupCompleted;
    long startupRenderedAt;

    String lastLog = "";
    int playingRaw;
    boolean showingStill;
    boolean showingBlack = true;
    float lastVolume;
    float lastStartupVolume;
    /** SCREEN_OFF while Home was up: next SCREEN_ON / onStart / onResume replays startup. */
    boolean pendingStandbyReplay;
    int startupPlays;
    boolean hudHidden;
    boolean hudRevealArmed;
    /** Tests: {@link #startPlayer} kept TextureView alpha across the startup→loop cut. */
    boolean lastKeptFrame;
    /** Tests / logcat: last {@code setLooping} passed to MediaPlayer. */
    boolean lastSetLooping;
    int surfaceRebindCount;
    String lastFocusResult = "none";
    boolean lastAudioTrack;
    long lastLoopDurationMs;
    int lastErrorWhat;
    int lastErrorExtra;
    /** Tests: {@link AudioAttributes#USAGE_MEDIA} on the last player. */
    int lastAudioUsage;
    int lastAudioContent;
    /** Always {@code none}: never {@code setPreferredDevice}. */
    String lastPreferredDevice = "none";
    boolean lastSetPreferredDevice;
    boolean preparedReady;
    boolean playbackStarted;
    /** Tests: living startup called prepareAsync before a Surface existed. */
    boolean preparedDuringBlack;
    /** Tests: {@link #rebindCurrentSurface} must not invent a Surface. */
    boolean blockSurfaceForTest;
    /**
     * Tests: override {@link AudioOutputs#hasHdmiOutput}. {@code null} queries
     * AudioManager. Existing unit tests set {@code true} so they do not wait.
     */
    static Boolean testHdmiPresent;
    boolean waitingForOutput;
    /** {@code none}/{@code skip}/{@code no-wait}/{@code ready}/{@code waiting}/{@code hdmi}/{@code timeout}. */
    String lastOutputWait = "none";
    boolean lastWillNotPauseWhenDucked;
    int lastFocusChange;
    /** Cold-process boot clip: wait for HDMI. Home-rail replay and app-switch do not. */
    boolean coldBootStartup;
    /** True once TextureView has a non-zero layout; {@link #maybeStartPrepared} waits for it. */
    boolean layoutReady;
    /** Living: dock / WatchNext bind after the startup clip so MStar is not fighting inflation. */
    private Runnable afterStartup;

    private AudioDeviceCallback outputCb;
    private final Runnable outputWaitTimeout = this::onOutputWaitTimeout;

    private AudioManager audio;
    private AudioFocusRequest focusRequest;
    private boolean focusHeld;
    private int loopPos;
    private long loopPosAt;

    private final Runnable blackTimeout = this::onBlackTimeout;
    private final Runnable loopWatchdog = this::onLoopWatchdog;
    private final Runnable loopStall = this::onLoopStall;

    private final Runnable hudReveal = () -> revealHud(false);

    JarvisBackdrop(FrameLayout root) {
        this(root, Assets.forProfile(root.getContext()));
    }

    JarvisBackdrop(FrameLayout root, Assets assets) {
        ctx = root.getContext();
        host = root;
        this.assets = assets;
        try {
            audio = (AudioManager) ctx.getSystemService(Context.AUDIO_SERVICE);
        } catch (RuntimeException ignored) {
            audio = null;
        }
        still = new ImageView(ctx);
        still.setId(R.id.jarvisStill);
        still.setScaleType(ImageView.ScaleType.CENTER_CROP);
        if (assets.still != 0) still.setImageResource(assets.still);
        else still.setImageDrawable(new ColorDrawable(BLACK));
        still.setVisibility(View.VISIBLE);
        still.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        video = new TextureView(ctx);
        video.setId(R.id.jarvisVideo);
        video.setOpaque(false);
        video.setAlpha(0f);
        video.setVisibility(View.VISIBLE);
        video.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        video.setSurfaceTextureListener(new TextureView.SurfaceTextureListener() {
            @Override
            public void onSurfaceTextureAvailable(SurfaceTexture texture, int w, int h) {
                attachSurface(texture);
            }

            @Override
            public void onSurfaceTextureSizeChanged(SurfaceTexture texture, int w, int h) {
                if (w > 0 && h > 0) {
                    layoutReady = true;
                    maybeStartPrepared();
                }
            }

            @Override
            public boolean onSurfaceTextureDestroyed(SurfaceTexture texture) {
                surfaceReady = false;
                releaseSurface();
                return true;
            }

            @Override
            public void onSurfaceTextureUpdated(SurfaceTexture texture) {
                if (player != null && !released && !rendered) onRendered();
            }
        });
        black = new View(ctx);
        black.setId(R.id.jarvisBlack);
        black.setBackgroundColor(BLACK);
        black.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
        // 0 still, 1 video, 2 black overlay — under SkyView / homeContent.
        root.addView(still, 0, lp);
        root.addView(video, 1, lp);
        root.addView(black, 2, lp);
        video.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
            if (v.getWidth() > 0 && v.getHeight() > 0) {
                layoutReady = true;
                if (assets.cropScale > 1.001f) applyLivingCrop();
                maybeStartPrepared();
            }
        });
        if (assets.cropScale > 1.001f) {
            still.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> applyLivingCrop());
        }
        log("init profile=" + GlassProfile.get(ctx)
                + " still=" + assets.still
                + " startup=" + assets.startup
                + " loop=" + assets.loop
                + " cut=" + (assets.cutToLoop ? 1 : 0));
        showBlack();
    }

    /**
     * Living cats: scale from the bottom so faces sit higher and the tile band
     * covers cropped couch, not muzzles. The matrix is in view pixels after the
     * clip is fitted, so 720p and 1080p loops crop the same. Fan Jarvis and Alfie
     * city stay untransformed ({@link Assets#cropScale} 1).
     */
    static final float LIVING_VIDEO_SCALE = 1.16f;

    void applyLivingCrop() {
        float scale = assets.cropScale;
        if (scale <= 1.001f) return;
        int w = video.getWidth();
        int h = video.getHeight();
        if (w <= 0 || h <= 0) return;
        Matrix m = new Matrix();
        m.setScale(scale, scale, w / 2f, h);
        video.setTransform(m);
        still.setScaleType(ImageView.ScaleType.MATRIX);
        still.setImageMatrix(m);
    }

    /** Cold process: black + startup then loop. Warm: still + loop. Standby wake replays startup. */
    void onStart() {
        if (consumeStandbyReplay()) return;
        if (startupStillOwed()) {
            beginStartup(coldBootStartup);
            return;
        }
        if (startupQueued && player != null && !released) return;
        if (loopInFlight()) {
            log("loop-inflight");
            return;
        }
        if (processCold) {
            processCold = false;
            beginStartup(true);
        } else {
            ensureLoopPlaying();
        }
    }

    /**
     * Replay the 5s startup + chime. Triggered by {@link #EXTRA_REPLAY}, tapping the
     * Home icon on the left rail while already on Home, or waking from standby.
     */
    void replayStartup() {
        pendingStandbyReplay = false;
        processCold = false;
        beginStartup(false);
    }

    void onScreenOff() {
        pendingStandbyReplay = true;
        log("screen-off");
    }

    /** {@code started} is true when Glass is already in front (SCREEN_ON without a stop). */
    void onScreenOn(boolean started) {
        log("screen-on");
        if (started) consumeStandbyReplay();
    }

    boolean consumeStandbyReplay() {
        if (!pendingStandbyReplay) return false;
        pendingStandbyReplay = false;
        log("standby-wake");
        beginStartup(false);
        return true;
    }

    /**
     * @param waitOutput cold-process boot only: prepare during black, then {@code start()}
     *                   once HDMI-ARC is listed (or {@link #OUTPUT_WAIT_MS} elapses).
     *                   Home-rail replay, standby wake and app-switch pass {@code false}.
     */
    private void beginStartup(boolean waitOutput) {
        coldBootStartup = waitOutput;
        cancelOutputWait();
        startupQueued = true;
        startupPending = true;
        startupCompleted = false;
        startupRenderedAt = 0;
        hideHud();
        showBlack();
        log("startup-start raw=" + assets.startup + " waitOutput=" + (waitOutput ? 1 : 0));
        play(assets.startup, false);
        if (skipCodec) {
            lastOutputWait = "skip";
            waitingForOutput = false;
            return;
        }
        if (waitOutput && !hdmiOutputReady()) {
            armOutputWait();
        } else {
            lastOutputWait = waitOutput ? "ready" : "no-wait";
            waitingForOutput = false;
            scheduleBlackTimeout();
        }
        // Living: HUD clock starts at the first decoded frame so inflation does not
        // race MStar. Fan keeps the old beginStartup timer.
        if (!assets.cutToLoop) scheduleHudReveal();
    }

    void onResume() {
        if (consumeStandbyReplay()) return;
        if (startupStillOwed()) {
            beginStartup(coldBootStartup);
            return;
        }
        if (startupQueued && player != null && !released) return;
        if (loopInFlight()) {
            log("loop-inflight");
            return;
        }
        ensureLoopPlaying();
    }

    /**
     * Screensaver / app-switch return: if the loop player and the live SurfaceTexture are
     * still valid, {@code start()} again. Otherwise wrap a fresh Surface around the current
     * TextureView and rebuild the muted loop. Never replays startup.
     */
    void ensureLoopPlaying() {
        startupQueued = false;
        revealHud(true);
        if (player != null && !released) {
            boolean bound = rebindCurrentSurface();
            if (bound) {
                try {
                    if (!skipCodec && !player.isPlaying()) player.start();
                    playingRaw = assets.loop;
                    pendingRaw = playingRaw;
                    pendingLoop = true;
                    log("loop-resume");
                    return;
                } catch (RuntimeException e) {
                    log("loop-resume-fail");
                }
            }
        }
        log("loop-rebuild");
        showStill();
        play(assets.loop, true);
    }

    boolean loopInFlight() {
        return player != null && !released && pendingRaw == assets.loop;
    }

    /**
     * ClockDream / ClockActivity: muted ambient loop only. Never startup, never HUD hide.
     * Still is shown until the first decoded frame (or forever if the decoder fails).
     */
    void startMutedLoop() {
        startupQueued = false;
        showStill();
        play(assets.loop, true);
    }

    /**
     * MediaPlayer bound to a Surface whose producer was paused (player released, TextureView
     * kept) will start without ever rendering. Always wrap a new Surface around the live ST.
     */
    boolean rebindCurrentSurface() {
        surfaceRebindCount++;
        if (blockSurfaceForTest) {
            surfaceReady = false;
            return false;
        }
        SurfaceTexture st = null;
        try {
            st = video.getSurfaceTexture();
        } catch (RuntimeException ignored) {
        }
        if (st == null) {
            return surfaceReady;
        }
        if (player != null && !released) {
            try {
                player.setSurface(null);
            } catch (RuntimeException ignored) {
            }
        }
        releaseSurface();
        try {
            surface = new Surface(st);
            surfaceReady = true;
            log("surface-rebind n=" + surfaceRebindCount);
            if (player != null && !released) {
                player.setSurface(surface);
            }
            return true;
        } catch (RuntimeException e) {
            surfaceReady = false;
            return false;
        }
    }

    void onPause() {
        releasePlayer();
    }

    void onStop() {
        releasePlayer();
    }

    void close() {
        cancelBlackTimeout();
        cancelOutputWait();
        cancelLoopWatchdogs();
        handler.removeCallbacks(hudReveal);
        revealHud(true);
        abandonStartupFocus();
        releasePlayer();
        releaseSurface();
    }

    void showStill() {
        showingStill = true;
        showingBlack = false;
        still.setVisibility(View.VISIBLE);
        black.setVisibility(View.GONE);
        video.setVisibility(View.VISIBLE);
        if (!rendered) video.setAlpha(0f);
        log("still");
    }

    void showBlack() {
        showingStill = false;
        showingBlack = true;
        rendered = false;
        // Living: never flash the cats poster before the startup clip. Fan keeps the
        // Jarvis still under the black overlay as before.
        still.setVisibility(assets.cutToLoop ? View.INVISIBLE : View.VISIBLE);
        black.setVisibility(View.VISIBLE);
        black.setBackgroundColor(BLACK);
        video.setVisibility(View.VISIBLE);
        video.setAlpha(0f);
        log("black");
    }

    boolean playerReleased() {
        return released || player == null;
    }

    /** Tests: pretend TextureView kept its SurfaceTexture across pause/stop. */
    void setSurfaceReadyForTest(boolean ready) {
        surfaceReady = ready;
        blockSurfaceForTest = !ready;
    }

    boolean surfaceIsReady() {
        return surfaceReady;
    }

    /**
     * Tests: a live (unprepared) player so {@link #ensureLoopPlaying} can take the resume
     * branch without a real decoder.
     */
    void attachLivePlayerForTest() {
        if (player != null && !released) {
            try {
                player.release();
            } catch (RuntimeException ignored) {
            }
        }
        player = new MediaPlayer();
        released = false;
        playingRaw = assets.loop;
        pendingRaw = playingRaw;
        pendingLoop = true;
    }

    /** Tests: SurfaceTexture became available after a wait-surface. */
    void offerSurfaceForTest() {
        blockSurfaceForTest = false;
        surfaceReady = true;
        log("surface-ready");
        if (player != null && !released && preparedReady) {
            maybeStartPrepared();
        } else if (pendingRaw != 0 && (player == null || released)) {
            play(pendingRaw, pendingLoop);
        }
    }

    float videoAlpha() {
        return video.getAlpha();
    }

    private void play(int raw, boolean loop) {
        pendingRaw = raw;
        pendingLoop = loop;
        playingRaw = raw;
        lastVolume = (!loop && raw == assets.startup) ? 1f : 0f;
        if (raw == assets.startup) {
            lastStartupVolume = lastVolume;
            startupPlays++;
        }
        if (skipCodec) {
            lastSetLooping = loop && !assets.cutToLoop;
            log("skip " + name(raw) + (loop ? " loop" : "") + " vol=" + lastVolume);
            released = true;
            cancelBlackTimeout();
            if (raw == assets.startup) {
                completeStartup();
                play(assets.loop, true);
            } else if (loop) {
                showStill();
            }
            return;
        }
        rebindCurrentSurface();
        // Startup: prepare during black even before TextureView has a Surface, so
        // MStar is not still configuring when the first frame should show. Shared
        // with fan: bedroom .25 also lags when the decoder races boot.
        boolean prepareInBlack = !loop && raw == assets.startup;
        if (!surfaceReady && !prepareInBlack) {
            log("wait-surface " + name(raw));
            if (loop && !showingBlack) showStill();
            return;
        }
        if (!surfaceReady) {
            preparedDuringBlack = true;
            log("prepare-during-black " + name(raw));
        }
        startPlayer(raw, loop);
    }

    private void startPlayer(int raw, boolean loop) {
        boolean keepFrame = assets.cutToLoop && loop && raw == assets.loop
                && (rendered || video.getAlpha() > 0.5f);
        lastKeptFrame = keepFrame;
        releasePlayerKeepingFrame(keepFrame);
        rendered = false;
        preparedReady = false;
        playbackStarted = false;
        if (!keepFrame) video.setAlpha(0f);
        try {
            MediaPlayer mp = new MediaPlayer();
            player = mp;
            released = false;
            boolean nativeLoop = loop && !assets.cutToLoop;
            lastSetLooping = nativeLoop;
            mp.setLooping(nativeLoop);
            try {
                mp.setVideoScalingMode(MediaPlayer.VIDEO_SCALING_MODE_SCALE_TO_FIT_WITH_CROPPING);
            } catch (RuntimeException ignored) {
            }
            applyAudio(mp, raw, loop);
            try {
                android.content.res.AssetFileDescriptor afd = ctx.getResources().openRawResourceFd(raw);
                if (afd == null) {
                    fallback("no-fd " + name(raw));
                    return;
                }
                mp.setDataSource(afd.getFileDescriptor(), afd.getStartOffset(), afd.getLength());
                afd.close();
            } catch (RuntimeException | java.io.IOException e) {
                fallback("source " + e.getClass().getSimpleName());
                return;
            }
            if (surface != null) {
                try {
                    mp.setSurface(surface);
                } catch (IllegalStateException e) {
                    fallback("surface");
                    return;
                }
            }
            mp.setOnPreparedListener(p -> {
                try {
                    if (p != player) return;
                    preparedReady = true;
                    lastAudioTrack = hasAudioTrack(p);
                    log("prepared " + name(raw)
                            + (loop ? " loop" : "")
                            + " vol=" + lastVolume
                            + " focus=" + lastFocusResult
                            + " track=" + (lastAudioTrack ? 1 : 0)
                            + " setLooping=" + (lastSetLooping ? 1 : 0)
                            + " preferred=" + lastPreferredDevice);
                    if (raw == assets.startup) cancelBlackTimeout();
                    if (loop) {
                        try {
                            lastLoopDurationMs = p.getDuration();
                        } catch (RuntimeException ignored) {
                            lastLoopDurationMs = 0;
                        }
                        log("loop-prepare dur=" + lastLoopDurationMs);
                    }
                    maybeStartPrepared();
                } catch (IllegalStateException e) {
                    fallback("start");
                }
            });
            mp.setOnInfoListener((p, what, extra) -> {
                if (p != player) return false;
                if (what == MediaPlayer.MEDIA_INFO_VIDEO_RENDERING_START) onRendered();
                return false;
            });
            mp.setOnCompletionListener(p -> {
                if (p != player) return;
                log("complete " + name(raw));
                if (loop) {
                    handleLoopComplete();
                    return;
                }
                if (raw == assets.startup) {
                    if (!rendered && !surfaceReady) {
                        log("complete-wait-surface");
                        return;
                    }
                    completeStartup();
                    play(assets.loop, true);
                }
            });
            mp.setOnErrorListener((p, what, extra) -> {
                lastErrorWhat = what;
                lastErrorExtra = extra;
                if (raw == assets.startup && !surfaceReady) {
                    log("prepare-retry-surface " + what + "/" + extra);
                    return true;
                }
                fallback("error " + what + "/" + extra);
                return true;
            });
            log("prepare-async " + name(raw) + (surfaceReady ? "" : " nosurface"));
            mp.prepareAsync();
        } catch (RuntimeException e) {
            if (raw == assets.startup && !surfaceReady) {
                log("prepare-retry-surface create");
                return;
            }
            fallback("create " + e.getClass().getSimpleName());
        }
    }

    private void onRendered() {
        if (rendered) return;
        rendered = true;
        cancelBlackTimeout();
        video.setVisibility(View.VISIBLE);
        video.setAlpha(1f);
        black.setVisibility(View.GONE);
        showingBlack = false;
        showingStill = false;
        log(playingRaw == assets.startup ? "rendering-start startup"
                : playingRaw == assets.loop ? "rendering-start loop"
                : "rendering-start");
        if (playingRaw == assets.startup && startupRenderedAt == 0) {
            startupRenderedAt = SystemClock.elapsedRealtime();
            if (assets.cutToLoop) scheduleHudReveal();
        }
        if (playingRaw == assets.loop && assets.cutToLoop) {
            loopPos = 0;
            loopPosAt = SystemClock.elapsedRealtime();
            log("loop-first-frame");
        }
    }

    private void scheduleBlackTimeout() {
        handler.removeCallbacks(blackTimeout);
        blackTimeoutArmed = false;
        if (skipCodec) return;
        blackTimeoutArmed = true;
        long wait = assets.cutToLoop ? STARTUP_FAIL_MS : BLACK_TIMEOUT_MS;
        handler.postDelayed(blackTimeout, wait);
    }

    private void onBlackTimeout() {
        blackTimeoutArmed = false;
        if (!showingBlack) return;
        if (waitingForOutput) {
            log("timeout-keep-black output-wait");
            return;
        }
        if (assets.cutToLoop && startupPending) {
            log("timeout-keep-black");
            fallback("startup-timeout");
            return;
        }
        log("timeout-fallback");
        showStill();
        revealHud(true);
    }

    boolean blackTimeoutPending() {
        return blackTimeoutArmed;
    }

    void cancelBlackTimeout() {
        blackTimeoutArmed = false;
        handler.removeCallbacks(blackTimeout);
    }

    /** Loop EOF fallback: seek 0 + start, or rebuild the muted loop player. */
    boolean handleLoopComplete() {
        MediaPlayer p = player;
        if (p == null) {
            play(assets.loop, true);
            log("loop-rebuild");
            return false;
        }
        try {
            int pos = 0;
            try {
                pos = p.getCurrentPosition();
            } catch (RuntimeException ignored) {
            }
            if (pos < 400 && rendered) {
                log("loop-stuck-start pos=" + pos);
                play(assets.loop, true);
                return false;
            }
            p.seekTo(0);
            p.start();
            loopPos = 0;
            loopPosAt = SystemClock.elapsedRealtime();
            if (assets.cutToLoop) scheduleLoopWatchdog(p);
            log("loop-restart");
            return true;
        } catch (RuntimeException e) {
            play(assets.loop, true);
            log("loop-rebuild");
            return false;
        }
    }

    /**
     * Start only when both prepared and a live Surface exist, so living startup can
     * decode during black and show the first frame without a stall.
     */
    private void maybeStartPrepared() {
        MediaPlayer p = player;
        if (p == null || released || !preparedReady || playbackStarted) return;
        if (waitingForOutput) {
            log("prepared-wait-output " + name(playingRaw));
            return;
        }
        if (!surfaceReady || surface == null) {
            log("prepared-wait-surface " + name(playingRaw));
            return;
        }
        if (!layoutReady && (video.getWidth() <= 0 || video.getHeight() <= 0)) {
            log("prepared-wait-layout " + name(playingRaw));
            return;
        }
        layoutReady = true;
        try {
            p.setSurface(surface);
            if (!pendingLoop && playingRaw == assets.startup) {
                lastFocusResult = requestStartupFocus(mediaAttrs());
            }
            p.start();
            playbackStarted = true;
            log(pendingLoop ? "loop-start" : "startup-playing"
                    + " vol=" + lastVolume
                    + " focus=" + lastFocusResult
                    + " output=" + lastOutputWait);
            if (!pendingLoop && playingRaw == assets.startup && !blackTimeoutArmed) {
                scheduleBlackTimeout();
            }
            if (pendingLoop && assets.cutToLoop) {
                scheduleLoopWatchdog(p);
                scheduleLoopStall();
            }
        } catch (IllegalStateException e) {
            fallback("start");
        }
    }

    boolean hdmiOutputReady() {
        if (testHdmiPresent != null) return testHdmiPresent;
        return AudioOutputs.hasHdmiOutput(audio);
    }

    boolean outputWaitPending() {
        return waitingForOutput;
    }

    /** Tests: HDMI-ARC attached while the cold-boot wait is armed. */
    void notifyHdmiForTest() {
        testHdmiPresent = true;
        onOutputsChanged();
    }

    void fireOutputWaitTimeoutForTest() {
        onOutputWaitTimeout();
    }

    private void armOutputWait() {
        waitingForOutput = true;
        lastOutputWait = "waiting";
        log("output-wait devices=" + AudioOutputs.describeOutputs(audio));
        handler.removeCallbacks(outputWaitTimeout);
        handler.postDelayed(outputWaitTimeout, OUTPUT_WAIT_MS);
        if (audio == null || outputCb != null) return;
        try {
            outputCb = new AudioDeviceCallback() {
                @Override
                public void onAudioDevicesAdded(AudioDeviceInfo[] added) {
                    onOutputsChanged();
                }

                @Override
                public void onAudioDevicesRemoved(AudioDeviceInfo[] removed) {
                }
            };
            audio.registerAudioDeviceCallback(outputCb, handler);
        } catch (RuntimeException e) {
            log("output-cb-fail");
        }
    }

    private void onOutputsChanged() {
        if (!waitingForOutput) return;
        if (!hdmiOutputReady()) return;
        lastOutputWait = "hdmi";
        log("output-hdmi devices=" + AudioOutputs.describeOutputs(audio));
        waitingForOutput = false;
        handler.removeCallbacks(outputWaitTimeout);
        unregisterOutputCb();
        scheduleBlackTimeout();
        maybeStartPrepared();
    }

    private void onOutputWaitTimeout() {
        if (!waitingForOutput) return;
        lastOutputWait = "timeout";
        waitingForOutput = false;
        handler.removeCallbacks(outputWaitTimeout);
        unregisterOutputCb();
        log("output-timeout devices=" + AudioOutputs.describeOutputs(audio));
        scheduleBlackTimeout();
        maybeStartPrepared();
    }

    private void cancelOutputWait() {
        waitingForOutput = false;
        handler.removeCallbacks(outputWaitTimeout);
        unregisterOutputCb();
    }

    private void unregisterOutputCb() {
        AudioDeviceCallback cb = outputCb;
        outputCb = null;
        if (cb == null || audio == null) return;
        try {
            audio.unregisterAudioDeviceCallback(cb);
        } catch (RuntimeException ignored) {
        }
    }

    private void attachSurface(SurfaceTexture texture) {
        if (blockSurfaceForTest) return;
        releaseSurface();
        try {
            surface = new Surface(texture);
            surfaceReady = true;
            log("surface-ready");
            if (player != null && !released && preparedReady) {
                maybeStartPrepared();
            } else if (pendingRaw != 0 && (player == null || released) && !skipCodec) {
                startPlayer(pendingRaw, pendingLoop);
            }
        } catch (RuntimeException e) {
            surfaceReady = false;
            fallback("attach");
        }
    }

    void playCutToLoopForTest() {
        video.setAlpha(1f);
        rendered = true;
        playingRaw = assets.loop;
        pendingRaw = assets.loop;
        pendingLoop = true;
        startPlayer(assets.loop, true);
    }

    /** Tests: the living duration watchdog that MStar never fires via onCompletion. */
    void fireLoopWatchdogForTest() {
        onLoopWatchdog();
    }

    private void releasePlayer() {
        releasePlayerKeepingFrame(false);
    }

    private void releasePlayerKeepingFrame(boolean keepFrame) {
        boolean keepStartup = startupStillOwed();
        cancelLoopWatchdogs();
        preparedReady = false;
        playbackStarted = false;
        if (!keepFrame) {
            rendered = false;
            video.setAlpha(0f);
        }
        MediaPlayer mp = player;
        player = null;
        released = true;
        if (mp == null) {
            if (keepStartup) keepStartupAcrossRelease();
            return;
        }
        try {
            mp.setOnPreparedListener(null);
            mp.setOnCompletionListener(null);
            mp.setOnErrorListener(null);
            mp.setOnInfoListener(null);
        } catch (RuntimeException ignored) {
        }
        try {
            mp.stop();
        } catch (RuntimeException ignored) {
        }
        try {
            mp.reset();
        } catch (RuntimeException ignored) {
        }
        try {
            mp.setSurface(null);
        } catch (RuntimeException ignored) {
        }
        try {
            mp.release();
        } catch (RuntimeException ignored) {
        }
        log("release");
        if (keepStartup) keepStartupAcrossRelease();
    }

    /**
     * PRISM+ standby wake fires {@code onPause}/{@code onStop} 12–550ms into startup. Keep the
     * debt so the next {@code onResume} replays {@code jarvis_startup_tv} from the start instead
     * of jumping to the muted loop.
     */
    private void keepStartupAcrossRelease() {
        startupPending = true;
        startupCompleted = false;
        startupQueued = false;
        log("release-keep-startup");
    }

    /** True while the 5s boot clip still has not finished or rendered for 3s. */
    boolean startupStillOwed() {
        if (startupCompleted) return false;
        if (!startupPending) return false;
        if (startupRenderedAt == 0) return true;
        return SystemClock.elapsedRealtime() - startupRenderedAt < MIN_STARTUP_RENDER_MS;
    }

    void completeStartup() {
        startupPending = false;
        startupCompleted = true;
        startupQueued = false;
        log("startup-complete");
        revealHud(true);
        Runnable r = afterStartup;
        afterStartup = null;
        if (r != null) {
            try {
                r.run();
            } catch (RuntimeException ignored) {
            }
        }
    }

    /**
     * Living Home defers dock / WatchNext inflation until the startup clip ends.
     * Fan, tests ({@link #skipCodec}) and already-complete startups run {@code r} now.
     */
    void runAfterStartup(Runnable r) {
        if (r == null) return;
        if (startupCompleted || skipCodec || !assets.cutToLoop) {
            r.run();
            return;
        }
        afterStartup = r;
    }

    void hideHud() {
        hudHidden = true;
        FanHome.hideHud(host);
        log("hud-hide");
    }

    void scheduleHudReveal() {
        handler.removeCallbacks(hudReveal);
        hudRevealArmed = false;
        if (skipCodec) return;
        hudRevealArmed = true;
        handler.postDelayed(hudReveal, HUD_REVEAL_MS);
    }

    /** Tests and error fallback: show the HUD now. {@code immediate} skips the 450ms fade. */
    void revealHud(boolean immediate) {
        hudRevealArmed = false;
        handler.removeCallbacks(hudReveal);
        hudHidden = false;
        FanHome.revealHud(host, !immediate && !skipCodec);
        log(immediate || skipCodec ? "hud-show" : "hud-fade");
    }

    boolean hudRevealPending() {
        return hudRevealArmed;
    }

    private void releaseSurface() {
        Surface s = surface;
        surface = null;
        if (s == null) return;
        try {
            s.release();
        } catch (RuntimeException ignored) {
        }
    }

    private void fallback(String why) {
        log("fallback " + why);
        if (showingBlack && startupPending && !rendered) {
            log("fallback-keep-black " + why);
            return;
        }
        completeStartup();
        cancelBlackTimeout();
        cancelLoopWatchdogs();
        abandonStartupFocus();
        releasePlayer();
        showStill();
    }

    private void applyAudio(MediaPlayer mp, int raw, boolean loop) {
        AudioAttributes attrs = mediaAttrs();
        lastAudioUsage = AudioAttributes.USAGE_MEDIA;
        lastAudioContent = AudioAttributes.CONTENT_TYPE_MOVIE;
        lastPreferredDevice = "none";
        lastSetPreferredDevice = false;
        try {
            mp.setAudioAttributes(attrs);
        } catch (RuntimeException ignored) {
        }
        // Never setPreferredDevice / setCommunicationDevice: HDMI-ARC / the soundbar
        // is the system default output and must stay that way.
        float vol = (!loop && raw == assets.startup) ? 1f : 0f;
        lastVolume = vol;
        try {
            mp.setVolume(vol, vol);
        } catch (RuntimeException ignored) {
        }
        if (loop || raw != assets.startup) {
            abandonStartupFocus();
            if (loop) lastFocusResult = "none";
        } else if (!waitingForOutput) {
            lastFocusResult = requestStartupFocus(attrs);
        }
        log("audio vol=" + lastVolume + " focus=" + lastFocusResult
                + " stream=music preferred=" + lastPreferredDevice
                + " clip=" + name(raw));
    }

    private static AudioAttributes mediaAttrs() {
        return new AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_MOVIE)
                .setLegacyStreamType(AudioManager.STREAM_MUSIC)
                .build();
    }

    private String requestStartupFocus(AudioAttributes attrs) {
        if (audio == null) {
            lastFocusResult = "no-am";
            return lastFocusResult;
        }
        abandonStartupFocus();
        try {
            lastWillNotPauseWhenDucked = true;
            focusRequest = new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                    .setAudioAttributes(attrs)
                    .setOnAudioFocusChangeListener(this::onStartupFocusChange)
                    .build();
            int r = audio.requestAudioFocus(focusRequest);
            focusHeld = r == AudioManager.AUDIOFOCUS_REQUEST_GRANTED;
            lastFocusResult = focusHeld ? "granted" : "denied:" + r;
        } catch (RuntimeException e) {
            focusHeld = false;
            lastFocusResult = "error";
        }
        return lastFocusResult;
    }

    /**
     * Startup is USAGE_MEDIA at volume 1. Ignore duck; restore 1.0 on GAIN.
     * Never mute on LOSS — the clip is short and ARC may steal then return.
     */
    private void onStartupFocusChange(int focus) {
        lastFocusChange = focus;
        if (focus == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK) {
            log("focus-duck-ignored");
            return;
        }
        if (focus == AudioManager.AUDIOFOCUS_GAIN) {
            focusHeld = true;
            if (player != null && !released && playingRaw == assets.startup && !pendingLoop) {
                try {
                    player.setVolume(1f, 1f);
                    lastVolume = 1f;
                } catch (RuntimeException ignored) {
                }
            }
            log("focus-gain vol=" + lastVolume);
            return;
        }
        log("focus-loss " + focus);
    }

    private void abandonStartupFocus() {
        if (!focusHeld && focusRequest == null) return;
        try {
            if (audio != null && focusRequest != null) {
                audio.abandonAudioFocusRequest(focusRequest);
            }
        } catch (RuntimeException ignored) {
        }
        focusRequest = null;
        focusHeld = false;
    }

    private static boolean hasAudioTrack(MediaPlayer mp) {
        try {
            MediaPlayer.TrackInfo[] tracks = mp.getTrackInfo();
            if (tracks == null) return false;
            for (MediaPlayer.TrackInfo t : tracks) {
                if (t != null && t.getTrackType() == MediaPlayer.TrackInfo.MEDIA_TRACK_TYPE_AUDIO) {
                    return true;
                }
            }
        } catch (RuntimeException ignored) {
        }
        return false;
    }

    private void scheduleLoopWatchdog(MediaPlayer mp) {
        handler.removeCallbacks(loopWatchdog);
        if (!assets.cutToLoop || skipCodec) return;
        long dur = lastLoopDurationMs;
        if (dur <= 0 && mp != null) {
            try {
                dur = mp.getDuration();
                lastLoopDurationMs = dur;
            } catch (RuntimeException ignored) {
            }
        }
        long delay = dur > 0 ? dur + LOOP_END_SLACK_MS : 10_000L;
        handler.postDelayed(loopWatchdog, delay);
        log("loop-watchdog ms=" + delay);
    }

    private void scheduleLoopStall() {
        handler.removeCallbacks(loopStall);
        if (!assets.cutToLoop || skipCodec) return;
        loopPos = -1;
        loopPosAt = SystemClock.elapsedRealtime();
        handler.postDelayed(loopStall, 1000);
    }

    private void onLoopWatchdog() {
        if (!assets.cutToLoop) return;
        if (player == null || released || playingRaw != assets.loop) return;
        log("loop-watchdog-fire");
        handleLoopComplete();
    }

    private void onLoopStall() {
        if (!assets.cutToLoop) return;
        if (player == null || released || playingRaw != assets.loop) return;
        int pos = 0;
        try {
            pos = player.getCurrentPosition();
        } catch (RuntimeException ignored) {
        }
        if (rendered && loopPos >= 0 && pos == loopPos
                && SystemClock.elapsedRealtime() - loopPosAt >= LOOP_STALL_MS) {
            log("loop-stall pos=" + pos);
            handleLoopComplete();
            return;
        }
        if (pos != loopPos) {
            loopPos = pos;
            loopPosAt = SystemClock.elapsedRealtime();
        }
        handler.postDelayed(loopStall, 1000);
    }

    private void cancelLoopWatchdogs() {
        handler.removeCallbacks(loopWatchdog);
        handler.removeCallbacks(loopStall);
    }

    private void log(String line) {
        lastLog = line;
        try {
            Log.i(TAG, line);
        } catch (RuntimeException ignored) {
        }
    }

    private String name(int raw) {
        if (raw == assets.startup) return "startup";
        if (raw == assets.loop) return "loop";
        return String.valueOf(raw);
    }
}
