package com.gathin.tvhome;

import android.content.Context;
import android.graphics.SurfaceTexture;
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
 * Fan / living video wallpaper. Cold start / standby wake / Home-rail replay: pure black,
 * play the profile's startup clip (Jarvis chime, or cats with AAC), then muted looping bed.
 * Living hard-cuts startup's last frame into the loop's first frame (no fade). Warm
 * app-switch / screensaver return: static frame immediately, then the muted loop.
 * Pause/stop always release the decoder. A daydream does not fire SCREEN_OFF, so return
 * rebinds a fresh Surface to the current TextureView and rebuilds the loop — it does
 * not replay startup. ClockDream on fan/living calls {@link #startMutedLoop()} so the
 * loop also plays inside the dream window. Default and Alfie never construct this.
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
    /** {@code adb shell am start -n com.gathin.tvhome/.MainActivity --ez jarvis_replay_startup true} */
    static final String EXTRA_REPLAY = "jarvis_replay_startup";

    /** First launch in this process still owes the 5s startup. Tests reset this. */
    static boolean processCold = true;
    /** Robolectric / unit tests: skip MediaPlayer, keep stage tracking. */
    static boolean skipCodec;

    /** Still / startup / loop ids plus whether startup's last frame cuts into the loop. */
    static final class Assets {
        final int still;
        final int startup;
        final int loop;
        final boolean cutToLoop;

        Assets(int still, int startup, int loop, boolean cutToLoop) {
            this.still = still;
            this.startup = startup;
            this.loop = loop;
            this.cutToLoop = cutToLoop;
        }

        static Assets jarvis() {
            return new Assets(R.drawable.jarvis_bg_clean, R.raw.jarvis_startup_tv,
                    R.raw.jarvis_bg_loop_tv, false);
        }

        static Assets cats() {
            return new Assets(R.drawable.cats_bg_clean, R.raw.cats_startup_tv,
                    R.raw.cats_bg_loop_tv, true);
        }

        static Assets forProfile(Context ctx) {
            return GlassProfile.isLiving(ctx) ? cats() : jarvis();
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

    private final Runnable blackTimeout = () -> {
        blackTimeoutArmed = false;
        if (showingBlack) {
            log("timeout-fallback");
            showStill();
            revealHud(true);
        }
    };

    private final Runnable hudReveal = () -> revealHud(false);

    JarvisBackdrop(FrameLayout root) {
        this(root, Assets.forProfile(root.getContext()));
    }

    JarvisBackdrop(FrameLayout root, Assets assets) {
        ctx = root.getContext();
        host = root;
        this.assets = assets;
        still = new ImageView(ctx);
        still.setId(R.id.jarvisStill);
        still.setScaleType(ImageView.ScaleType.CENTER_CROP);
        still.setImageResource(assets.still);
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
        showBlack();
    }

    /** Cold process: black + startup then loop. Warm: still + loop. Standby wake replays startup. */
    void onStart() {
        if (consumeStandbyReplay()) return;
        if (startupStillOwed()) {
            beginStartup();
            return;
        }
        if (startupQueued && player != null && !released) return;
        if (processCold) {
            processCold = false;
            beginStartup();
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
        beginStartup();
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
        beginStartup();
        return true;
    }

    private void beginStartup() {
        startupQueued = true;
        startupPending = true;
        startupCompleted = false;
        startupRenderedAt = 0;
        hideHud();
        showBlack();
        play(assets.startup, false);
        scheduleBlackTimeout();
        scheduleHudReveal();
    }

    void onResume() {
        if (consumeStandbyReplay()) return;
        if (startupStillOwed()) {
            beginStartup();
            return;
        }
        if (startupQueued && player != null && !released) return;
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
        boolean bound = rebindCurrentSurface();
        if (bound && player != null && !released) {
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
        log("loop-rebuild");
        showStill();
        play(assets.loop, true);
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
        SurfaceTexture st = null;
        try {
            st = video.getSurfaceTexture();
        } catch (RuntimeException ignored) {
        }
        if (st == null) {
            if (skipCodec) return surfaceReady;
            surfaceReady = false;
            return false;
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
            log("surface-rebind");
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
        handler.removeCallbacks(hudReveal);
        revealHud(true);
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
        still.setVisibility(View.VISIBLE);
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
        surfaceReady = true;
        log("surface-ready");
        if (pendingRaw != 0 && (player == null || released)) {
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
        if (!surfaceReady) {
            log("wait-surface " + name(raw));
            if (loop) showStill();
            return;
        }
        startPlayer(raw, loop);
    }

    private void startPlayer(int raw, boolean loop) {
        boolean keepFrame = assets.cutToLoop && loop && raw == assets.loop
                && (rendered || video.getAlpha() > 0.5f);
        lastKeptFrame = keepFrame;
        releasePlayerKeepingFrame(keepFrame);
        rendered = false;
        if (!keepFrame) video.setAlpha(0f);
        try {
            MediaPlayer mp = new MediaPlayer();
            player = mp;
            released = false;
            mp.setLooping(loop);
            float vol = (!loop && raw == assets.startup) ? 1f : 0f;
            lastVolume = vol;
            mp.setVolume(vol, vol);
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
                    log("prepared");
                    if (raw == assets.startup) cancelBlackTimeout();
                    p.start();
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
                log("complete");
                if (loop) {
                    handleLoopComplete();
                    return;
                }
                if (raw == assets.startup) {
                    completeStartup();
                    play(assets.loop, true);
                }
            });
            mp.setOnErrorListener((p, what, extra) -> {
                fallback("error " + what + "/" + extra);
                return true;
            });
            mp.prepareAsync();
        } catch (RuntimeException e) {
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
        log("rendering-start");
        if (playingRaw == assets.startup && startupRenderedAt == 0) {
            startupRenderedAt = SystemClock.elapsedRealtime();
        }
    }

    private void scheduleBlackTimeout() {
        handler.removeCallbacks(blackTimeout);
        blackTimeoutArmed = false;
        if (skipCodec) return;
        blackTimeoutArmed = true;
        handler.postDelayed(blackTimeout, BLACK_TIMEOUT_MS);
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
            p.seekTo(0);
            p.start();
            log("loop-restart");
            return true;
        } catch (RuntimeException e) {
            play(assets.loop, true);
            log("loop-rebuild");
            return false;
        }
    }

    private void attachSurface(SurfaceTexture texture) {
        releaseSurface();
        try {
            surface = new Surface(texture);
            surfaceReady = true;
            log("surface-ready");
            if (pendingRaw != 0 && (player == null || released) && !skipCodec) {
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

    private void releasePlayer() {
        releasePlayerKeepingFrame(false);
    }

    private void releasePlayerKeepingFrame(boolean keepFrame) {
        boolean keepStartup = startupStillOwed();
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
        revealHud(true);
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
        completeStartup();
        cancelBlackTimeout();
        releasePlayer();
        showStill();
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
