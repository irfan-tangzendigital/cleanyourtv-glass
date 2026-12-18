package com.gathin.tvhome;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Outline;
import android.graphics.Rect;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.media.AudioManager;
import android.media.MediaMetadata;
import android.media.session.MediaController;
import android.media.session.MediaSessionManager;
import android.media.session.PlaybackState;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;
import android.view.KeyEvent;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.OvershootInterpolator;
import android.view.animation.PathInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.TextView;

import java.util.List;
import java.util.Locale;

/**
 * Now playing on Home (config.xml now_playing). While an app's media session plays or is paused with a track, a
 * light wash of the track colour sits on the wallpaper (the photo stays visible), the dock band takes its colour,
 * and the track sits in homeContent under the clock with the controls that session supports and a straight
 * round-rect progress bar. Left/Right on a merely focused bar move focus; OK enters scrub, where Left/Right
 * seek 5 seconds (holding repeats). Listen grows the artwork into a full-screen listening view; Back shrinks
 * it back and returns focus to where it was.
 *
 * The sessions come from MediaSessionManager, which hands them only to an enabled notification listener
 * (MediaListener). Without that access nothing is shown.
 */
final class NowPlaying {

    /** What NowPlaying needs from Home. */
    interface Host {
        /** Focus back to the dock tile it was on. */
        void focusDock();

        /** Focus to the first top-bar button. */
        void focusTopBar();

        /** The dock band in this colour; 0 restores its own. */
        void setDockTint(int argb);

        /** True while this block is showing: the strip adds the Now Playing page. */
        default void setNowPlayingShown(boolean shown) {
        }

        /** The widget strip still holds focus (outer or inner). hide() must not jump to the dock. */
        default boolean stripHasFocus() {
            return false;
        }
    }

    private static final String TAG = "NowPlaying";
    private static final long SEEK_STEP_MS = 5_000;
    private static final int SCRUB_RING = 0xFF0A84FF;
    /**
     * A seek's position is shown until the session reports a position near it, or for this long: right after a seek
     * an app can still report its old place (Spotify does while it buffers), and showing that made the ribbon jump back.
     */
    private static final long SEEK_HOLD_MS = 6_000;
    /** Presses this close together make one seek: the ribbon moves on each press, the app seeks once they stop. */
    private static final long SEEK_SETTLE_MS = 450;
    /** How far from the target (plus the time since) a reported position may be and still count as the seek's. */
    private static final long SEEK_NEAR_MS = 2_000;
    /** Live elapsed on the compact HUD and Home strip: once a second while playing. */
    static final long TICK_MS = 1000;
    /** Re-query active sessions while Home is up: Android TV can miss Connect callbacks. */
    static final long SESSION_REFRESH_MS = 1500;
    static final long PLAYBACK_POLL_MS_1 = 150;
    static final long PLAYBACK_POLL_MS_2 = 400;
    private static final float HOME_ART_RADIUS_DP = 14f;
    private static final float LISTEN_ART_RADIUS_DP = 26f;

    private final Activity activity;
    private final FrameLayout root;
    private final View homeContent;
    private final Host host;
    private final float density;
    private final boolean animations;
    private final boolean overshoot;
    private final MediaSessionManager sessions;
    private final ComponentName listener;
    private final Handler handler = new Handler(Looper.getMainLooper());

    private final ImageView backdrop;
    private final View scrim;
    private final View block;
    private final NowPlayingStrip strip;
    private final ImageView art;
    private final TextView title, artist, elapsed, remaining;
    private final TextView previous, play, next, listen, open;
    private final View ribbonFrame;
    private final GlassCurrentView ribbon;
    /** True while the Home strip's current page is this card. */
    private boolean stripPageVisible;

    private final View listening;
    private final ImageView listenArt;
    private final View listenInfo;
    private final TextView listenSource, listenTitle, listenArtist, listenAlbum, listenElapsed, listenRemaining;
    private final TextView listenPrevious, listenPlay, listenNext, listenOpen;
    private final View listenRibbonFrame;
    private final GlassCurrentView listenRibbon;

    private MediaController controller;
    private boolean started;
    private boolean shown;
    private boolean inListening;
    private boolean transitioning;
    private ValueAnimator transition;
    private View returnFocus;
    /** The last control focused on Home, which Up from the ribbon goes back to. */
    private View lastControl;
    private final SeekBarFocus homeSeek = new SeekBarFocus();
    private final SeekBarFocus listenSeek = new SeekBarFocus();
    private String trackKey = "";
    /** Bumps when metadata art is applied so a late URI decode cannot paint a previous track. */
    private int artGeneration;
    private int dockTint;
    private long seekTarget = -1;
    private long seekAt;
    /** Left/Right moved the target but the app hasn't been asked yet (sendSeek runs once the presses stop). */
    private boolean seekPending;
    /** Title, artist and album of the track shown; a new one drops a seek made in the old one. */
    private String lastTrack = "";
    private final Runnable sendSeek = () -> {
        seekPending = false;
        if (controller == null || seekTarget < 0) return;
        // Where the ribbon shows now: the target moved on by the time since the last press, if it's playing.
        long target = seekTarget + (isPlaying() ? SystemClock.elapsedRealtime() - seekAt : 0);
        long d = duration();
        if (d > 0) target = Math.min(target, d - 1000);
        seekTarget = Math.max(0, target);
        seekAt = SystemClock.elapsedRealtime();
        controller.getTransportControls().seekTo(seekTarget);
    };
    private float artRadius;

    private final MediaSessionManager.OnActiveSessionsChangedListener sessionsChanged = this::onSessionsChanged;
    /** Access granted while Home was already up (the install script grants it after starting Home): try again. */
    private final Runnable retryAccess = () -> {
        if (started) start();
    };

    private final MediaController.Callback callback = new MediaController.Callback() {
        @Override
        public void onPlaybackStateChanged(PlaybackState state) {
            postUi(() -> {
                if (state != null && seekTarget >= 0 && !seekPending && state.getLastPositionUpdateTime() > seekAt
                        && seekArrived(state)) seekTarget = -1;
                int st = state == null ? 0 : state.getState();
                Log.i("GlassNP", "onPlaybackStateChanged state=" + MediaTransport.stateLabel(st)
                        + " icon=" + (MediaTransport.isPlaying(st) ? "pause" : "play"));
                if (started) recapture();
                else refresh();
            });
        }

        @Override
        public void onMetadataChanged(MediaMetadata metadata) {
            postUi(() -> {
                if (started) recapture();
                else refresh();
            });
        }

        @Override
        public void onSessionDestroyed() {
            postUi(() -> {
                setController(null);
                if (started) choose(activeSessions());
            });
        }
    };

    private final Runnable pollPlayback = this::pollPlaybackState;

    private final Runnable sessionRefresh = new Runnable() {
        @Override
        public void run() {
            if (!started) return;
            recapture();
            handler.postDelayed(this, SESSION_REFRESH_MS);
        }
    };

    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            if (pausedTooLong(controller == null ? null : controller.getPlaybackState())) {
                refresh();
                return;
            }
            updateProgress();
            if (started && isPlaying()) handler.postDelayed(this, TICK_MS);
        }
    };

    NowPlaying(Activity activity, FrameLayout root, View homeContent, View insertAbove, Host host,
               boolean animations, boolean overshoot) {
        this.activity = activity;
        this.root = root;
        this.homeContent = homeContent;
        this.host = host;
        this.animations = animations;
        this.overshoot = overshoot;
        density = activity.getResources().getDisplayMetrics().density;
        sessions = activity.getSystemService(MediaSessionManager.class);
        listener = MediaSessions.listener(activity);

        // A light wash of the track colour sits just above the wallpaper; the photo stays the background.
        int at = root.indexOfChild(insertAbove);
        backdrop = new ImageView(activity);
        backdrop.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        backdrop.setVisibility(View.GONE);
        backdrop.setAlpha(0f);
        root.addView(backdrop, at, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        scrim = new View(activity);
        scrim.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        scrim.setVisibility(View.GONE);
        root.addView(scrim, at + 1, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        LayoutInflater inflater = LayoutInflater.from(activity);
        ViewGroup slot = activity.findViewById(R.id.nowPlayingSlot);
        block = inflater.inflate(R.layout.now_playing, slot, false);
        slot.addView(block);
        strip = new NowPlayingStrip(block, handler);
        art = strip.art;
        title = strip.title;
        artist = strip.artist;
        elapsed = strip.elapsed;
        remaining = strip.remaining;
        ribbon = strip.ribbon;
        previous = block.findViewById(R.id.npPrevious);
        play = block.findViewById(R.id.npPlay);
        next = block.findViewById(R.id.npNext);
        listen = block.findViewById(R.id.npListen);
        open = block.findViewById(R.id.npOpen);
        ribbonFrame = block.findViewById(R.id.npRibbonFrame);
        flatten(block);
        flatten(ribbonFrame);
        flatten(ribbon);

        listening = inflater.inflate(R.layout.listening, root, false);
        root.addView(listening);
        listenArt = listening.findViewById(R.id.lvArt);
        listenInfo = listening.findViewById(R.id.lvInfo);
        listenSource = listening.findViewById(R.id.lvSource);
        listenTitle = listening.findViewById(R.id.lvTitle);
        listenArtist = listening.findViewById(R.id.lvArtist);
        listenAlbum = listening.findViewById(R.id.lvAlbum);
        listenElapsed = listening.findViewById(R.id.lvElapsed);
        listenRemaining = listening.findViewById(R.id.lvRemaining);
        listenPrevious = listening.findViewById(R.id.lvPrevious);
        listenPlay = listening.findViewById(R.id.lvPlay);
        listenNext = listening.findViewById(R.id.lvNext);
        listenOpen = listening.findViewById(R.id.lvOpen);
        listenRibbonFrame = listening.findViewById(R.id.lvRibbonFrame);
        listenRibbon = listening.findViewById(R.id.lvRibbon);
        flatten(listenRibbonFrame);
        flatten(listenRibbon);

        artRadius = HOME_ART_RADIUS_DP * density;
        art.setOutlineProvider(rounded(() -> HOME_ART_RADIUS_DP * density));
        art.setClipToOutline(true);
        // The listening artwork's corners follow the transition (artRadius), so they stay continuous while it grows.
        listenArt.setOutlineProvider(rounded(() -> artRadius / Math.max(0.01f, listenArt.getScaleX())));
        listenArt.setClipToOutline(true);

        wireHome();
        wireListening();
        if (GlassProfile.hudHome(activity)) WeatherCard.lockFocus(block);
    }

    private interface Radius {
        float px();
    }

    private static ViewOutlineProvider rounded(Radius radius) {
        return new ViewOutlineProvider() {
            @Override
            public void getOutline(View view, Outline outline) {
                outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), radius.px());
            }
        };
    }

    /** The progress bar and its parents stay a flat round-rect: no 3D tilt or scale. */
    private static void flatten(View v) {
        v.setRotation(0f);
        v.setRotationX(0f);
        v.setRotationY(0f);
        v.setScaleX(1f);
        v.setScaleY(1f);
    }

    // ---- lifecycle -------------------------------------------------------------------------------

    void start() {
        started = true;
        if (sessions == null) return;
        MediaSessions.logGlassNp(activity, sessions);
        try {
            sessions.addOnActiveSessionsChangedListener(sessionsChanged, listener, handler);
        } catch (SecurityException e) {
            Log.i(TAG, "no notification access for MediaListener yet; now playing waits for it");
            bindAlfieFallback();
            handler.removeCallbacks(retryAccess);
            handler.postDelayed(retryAccess, 5_000);
            return;
        }
        choose(activeSessions());
        if (!shown) bindAlfieFallback();
        scheduleTick();
        handler.removeCallbacks(sessionRefresh);
        handler.postDelayed(sessionRefresh, SESSION_REFRESH_MS);
        if (shown) ribbon.setRunning(!inListening);
        syncMarquee();
    }

    /** Re-read active sessions when returning Home or after Connect/Cast handoff. */
    void recapture() {
        if (!started || sessions == null) return;
        MediaSessions.logGlassNp(activity, sessions);
        choose(activeSessions());
        scheduleTick();
    }

    /** Alfie card stays visible: Allow access without the listener, Nothing playing when it is idle. */
    private void bindAlfieFallback() {
        if (!GlassProfile.hudHome(activity)) return;
        View np = activity.findViewById(R.id.npBlockAlfie);
        if (np == null) return;
        if (MediaSessions.listenerGranted(activity)) AlfieHome.bindNowPlayingIdle(np);
        else AlfieHome.bindNowPlayingDenied(np);
    }

    void stop() {
        started = false;
        handler.removeCallbacks(retryAccess);
        handler.removeCallbacks(pollPlayback);
        handler.removeCallbacks(sessionRefresh);
        if (sessions != null) {
            try {
                sessions.removeOnActiveSessionsChangedListener(sessionsChanged);
            } catch (RuntimeException ignored) {
                // never registered
            }
        }
        if (controller != null) controller.unregisterCallback(callback);
        controller = null;
        closeListeningNow();
        ribbon.setRunning(false);
        listenRibbon.setRunning(false);
        handler.removeCallbacks(tick);
        syncMarquee();
    }

    private List<MediaController> activeSessions() {
        return MediaSessions.active(sessions, listener);
    }

    private void onSessionsChanged(List<MediaController> list) {
        postUi(() -> {
            MediaSessions.logGlassNp(activity, sessions);
            choose(list);
        });
    }

    /** The session to show (MediaSessions.choose, which the Control Center's tile uses too). */
    private void choose(List<MediaController> list) {
        setController(MediaSessions.choose(list));
    }

    private void setController(MediaController c) {
        boolean same = c != null && controller != null && c.getSessionToken().equals(controller.getSessionToken());
        if (!same) {
            if (controller != null) {
                try {
                    controller.unregisterCallback(callback);
                } catch (RuntimeException ignored) {
                }
            }
            controller = c;
            cancelSeek();
            if (controller != null) controller.registerCallback(callback, handler);
        }
        refresh();
    }

    private void postUi(Runnable r) {
        if (r == null) return;
        if (Looper.myLooper() == Looper.getMainLooper()) r.run();
        else handler.post(r);
    }

    private static boolean pausedTooLong(PlaybackState s) {
        return MediaSessions.pausedTooLong(s);
    }

    // ---- state -----------------------------------------------------------------------------------

    private void refresh() {
        PlaybackState state = controller == null ? null : controller.getPlaybackState();
        MediaMetadata meta = controller == null ? null : controller.getMetadata();
        if (!started || !MediaSessions.showable(controller)) {
            hide();
            return;
        }
        bindMetadata(meta);
        bindState(state);
        show();
        updateProgress();
    }

    private void bindMetadata(MediaMetadata meta) {
        String pkg = controller == null ? null : controller.getPackageName();
        String t = MediaSessions.displayTitle(activity, meta, pkg);
        String a = MediaSessions.artist(meta);
        if (a == null) a = "";
        String album = meta == null ? null : meta.getString(MediaMetadata.METADATA_KEY_ALBUM);
        strip.setText(t, a);
        if (GlassProfile.hudHome(activity)) {
            View np = activity.findViewById(R.id.npBlockAlfie);
            if (np != null) {
                AlfieHome.bindNowPlaying(np, t, a, MediaSessions.bitmapArt(meta),
                        position(), duration(), isPlaying());
                if (GlassProfile.fanHud(activity)) FanHome.tintSeeker(np);
            }
        }
        listenTitle.setText(t);
        listenArtist.setText(a);
        listenArtist.setVisibility(a.isEmpty() ? View.GONE : View.VISIBLE);
        listenAlbum.setText(album);
        listenAlbum.setVisibility(album == null || album.isEmpty() ? View.GONE : View.VISIBLE);
        String app = appLabel();
        listenSource.setText(activity.getString(R.string.now_playing_source, app));
        open.setText(app);
        listenOpen.setText(app);

        String track = t + '\n' + a + '\n' + album;
        if (!track.equals(lastTrack)) {
            if (!lastTrack.isEmpty()) cancelSeek();
            lastTrack = track;
        }
        Bitmap cover = MediaSessions.bitmapArt(meta);
        String uri = MediaSessions.artUri(meta);
        String key = t + '\n' + a + '\n' + album + '\n' + (cover != null) + '\n' + (uri == null ? "" : uri);
        if (key.equals(trackKey)) return;
        trackKey = key;
        int gen = ++artGeneration;
        if (cover != null) {
            applyCover(cover);
            return;
        }
        if (uri == null) {
            applyCover(iconArt());
            return;
        }
        MediaSessions.decodeUriAsync(activity, uri, handler, decoded -> {
            if (gen != artGeneration) return;
            applyCover(decoded != null ? decoded : iconArt());
        });
    }

    /** Cover on the block; a light wash of its colour over the wallpaper, never an opaque blurred fill. */
    private void applyCover(Bitmap cover) {
        art.setImageBitmap(cover);
        listenArt.setImageBitmap(cover);
        if (cover == null) return;
        int[] colours = colours(sample(cover));
        scrim.setBackground(washFor(colours[0]));
        int accent = blend(colours[1], 0xFFFFFFFF, 0.55f);
        ribbon.setAccent(accent);
        listenRibbon.setAccent(accent);
        dockTint = (0xA6 << 24) | (blend(colours[0], 0xFF000000, 0.45f) & 0xFFFFFF);
        if (shown) host.setDockTint(dockTint);
    }

    private void bindState(PlaybackState state) {
        if (state == null) {
            if (GlassProfile.hudHome(activity)) {
                View np = activity.findViewById(R.id.npBlockAlfie);
                AlfieHome.setNpPlaying(np, false, PlaybackState.STATE_NONE);
            }
            return;
        }
        long actions = state.getActions();
        boolean playing = MediaTransport.isPlaying(state.getState());
        boolean canToggle = (actions & PlaybackState.ACTION_PLAY_PAUSE) != 0
                || (actions & (playing ? PlaybackState.ACTION_PAUSE : PlaybackState.ACTION_PLAY)) != 0;
        for (TextView b : new TextView[] {play, listenPlay}) {
            b.setVisibility(canToggle ? View.VISIBLE : View.GONE);
            b.setCompoundDrawablesRelativeWithIntrinsicBounds(playing ? R.drawable.ic_np_pause : R.drawable.ic_np_play, 0, 0, 0);
            b.setContentDescription(activity.getString(playing ? R.string.now_playing_pause : R.string.now_playing_play));
        }
        int prev = (actions & PlaybackState.ACTION_SKIP_TO_PREVIOUS) != 0 ? View.VISIBLE : View.GONE;
        int nxt = (actions & PlaybackState.ACTION_SKIP_TO_NEXT) != 0 ? View.VISIBLE : View.GONE;
        previous.setVisibility(prev);
        listenPrevious.setVisibility(prev);
        next.setVisibility(nxt);
        listenNext.setVisibility(nxt);
        // The app pill shows only in the full-screen Listen view; Home's row keeps just the controls and Listen.
        int openable = launchIntent() != null ? View.VISIBLE : View.GONE;
        open.setVisibility(View.GONE);
        listenOpen.setVisibility(openable);
        boolean seekable = canSeek();
        ribbon.setFocusable(seekable);
        listenRibbon.setFocusable(seekable);
        if (!seekable) {
            homeSeek.reset();
            listenSeek.reset();
            ribbon.setScrub(false);
            listenRibbon.setScrub(false);
        }
        firstMargin(previous, play, next, listen);
        firstMargin(listenPrevious, listenPlay, listenNext, listenOpen);
        if (!seekable && (ribbon.isFocused() || listenRibbon.isFocused())) focusControl(inListening);
        if (GlassProfile.hudHome(activity)) {
            View np = activity.findViewById(R.id.npBlockAlfie);
            AlfieHome.setNpPlaying(np, playing, state.getState());
            if (GlassProfile.fanHud(activity)) FanHome.tintSeeker(np);
        }
    }

    /** The first shown button of a row starts flush with the artwork's column. */
    private void firstMargin(View... row) {
        boolean first = true;
        for (View v : row) {
            if (v.getVisibility() != View.VISIBLE) continue;
            ViewGroup.MarginLayoutParams lp = (ViewGroup.MarginLayoutParams) v.getLayoutParams();
            int want = first ? 0 : Math.round((v == listen || v == listenOpen ? 18 : 10) * density);
            if (lp.getMarginStart() != want) {
                lp.setMarginStart(want);
                v.setLayoutParams(lp);
            }
            first = false;
        }
    }

    private boolean canSeek() {
        PlaybackState s = controller == null ? null : controller.getPlaybackState();
        return s != null && (s.getActions() & PlaybackState.ACTION_SEEK_TO) != 0 && duration() > 0;
    }

    private long duration() {
        MediaMetadata m = controller == null ? null : controller.getMetadata();
        return m == null ? 0 : Math.max(0, m.getLong(MediaMetadata.METADATA_KEY_DURATION));
    }

    /** Where the track is now: the session's last position moved on by the time since, at its speed. */
    private long position() {
        PlaybackState s = controller == null ? null : controller.getPlaybackState();
        if (s == null) return 0;
        long now = SystemClock.elapsedRealtime();
        boolean playing = s.getState() == PlaybackState.STATE_PLAYING;
        long pos;
        if (seekTarget >= 0 && (seekPending || now - seekAt < SEEK_HOLD_MS)) {
            pos = seekTarget + (playing ? now - seekAt : 0);
            long d = duration();
            return clampPosition(pos, d);
        }
        seekTarget = -1;
        return currentPosition(s.getState(), s.getPosition(), s.getLastPositionUpdateTime(),
                s.getPlaybackSpeed(), now, duration());
    }

    /**
     * Playing: {@code position + ((now - lastUpdate) * speed)}. Paused/stopped/none:
     * the last reported position. Clamped to {@code 0..duration} (or {@code >= 0}
     * when duration is unknown).
     */
    static long currentPosition(int state, long position, long lastUpdate, float speed,
            long nowElapsed, long duration) {
        long pos = position;
        if (state == PlaybackState.STATE_PLAYING && lastUpdate > 0) {
            pos += (long) ((nowElapsed - lastUpdate) * Math.max(0f, speed));
        }
        return clampPosition(pos, duration);
    }

    static long clampPosition(long pos, long duration) {
        if (pos < 0) pos = 0;
        if (duration > 0 && pos > duration) pos = duration;
        return pos;
    }

    private void updateProgress() {
        if (controller == null) return;
        long d = duration();
        long pos = position();
        float p = d > 0 ? pos / (float) d : -1f;
        ribbon.setProgress(p);
        listenRibbon.setProgress(p);
        String e = clock(pos);
        String total = d > 0 ? clock(d) : "";
        String r = d > 0 ? "-" + clock(d - pos) : "";
        setIfChanged(elapsed, e);
        setIfChanged(listenElapsed, e);
        remaining.setVisibility(d > 0 ? View.VISIBLE : View.GONE);
        setIfChanged(remaining, total);
        setIfChanged(listenRemaining, r);
        if (GlassProfile.hudHome(activity)) {
            View np = activity.findViewById(R.id.npBlockAlfie);
            if (np != null) paintHudElapsed(np, pos, d, p, GlassProfile.fanHud(activity));
        }
    }

    /** Compact Alfie/Fan card: live m:ss / m:ss and cyan seeker, without rebinding chrome. */
    static void paintHudElapsed(View np, long pos, long dur, float p, boolean fan) {
        if (np == null) return;
        TextView hudElapsed = np.findViewById(R.id.npElapsed);
        if (hudElapsed != null) {
            hudElapsed.setVisibility(View.VISIBLE);
            String line = dur > 0 ? clock(pos) + " / " + clock(dur) : clock(pos);
            if (!line.contentEquals(hudElapsed.getText())) hudElapsed.setText(line);
        }
        View bar = np.findViewById(R.id.npRibbon);
        if (bar instanceof GlassCurrentView) ((GlassCurrentView) bar).setProgress(p);
        if (fan) FanHome.tintSeeker(np);
    }

    private void scheduleTick() {
        handler.removeCallbacks(tick);
        if (started && (shown || GlassProfile.hudHome(activity))) handler.post(tick);
    }

    private static void setIfChanged(TextView v, String text) {
        if (!text.contentEquals(v.getText())) v.setText(text);
    }

    private static String clock(long ms) {
        long s = Math.max(0, ms) / 1000;
        return s >= 3600 ? String.format(Locale.ROOT, "%d:%02d:%02d", s / 3600, (s / 60) % 60, s % 60)
                : String.format(Locale.ROOT, "%d:%02d", s / 60, s % 60);
    }

    // ---- actions ---------------------------------------------------------------------------------

    private void togglePlay() {
        if (controller == null) return;
        PlaybackState s = controller.getPlaybackState();
        boolean playing = s != null && (s.getState() == PlaybackState.STATE_PLAYING
                || s.getState() == PlaybackState.STATE_BUFFERING);
        if (playing) controller.getTransportControls().pause();
        else controller.getTransportControls().play();
    }

    /**
     * One 5-second step back (-1) or forward (1), held to the track. The ribbon moves at once; the app is asked once
     * the presses stop, so several presses make one seek instead of one rebuffer each.
     */
    private void seek(int direction) {
        if (!canSeek()) return;
        long d = duration();
        long target = Math.max(0, Math.min(position() + direction * SEEK_STEP_MS, d - 1000));
        seekTarget = target;
        seekAt = SystemClock.elapsedRealtime();
        seekPending = true;
        handler.removeCallbacks(sendSeek);
        handler.postDelayed(sendSeek, SEEK_SETTLE_MS);
        updateProgress();
    }

    private void cancelSeek() {
        handler.removeCallbacks(sendSeek);
        seekPending = false;
        seekTarget = -1;
    }

    private boolean isPlaying() {
        PlaybackState s = controller == null ? null : controller.getPlaybackState();
        return s != null && s.getState() == PlaybackState.STATE_PLAYING;
    }

    /**
     * The session reports the seek's position: between just before the target and the target plus the time since
     * (it may have been buffering), so its old place, at least a step away, doesn't count.
     */
    private boolean seekArrived(PlaybackState state) {
        long now = SystemClock.elapsedRealtime();
        long reported = state.getPosition();
        if (state.getState() == PlaybackState.STATE_PLAYING && state.getLastPositionUpdateTime() > 0) {
            reported += (long) ((now - state.getLastPositionUpdateTime())
                    * Math.max(0f, state.getPlaybackSpeed()));
        }
        return reported >= seekTarget - SEEK_NEAR_MS && reported <= seekTarget + (now - seekAt) + SEEK_NEAR_MS;
    }

    private Intent launchIntent() {
        if (controller == null) return null;
        PackageManager pm = activity.getPackageManager();
        String pkg = controller.getPackageName();
        Intent i = pm.getLeanbackLaunchIntentForPackage(pkg);
        return i != null ? i : pm.getLaunchIntentForPackage(pkg);
    }

    private void openApp() {
        Intent i = launchIntent();
        if (i == null) return;
        try {
            activity.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (RuntimeException e) {
            Log.w(TAG, "could not open " + controller.getPackageName(), e);
        }
    }

    private String appLabel() {
        if (controller == null) return "";
        return MediaSessions.appLabel(activity, controller.getPackageName());
    }

    // ---- showing and hiding ----------------------------------------------------------------------

    private void show() {
        if (shown) return;
        shown = true;
        block.animate().cancel();
        block.setAlpha(1f);
        block.setVisibility(View.VISIBLE);
        if (GlassProfile.hudHome(activity)) WeatherCard.lockFocus(block);
        backdrop.setVisibility(View.GONE);
        backdrop.setImageDrawable(null);
        scrim.animate().cancel();
        scrim.setVisibility(View.VISIBLE);
        if (animations) {
            scrim.setAlpha(0f);
            scrim.animate().alpha(1f).setDuration(600).setListener(null).start();
        } else {
            scrim.setAlpha(1f);
        }
        host.setDockTint(dockTint);
        host.setNowPlayingShown(true);
        ribbon.setRunning(started && !inListening);
        scheduleTick();
        syncMarquee();
    }

    private void hide() {
        if (!shown) return;
        shown = false;
        closeListeningNow();
        boolean hadFocus = block.hasFocus();
        block.animate().cancel();
        block.setVisibility(View.GONE);
        block.setAlpha(1f);
        backdrop.setVisibility(View.GONE);
        backdrop.setImageDrawable(null);
        scrim.animate().cancel();
        if (animations) {
            scrim.animate().alpha(0f).setDuration(400).setListener(new AnimatorListenerAdapter() {
                @Override
                public void onAnimationEnd(Animator animation) {
                    if (!shown) scrim.setVisibility(View.GONE);
                }
            }).start();
        } else {
            scrim.setVisibility(View.GONE);
        }
        host.setDockTint(0);
        host.setNowPlayingShown(false);
        ribbon.setRunning(false);
        handler.removeCallbacks(tick);
        syncMarquee();
        trackKey = "";
        artGeneration++;
        if (hadFocus && !host.stripHasFocus()) host.focusDock();
        if (GlassProfile.hudHome(activity)) {
            bindAlfieFallback();
        }
    }

    // ---- focus -----------------------------------------------------------------------------------

    boolean isShown() {
        return shown;
    }

    View homeBlock() {
        return block;
    }

    void setStripPageVisible(boolean visible) {
        stripPageVisible = visible;
        syncMarquee();
    }

    boolean titleMarqueeRunning() {
        return strip.titleMarqueeRunning();
    }

    private void syncMarquee() {
        strip.setMarqueeEnabled(shown && started && stripPageVisible);
    }

    void stripPrevious() {
        command(MediaTransport.Button.PREV);
    }

    void stripNext() {
        command(MediaTransport.Button.NEXT);
    }

    void stripTogglePlay() {
        command(MediaTransport.Button.PLAY_PAUSE);
    }

    /**
     * Alfie home compact card: transport when the session advertises the action,
     * else media-key DOWN+UP. Default Home still uses {@link #togglePlay()}.
     */
    private void command(MediaTransport.Button button) {
        MediaTransport.fire(button, MediaTransport.from(controller), audioKeys());
        schedulePlaybackPoll();
    }

    static void schedulePlaybackPoll(Handler handler, Runnable poll) {
        if (handler == null || poll == null) return;
        handler.removeCallbacks(poll);
        handler.postDelayed(poll, PLAYBACK_POLL_MS_1);
        handler.postDelayed(poll, PLAYBACK_POLL_MS_2);
    }

    private void schedulePlaybackPoll() {
        schedulePlaybackPoll(handler, pollPlayback);
    }

    private void pollPlaybackState() {
        if (!started) return;
        postUi(() -> {
            if (!started) return;
            try {
                if (controller != null) {
                    PlaybackState s = controller.getPlaybackState();
                    int st = s == null ? 0 : s.getState();
                    Log.i("GlassNP", "poll state=" + MediaTransport.stateLabel(st)
                            + " icon=" + (MediaTransport.isPlaying(st) ? "pause" : "play"));
                }
            } catch (RuntimeException ignored) {
            }
            choose(activeSessions());
        });
    }

    private MediaTransport.MediaKeys audioKeys() {
        final AudioManager am = activity.getSystemService(AudioManager.class);
        return event -> {
            if (am == null || event == null) return;
            try {
                am.dispatchMediaKeyEvent(event);
            } catch (RuntimeException ignored) {
            }
        };
    }

    /** Inner seek: ±5 s, clamped to 0..duration, through the session's transport. */
    void stripSeek(int dir) {
        if (controller == null) return;
        long target = StripModel.seekTo(position(), duration(), dir);
        seekTarget = target;
        seekAt = SystemClock.elapsedRealtime();
        controller.getTransportControls().seekTo(target);
        updateProgress();
    }

    /** Alfie home seeker: ±10 s via {@code seekTo} when the session allows it. */
    void stripSeekAlfie(int dir) {
        int code = dir > 0 ? KeyEvent.KEYCODE_DPAD_RIGHT : KeyEvent.KEYCODE_DPAD_LEFT;
        onAlfieRibbonKey(code, KeyEvent.ACTION_DOWN, true);
    }

    boolean onAlfieRibbonKey(int code, int action, boolean focused) {
        PlaybackState s = controller == null ? null : controller.getPlaybackState();
        long actions = s == null ? 0 : s.getActions();
        long from = position();
        long dur = duration();
        return AlfieSeek.onKey(code, action, focused, from, dur, actions, pos -> {
            postUi(() -> {
                String path = MediaTransport.fire(MediaTransport.Button.SEEK,
                        MediaTransport.from(controller), audioKeys(), pos);
                Log.i("GlassNP", "seek " + from + " -> " + pos + " dur=" + dur
                        + " actions=" + actions + " path=" + path);
                seekTarget = pos;
                seekAt = SystemClock.elapsedRealtime();
                updateProgress();
            });
        });
    }

    void stripFocusControl(int control) {
        View v = stripControl(control);
        if (v != null && v.getVisibility() == View.VISIBLE && v.requestFocus()) return;
        for (int i = 0; i <= StripModel.CTRL_SEEK; i++) {
            View alt = stripControl(i);
            if (alt != null && alt.getVisibility() == View.VISIBLE && alt.requestFocus()) return;
        }
    }

    void stripClearControlFocus() {
        stripControlRing(-1);
    }

    void stripSetScrub(boolean on) {
        ribbon.setScrub(on);
        if (!on) homeSeek.reset();
    }

    void stripControlRing(int control) {
        boolean scrubSeek = control == StripModel.CTRL_SEEK && ribbon.isScrub();
        for (int i = 0; i <= StripModel.CTRL_SEEK; i++) {
            View v = stripControl(i);
            if (v == null) continue;
            if (i == control) {
                android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable();
                g.setCornerRadius(10f * density);
                g.setColor(scrubSeek && i == StripModel.CTRL_SEEK ? 0x330A84FF : 0);
                g.setStroke(Math.max(2, Math.round((scrubSeek ? 3f : 2.5f) * density)),
                        scrubSeek ? SCRUB_RING : 0xE6FFFFFF);
                v.setForeground(g);
            } else {
                v.setForeground(null);
            }
        }
    }

    private View stripControl(int control) {
        if (control == StripModel.CTRL_PREV) return previous;
        if (control == StripModel.CTRL_PLAY) return play;
        if (control == StripModel.CTRL_NEXT) return next;
        if (control == StripModel.CTRL_SEEK) return ribbon;
        return null;
    }

    /** Up from the dock: the ribbon when it can seek, else the controls. */
    boolean focusFromDock() {
        if (!shown || inListening) return false;
        if (ribbon.isFocusable()) return ribbon.requestFocus();
        return focusControl(false);
    }

    /** Down from the top bar: the controls. */
    boolean focusFromTopBar() {
        if (!shown || inListening) return false;
        return focusControl(false) || (ribbon.isFocusable() && ribbon.requestFocus());
    }

    private boolean focusControl(boolean inView) {
        View[] row = inView ? new View[] {listenPlay, listenNext, listenPrevious, listenOpen}
                : new View[] {lastControl, play, next, previous, listen, open};
        for (View v : row) {
            if (v != null && v.getVisibility() == View.VISIBLE && v.requestFocus()) return true;
        }
        return false;
    }

    private void wireHome() {
        View[] row = {previous, play, next, listen, open};
        for (View v : row) {
            v.setOnKeyListener((view, keyCode, event) -> rowKey(row, view, keyCode, event, false));
            v.setOnFocusChangeListener(liftListener(() -> lastControl = v));
        }
        previous.setOnClickListener(v -> {
            if (controller != null) controller.getTransportControls().skipToPrevious();
        });
        next.setOnClickListener(v -> {
            if (controller != null) controller.getTransportControls().skipToNext();
        });
        play.setOnClickListener(v -> togglePlay());
        listen.setOnClickListener(v -> openListening());
        open.setOnClickListener(v -> openApp());
        previous.setNextFocusRightId(R.id.npPlay);
        play.setNextFocusLeftId(R.id.npPrevious);
        play.setNextFocusRightId(R.id.npNext);
        next.setNextFocusLeftId(R.id.npPlay);
        next.setNextFocusRightId(R.id.npRibbon);
        ribbon.setNextFocusLeftId(R.id.npNext);
        ribbon.setOnKeyListener((v, keyCode, event) -> ribbonKey(keyCode, event, false));
        ribbon.setOnFocusChangeListener((v, focused) -> {
            if (!focused) {
                homeSeek.reset();
                ribbon.setScrub(false);
            }
        });
        ribbon.setOnClickListener(v -> ribbonOk(false));
    }

    private void wireListening() {
        View[] row = {listenPrevious, listenPlay, listenNext, listenOpen};
        for (View v : row) {
            v.setOnKeyListener((view, keyCode, event) -> rowKey(row, view, keyCode, event, true));
            v.setOnFocusChangeListener(liftListener(null));
        }
        listenPrevious.setOnClickListener(v -> {
            if (controller != null) controller.getTransportControls().skipToPrevious();
        });
        listenNext.setOnClickListener(v -> {
            if (controller != null) controller.getTransportControls().skipToNext();
        });
        listenPlay.setOnClickListener(v -> togglePlay());
        listenOpen.setOnClickListener(v -> openApp());
        listenPrevious.setNextFocusRightId(R.id.lvPlay);
        listenPlay.setNextFocusLeftId(R.id.lvPrevious);
        listenPlay.setNextFocusRightId(R.id.lvNext);
        listenNext.setNextFocusLeftId(R.id.lvPlay);
        listenNext.setNextFocusRightId(R.id.lvRibbon);
        listenRibbon.setNextFocusLeftId(R.id.lvNext);
        listenRibbon.setNextFocusUpId(R.id.lvPlay);
        listenRibbon.setOnKeyListener((v, keyCode, event) -> ribbonKey(keyCode, event, true));
        listenRibbon.setOnFocusChangeListener((v, focused) -> {
            if (!focused) {
                listenSeek.reset();
                listenRibbon.setScrub(false);
            }
        });
        listenRibbon.setOnClickListener(v -> ribbonOk(true));
    }

    /** The controls: Up to the top bar (nothing in the listening view), Down to the ribbon, ends hold focus. */
    private boolean rowKey(View[] row, View view, int keyCode, KeyEvent event, boolean inView) {
        if (event.getAction() != KeyEvent.ACTION_DOWN) {
            return keyCode == KeyEvent.KEYCODE_DPAD_UP || keyCode == KeyEvent.KEYCODE_DPAD_DOWN;
        }
        switch (keyCode) {
            case KeyEvent.KEYCODE_DPAD_UP:
                if (!inView) host.focusTopBar();
                return true;
            case KeyEvent.KEYCODE_DPAD_DOWN: {
                GlassCurrentView r = inView ? listenRibbon : ribbon;
                if (r.isFocusable()) r.requestFocus();
                else if (!inView) host.focusDock();
                return true;
            }
            case KeyEvent.KEYCODE_DPAD_LEFT:
            case KeyEvent.KEYCODE_DPAD_RIGHT: {
                View first = null, last = null;
                for (View v : row) {
                    if (v.getVisibility() != View.VISIBLE) continue;
                    if (first == null) first = v;
                    last = v;
                }
                return view == (keyCode == KeyEvent.KEYCODE_DPAD_RIGHT ? last : first);
            }
            default:
                return false;
        }
    }

    /**
     * Seek bar D-pad: Left/Right while merely focused move focus (do not seek). OK enters scrub;
     * in scrub, Left/Right seek 5 s and OK or Back leave scrub without leaving the host.
     */
    private boolean ribbonKey(int keyCode, KeyEvent event, boolean inView) {
        boolean down = event.getAction() == KeyEvent.ACTION_DOWN;
        SeekBarFocus bar = inView ? listenSeek : homeSeek;
        GlassCurrentView r = inView ? listenRibbon : ribbon;
        int act = bar.onKey(keyCode, down);
        switch (act) {
            case SeekBarFocus.MOVE_LEFT:
            case SeekBarFocus.MOVE_RIGHT:
                return false;
            case SeekBarFocus.SEEK_LEFT:
                seek(-1);
                return true;
            case SeekBarFocus.SEEK_RIGHT:
                seek(1);
                return true;
            case SeekBarFocus.ENTER_SCRUB:
            case SeekBarFocus.EXIT_SCRUB:
                r.setScrub(bar.scrub);
                return true;
            case SeekBarFocus.CONSUME:
                return true;
            default:
                break;
        }
        switch (keyCode) {
            case KeyEvent.KEYCODE_DPAD_UP:
                if (down) {
                    bar.reset();
                    r.setScrub(false);
                    focusControl(inView);
                }
                return true;
            case KeyEvent.KEYCODE_DPAD_DOWN:
                if (down) {
                    bar.reset();
                    r.setScrub(false);
                    if (!inView) host.focusDock();
                }
                return true;
            default:
                return false;
        }
    }

    private void ribbonOk(boolean inView) {
        SeekBarFocus bar = inView ? listenSeek : homeSeek;
        GlassCurrentView r = inView ? listenRibbon : ribbon;
        bar.onKey(SeekBarFocus.KEY_OK, true);
        r.setScrub(bar.scrub);
    }

    /** The top bar's focus motion: grow 8% and rise over a shadow, with a hint of spring. */
    private View.OnFocusChangeListener liftListener(Runnable onFocus) {
        float z = 10f * density;
        return (view, focused) -> {
            if (focused && onFocus != null) onFocus.run();
            view.animate().cancel();
            if (!animations) return;
            view.animate().scaleX(focused ? 1.08f : 1f).scaleY(focused ? 1.08f : 1f)
                    .translationZ(focused ? z : 0f)
                    .setDuration(focused ? 320 : 220)
                    .setInterpolator(focused && overshoot ? new OvershootInterpolator(0.8f)
                            : new DecelerateInterpolator(focused ? 2f : 1.5f))
                    .setListener(null).start();
        };
    }

    // ---- listening view --------------------------------------------------------------------------

    /** Back closes the listening view; every key waits while it moves. Scrub Back stays on the bar. */
    boolean dispatchKey(KeyEvent event) {
        if (!inListening) return false;
        int code = event.getKeyCode();
        if (code == KeyEvent.KEYCODE_BACK || code == KeyEvent.KEYCODE_ESCAPE) {
            if (listenSeek.scrub || listenRibbon.isScrub()) {
                if (event.getAction() == KeyEvent.ACTION_DOWN) {
                    listenSeek.reset();
                    listenRibbon.setScrub(false);
                }
                return true;
            }
            if (event.getAction() == KeyEvent.ACTION_UP && !event.isCanceled() && !transitioning) closeListening();
            return true;
        }
        return transitioning && code != KeyEvent.KEYCODE_HOME;
    }

    private void openListening() {
        if (inListening || transitioning || !shown) return;
        inListening = true;
        returnFocus = activity.getCurrentFocus();
        listening.setVisibility(View.VISIBLE);
        listening.setAlpha(1f);
        listenRibbon.setRunning(true);
        // Measure the targets once the view is laid out, then run the transition from Home's artwork and ribbon.
        listening.post(() -> runTransition(true));
    }

    private void closeListening() {
        if (!inListening || transitioning) return;
        homeContent.setVisibility(View.VISIBLE);
        block.setVisibility(View.VISIBLE);
        runTransition(false);
    }

    /**
     * Grows (opening) or shrinks the listening artwork between Home's artwork and its own place, uniformly so the crop
     * stays the same, with the corner radius moving from Home's to its own; the ribbon morphs between the two ribbons'
     * places the same way. Home fades out under it, and the listening view's text and controls fade in after.
     */
    private void runTransition(boolean opening) {
        transitioning = true;
        if (transition != null) transition.cancel();
        Rect from = boundsInRoot(art);
        Rect to = boundsInRoot(listenArt);
        Rect ribbonFrom = boundsInRoot(ribbonFrame);
        Rect ribbonTo = boundsInRoot(listenRibbonFrame);
        float startScale = to.width() > 0 ? from.width() / (float) to.width() : 1f;
        float dx = from.left - to.left, dy = from.top - to.top;
        float rdx = ribbonFrom.left - ribbonTo.left, rdy = ribbonFrom.top - ribbonTo.top;
        float r0 = HOME_ART_RADIUS_DP * density, r1 = LISTEN_ART_RADIUS_DP * density;
        listenArt.setPivotX(0f);
        listenArt.setPivotY(0f);
        listenRibbonFrame.setPivotX(0f);
        listenRibbonFrame.setPivotY(0f);
        art.setAlpha(0f);
        ribbonFrame.setAlpha(0f);
        ribbon.setRunning(false);

        ValueAnimator a = ValueAnimator.ofFloat(0f, 1f);
        a.setDuration(animations ? (opening ? 520 : 440) : 0);
        a.setInterpolator(new PathInterpolator(0.2f, 0f, 0f, 1f));
        a.addUpdateListener(anim -> {
            float f = (float) anim.getAnimatedValue();
            float t = opening ? f : 1f - f;
            float s = lerp(startScale, 1f, t);
            listenArt.setScaleX(s);
            listenArt.setScaleY(s);
            listenArt.setTranslationX(lerp(dx, 0f, t));
            listenArt.setTranslationY(lerp(dy, 0f, t));
            artRadius = lerp(r0, r1, t);
            listenArt.invalidateOutline();
            listenRibbonFrame.setScaleX(1f);
            listenRibbonFrame.setScaleY(1f);
            listenRibbonFrame.setTranslationX(lerp(rdx, 0f, t));
            listenRibbonFrame.setTranslationY(lerp(rdy, 0f, t));
            // The ribbon's times would stretch with it: they fade in once it is nearly in place.
            float late = clamp01((t - 0.55f) / 0.45f);
            listenElapsed.setAlpha(late);
            listenRemaining.setAlpha(late);
            float home = 1f - clamp01(t / 0.6f);
            homeContent.setAlpha(home);
            listenInfo.setAlpha(late);
            listenInfo.setTranslationY((1f - late) * 16f * density);
        });
        a.addListener(new AnimatorListenerAdapter() {
            private boolean cancelled;

            @Override
            public void onAnimationCancel(Animator animation) {
                cancelled = true;
            }

            @Override
            public void onAnimationEnd(Animator animation) {
                if (cancelled) return;
                transitioning = false;
                if (opening) {
                    // Invisible, Home's views can't take focus while the listening view is up.
                    homeContent.setVisibility(View.INVISIBLE);
                    if (!(listenPlay.getVisibility() == View.VISIBLE && listenPlay.requestFocus())) focusControl(true);
                } else {
                    finishClose();
                }
            }
        });
        transition = a;
        a.start();
    }

    private void finishClose() {
        inListening = false;
        transitioning = false;
        listening.setVisibility(View.GONE);
        listenRibbon.setRunning(false);
        homeContent.setVisibility(View.VISIBLE);
        homeContent.setAlpha(1f);
        block.setVisibility(shown ? View.VISIBLE : View.GONE);
        block.setAlpha(1f);
        art.setAlpha(1f);
        flatten(ribbonFrame);
        flatten(ribbon);
        flatten(listenRibbonFrame);
        flatten(listenRibbon);
        ribbonFrame.setAlpha(1f);
        ribbon.setRunning(shown && started);
        View back = returnFocus;
        returnFocus = null;
        if (back != null && back.isShown() && back.isFocusable() && back.requestFocus()) return;
        if (!focusFromTopBar()) host.focusDock();
    }

    /** Leaving Home (or the music stopping) with the listening view up: back to Home at once. */
    private void closeListeningNow() {
        if (!inListening) return;
        if (transition != null) transition.cancel();
        transition = null;
        finishClose();
    }

    private Rect boundsInRoot(View v) {
        Rect r = new Rect(0, 0, v.getWidth(), v.getHeight());
        root.offsetDescendantRectToMyCoords(v, r);
        return r;
    }

    private static float lerp(float a, float b, float t) {
        return a + (b - a) * t;
    }

    private static float clamp01(float v) {
        return Math.max(0f, Math.min(1f, v));
    }

    // ---- artwork and colour ----------------------------------------------------------------------

    /** No artwork: the app's icon, drawn into a square, so the block still has a picture. */
    private Bitmap iconArt() {
        if (controller == null) return null;
        try {
            Drawable icon = activity.getPackageManager().getApplicationIcon(controller.getPackageName());
            int size = Math.round(160 * density);
            Bitmap b = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(b);
            c.drawColor(0xFF1C1C22);
            int inset = size / 5;
            icon.setBounds(inset, inset, size - inset, size - inset);
            icon.draw(c);
            return b;
        } catch (PackageManager.NameNotFoundException e) {
            return null;
        }
    }

    /** A small copy of the cover for colour sampling; never stretched over the wallpaper. */
    static Bitmap sample(Bitmap src) {
        if (src.getConfig() == Bitmap.Config.HARDWARE) src = src.copy(Bitmap.Config.ARGB_8888, false);
        int w = Math.max(1, src.getWidth()), h = Math.max(1, src.getHeight());
        return Bitmap.createScaledBitmap(src, Math.min(48, w), Math.min(27, h), true);
    }

    /** Light wash of the track colour over the wallpaper (~16 %). */
    static Drawable washFor(int rgb) {
        int a = Math.round(WallpaperHome.WASH_ALPHA * 255f);
        return new ColorDrawable((a << 24) | (rgb & 0xFFFFFF));
    }

    /**
     * From the cover: {its average colour, its most vivid colour, its average brightness 0 to 255}. The
     * average tints the dock band and the wash; the vivid colour lights the ribbon.
     */
    private static int[] colours(Bitmap b) {
        int w = b.getWidth(), h = b.getHeight();
        int[] px = new int[w * h];
        b.getPixels(px, 0, w, 0, 0, w, h);
        long r = 0, g = 0, bl = 0;
        int vivid = 0xFFFFFFFF;
        float best = -1f;
        float[] hsv = new float[3];
        for (int i = 0; i < px.length; i += 3) {
            int c = px[i];
            r += (c >> 16) & 0xFF;
            g += (c >> 8) & 0xFF;
            bl += c & 0xFF;
            Color.colorToHSV(c, hsv);
            float score = hsv[1] * hsv[2];
            if (score > best) {
                best = score;
                vivid = c;
            }
        }
        int n = (px.length + 2) / 3;
        int avg = 0xFF000000 | (int) (r / n) << 16 | (int) (g / n) << 8 | (int) (bl / n);
        int lum = (int) ((r / n) * 0.299 + (g / n) * 0.587 + (bl / n) * 0.114);
        if (best < 0.12f) vivid = 0xFFFFFFFF;   // a grey cover: white light
        return new int[] {avg, vivid, lum};
    }

    private static int blend(int a, int b, float t) {
        int ar = (a >> 16) & 0xFF, ag = (a >> 8) & 0xFF, ab = a & 0xFF;
        int br = (b >> 16) & 0xFF, bg = (b >> 8) & 0xFF, bb = b & 0xFF;
        return 0xFF000000 | Math.round(ar + (br - ar) * t) << 16 | Math.round(ag + (bg - ag) * t) << 8
                | Math.round(ab + (bb - ab) * t);
    }
}
