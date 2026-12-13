package com.gathin.tvhome;

import android.content.Context;
import android.graphics.SurfaceTexture;
import android.media.MediaPlayer;
import android.util.Log;
import android.view.Surface;
import android.view.TextureView;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;

/**
 * Fan-only Jarvis video wallpaper. Cold start: pure black, play muted startup once,
 * then loop the ambient bed. Warm return: static frame immediately, then the loop.
 * Pause/stop always release the decoder. Default and Alfie never construct this.
 */
final class JarvisBackdrop {

    static final int BLACK = 0xFF000000;
    static final String TAG = "JarvisBg";

    /** First launch in this process still owes the 5s startup. Tests reset this. */
    static boolean processCold = true;
    /** Robolectric / unit tests: skip MediaPlayer, keep stage tracking. */
    static boolean skipCodec;

    private final Context ctx;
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

    String lastLog = "";
    int playingRaw;
    boolean showingStill;
    boolean showingBlack = true;

    JarvisBackdrop(FrameLayout root) {
        ctx = root.getContext();
        black = new View(ctx);
        black.setId(R.id.jarvisBlack);
        black.setBackgroundColor(BLACK);
        black.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        still = new ImageView(ctx);
        still.setId(R.id.jarvisStill);
        still.setScaleType(ImageView.ScaleType.CENTER_CROP);
        still.setImageResource(R.drawable.jarvis_bg_clean);
        still.setVisibility(View.GONE);
        still.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        video = new TextureView(ctx);
        video.setId(R.id.jarvisVideo);
        video.setOpaque(true);
        video.setVisibility(View.INVISIBLE);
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
            }
        });
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
        root.addView(black, 0, lp);
        root.addView(still, 1, lp);
        root.addView(video, 2, lp);
        showBlack();
    }

    /** Cold process: black + startup then loop. Warm: still + loop. */
    void onStart() {
        if (processCold) {
            processCold = false;
            startupQueued = true;
            showBlack();
            play(R.raw.jarvis_startup_tv, false);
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
        releasePlayer();
        releaseSurface();
    }

    void showStill() {
        showingStill = true;
        showingBlack = false;
        still.setVisibility(View.VISIBLE);
        black.setVisibility(View.GONE);
        video.setVisibility(View.INVISIBLE);
        log("still");
    }

    void showBlack() {
        showingStill = false;
        showingBlack = true;
        still.setVisibility(View.GONE);
        black.setVisibility(View.VISIBLE);
        black.setBackgroundColor(BLACK);
        video.setVisibility(View.INVISIBLE);
        log("black");
    }

    boolean playerReleased() {
        return released || player == null;
    }

    private void play(int raw, boolean loop) {
        pendingRaw = raw;
        pendingLoop = loop;
        playingRaw = raw;
        if (skipCodec) {
            log("skip " + name(raw) + (loop ? " loop" : ""));
            released = true;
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
                    p.start();
                    video.setVisibility(View.VISIBLE);
                    still.setVisibility(View.GONE);
                    black.setVisibility(View.GONE);
                    showingStill = false;
                    showingBlack = false;
                    log("play " + name(raw) + (loop ? " loop" : ""));
                } catch (IllegalStateException e) {
                    fallback("start");
                }
            });
            mp.setOnCompletionListener(p -> {
                if (p != player) return;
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

    private void attachSurface(SurfaceTexture texture) {
        releaseSurface();
        try {
            surface = new Surface(texture);
            surfaceReady = true;
            if (pendingRaw != 0 && (player == null || released) && !skipCodec) {
                startPlayer(pendingRaw, pendingLoop);
            }
        } catch (RuntimeException e) {
            surfaceReady = false;
            fallback("attach");
        }
    }

    private void releasePlayer() {
        MediaPlayer mp = player;
        player = null;
        released = true;
        if (mp == null) return;
        try {
            mp.setOnPreparedListener(null);
            mp.setOnCompletionListener(null);
            mp.setOnErrorListener(null);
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
