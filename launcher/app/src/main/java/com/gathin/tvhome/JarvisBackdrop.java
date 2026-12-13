package com.gathin.tvhome;

import android.content.Context;
import android.graphics.SurfaceTexture;
import android.media.MediaPlayer;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.Surface;
import android.view.TextureView;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;

/**
 * Fan-only Jarvis video wallpaper. Cold start: pure black overlay, play muted startup once,
 * then loop the ambient bed. Warm return: static frame immediately, then the loop.
 * Pause/stop always release the decoder. Default and Alfie never construct this.
 *
 * TextureView stays {@link View#VISIBLE} (alpha 0 until the first decoded frame) so Android
 * attaches a SurfaceTexture. The still PNG is always underneath as the fallback.
 */
final class JarvisBackdrop {

    static final int BLACK = 0xFF000000;
    static final String TAG = "JarvisBg";
    static final long BLACK_TIMEOUT_MS = 2500L;

    /** First launch in this process still owes the 5s startup. Tests reset this. */
    static boolean processCold = true;
    /** Robolectric / unit tests: skip MediaPlayer, keep stage tracking. */
    static boolean skipCodec;

    private final Context ctx;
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

    String lastLog = "";
    int playingRaw;
    boolean showingStill;
    boolean showingBlack = true;

    private final Runnable blackTimeout = () -> {
        if (showingBlack) {
            log("timeout-fallback");
            showStill();
        }
    };

    JarvisBackdrop(FrameLayout root) {
        ctx = root.getContext();
        still = new ImageView(ctx);
        still.setId(R.id.jarvisStill);
        still.setScaleType(ImageView.ScaleType.CENTER_CROP);
        still.setImageResource(R.drawable.jarvis_bg_clean);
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

    /** Cold process: black + startup then loop. Warm: still + loop. */
    void onStart() {
        if (processCold) {
            processCold = false;
            startupQueued = true;
            showBlack();
            play(R.raw.jarvis_startup_tv, false);
            scheduleBlackTimeout();
        } else {
            startupQueued = false;
            showStill();
            play(R.raw.jarvis_bg_loop_tv, true);
        }
    }

    void onResume() {
        if (startupQueued) return;
        if (player == null || released) {
            showStill();
            play(R.raw.jarvis_bg_loop_tv, true);
        }
    }

    void onPause() {
        releasePlayer();
    }

    void onStop() {
        releasePlayer();
    }

    void close() {
        handler.removeCallbacks(blackTimeout);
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

    float videoAlpha() {
        return video.getAlpha();
    }

    private void play(int raw, boolean loop) {
        pendingRaw = raw;
        pendingLoop = loop;
        playingRaw = raw;
        if (skipCodec) {
            log("skip " + name(raw) + (loop ? " loop" : ""));
            released = true;
            handler.removeCallbacks(blackTimeout);
            if (raw == R.raw.jarvis_startup_tv) {
                startupQueued = false;
                play(R.raw.jarvis_bg_loop_tv, true);
            } else if (loop) {
                showStill();
            }
            return;
        }
        if (!surfaceReady) {
            log("wait-surface " + name(raw));
            if (loop) showStill();
            return;
        }
        startPlayer(raw, loop);
    }

    private void startPlayer(int raw, boolean loop) {
        releasePlayer();
        rendered = false;
        video.setAlpha(0f);
        try {
            MediaPlayer mp = new MediaPlayer();
            player = mp;
            released = false;
            mp.setLooping(loop);
            mp.setVolume(0f, 0f);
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
                if (!loop && raw == R.raw.jarvis_startup_tv) {
                    startupQueued = false;
                    play(R.raw.jarvis_bg_loop_tv, true);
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
        handler.removeCallbacks(blackTimeout);
        video.setVisibility(View.VISIBLE);
        video.setAlpha(1f);
        black.setVisibility(View.GONE);
        showingBlack = false;
        showingStill = false;
        log("rendering-start");
    }

    private void scheduleBlackTimeout() {
        handler.removeCallbacks(blackTimeout);
        if (skipCodec) return;
        handler.postDelayed(blackTimeout, BLACK_TIMEOUT_MS);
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

    private void releasePlayer() {
        rendered = false;
        video.setAlpha(0f);
        MediaPlayer mp = player;
        player = null;
        released = true;
        if (mp == null) return;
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
        startupQueued = false;
        handler.removeCallbacks(blackTimeout);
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

    private static String name(int raw) {
        if (raw == R.raw.jarvis_startup_tv) return "startup";
        if (raw == R.raw.jarvis_bg_loop_tv) return "loop";
        return String.valueOf(raw);
    }
}
