package com.gathin.tvhome;

import android.app.NotificationManager;
import android.content.ComponentName;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.media.MediaMetadata;
import android.media.session.MediaController;
import android.media.session.MediaSessionManager;
import android.media.session.PlaybackState;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.SystemClock;
import android.provider.Settings;
import android.util.Log;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

/**
 * Which media session counts as "now playing", shared by Home's player ({@link NowPlaying}) and the Control Center's
 * tile so both always show the same app. The sessions come from MediaSessionManager, which hands them only to an
 * enabled notification listener (MediaListener).
 */
final class MediaSessions {

    private static final String TAG = "MediaSessions";
    static final String NP_TAG = "GlassNP";
    /** Last GlassNP line, for tests. */
    static String lastLog = "";
    /** A paused session stays shown this long, then steps aside (apps like Spotify keep it for days). */
    static final long PAUSED_KEEP_MS = 10 * 60_000;
    private static final Executor ART_IO = Executors.newSingleThreadExecutor();

    private MediaSessions() {
    }

    static ComponentName listener(Context context) {
        return new ComponentName(context, MediaListener.class);
    }

    /**
     * True when MediaListener is an enabled notification listener. Sideloaded Glass cannot use
     * {@code MEDIA_CONTENT_CONTROL} (signature|privileged); {@code cmd notification allow_listener}
     * is the grant that works.
     */
    static boolean listenerGranted(Context ctx) {
        if (ctx == null) return false;
        try {
            ComponentName me = listener(ctx);
            if (Build.VERSION.SDK_INT >= 27) {
                NotificationManager nm = ctx.getSystemService(NotificationManager.class);
                if (nm != null) return nm.isNotificationListenerAccessGranted(me);
            }
            String flat = Settings.Secure.getString(ctx.getContentResolver(),
                    "enabled_notification_listeners");
            if (flat == null || flat.isEmpty()) return false;
            String full = me.flattenToString();
            String shortName = me.flattenToShortString();
            for (String s : flat.split(":")) {
                if (full.equalsIgnoreCase(s) || shortName.equalsIgnoreCase(s)) return true;
            }
            return false;
        } catch (RuntimeException e) {
            return false;
        }
    }

    /**
     * One GlassNP line: granted, session count (or the exception), each package/state/title.
     * Unchanged lines are not logged again.
     */
    static String logGlassNp(Context ctx, MediaSessionManager msm) {
        boolean granted = listenerGranted(ctx);
        StringBuilder sb = new StringBuilder();
        sb.append("granted=").append(granted);
        try {
            List<MediaController> list = msm == null ? null : msm.getActiveSessions(listener(ctx));
            int n = list == null ? 0 : list.size();
            sb.append(" n=").append(n);
            if (list != null) {
                for (MediaController c : list) {
                    PlaybackState st = c.getPlaybackState();
                    MediaMetadata md = c.getMetadata();
                    String title = md == null ? "" : md.getString(MediaMetadata.METADATA_KEY_TITLE);
                    sb.append(" {").append(c.getPackageName())
                            .append(" state=").append(stateName(st))
                            .append(" title=").append(title == null ? "" : title)
                            .append('}');
                }
            }
        } catch (SecurityException e) {
            sb.append(" n=SecurityException");
        } catch (RuntimeException e) {
            sb.append(" n=").append(e.getClass().getSimpleName());
        }
        String line = sb.toString();
        if (!line.equals(lastLog)) {
            lastLog = line;
            Log.i(NP_TAG, line);
        }
        return line;
    }

    static String stateName(PlaybackState s) {
        if (s == null) return "none";
        switch (s.getState()) {
            case PlaybackState.STATE_PLAYING:
                return "PLAYING";
            case PlaybackState.STATE_PAUSED:
                return "PAUSED";
            case PlaybackState.STATE_BUFFERING:
                return "BUFFERING";
            case PlaybackState.STATE_STOPPED:
                return "STOPPED";
            case PlaybackState.STATE_CONNECTING:
                return "CONNECTING";
            default:
                return String.valueOf(s.getState());
        }
    }

    /** The active sessions, or none without notification access. */
    static List<MediaController> active(MediaSessionManager sessions, ComponentName listener) {
        if (sessions == null) return new ArrayList<>();
        try {
            return sessions.getActiveSessions(listener);
        } catch (SecurityException e) {
            return new ArrayList<>();
        }
    }

    /** The session to show: the first one playing, else the first paused one with a track; null for none. */
    static MediaController choose(List<MediaController> list) {
        MediaController best = null;
        if (list == null) return null;
        for (MediaController c : list) {
            PlaybackState s = c.getPlaybackState();
            if (s == null) continue;
            int st = s.getState();
            if (st == PlaybackState.STATE_PLAYING || st == PlaybackState.STATE_BUFFERING) return c;
            if (best == null && st == PlaybackState.STATE_PAUSED && !pausedTooLong(s) && hasTrack(c.getMetadata())) best = c;
        }
        return best;
    }

    /** Playing, paused, buffering or connecting, with a track that hasn't been paused too long. */
    static boolean showable(MediaController c) {
        if (c == null) return false;
        PlaybackState state = c.getPlaybackState();
        int st = state == null ? PlaybackState.STATE_NONE : state.getState();
        boolean active = st == PlaybackState.STATE_PLAYING || st == PlaybackState.STATE_PAUSED
                || st == PlaybackState.STATE_BUFFERING || st == PlaybackState.STATE_CONNECTING;
        return active && !pausedTooLong(state) && hasTrack(c.getMetadata());
    }

    static boolean pausedTooLong(PlaybackState s) {
        return s != null && s.getState() == PlaybackState.STATE_PAUSED && s.getLastPositionUpdateTime() > 0
                && SystemClock.elapsedRealtime() - s.getLastPositionUpdateTime() > PAUSED_KEEP_MS;
    }

    static boolean hasTrack(MediaMetadata m) {
        return m != null && m.getString(MediaMetadata.METADATA_KEY_TITLE) != null;
    }

    static boolean isPlaying(PlaybackState s) {
        return s != null && (s.getState() == PlaybackState.STATE_PLAYING || s.getState() == PlaybackState.STATE_BUFFERING);
    }

    static String firstOf(MediaMetadata meta, String... keys) {
        for (String k : keys) {
            String v = meta.getString(k);
            if (v != null && !v.isEmpty()) return v;
        }
        return null;
    }

    static String artist(MediaMetadata meta) {
        return firstOf(meta, MediaMetadata.METADATA_KEY_ARTIST, MediaMetadata.METADATA_KEY_ALBUM_ARTIST,
                MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE);
    }

    static long duration(MediaMetadata m) {
        return m == null ? 0 : Math.max(0, m.getLong(MediaMetadata.METADATA_KEY_DURATION));
    }

    /** Where the track is now: the session's last position moved on by the time since, at its speed. */
    static long position(PlaybackState s, long duration) {
        if (s == null) return 0;
        long pos = s.getPosition();
        if (s.getState() == PlaybackState.STATE_PLAYING && s.getLastPositionUpdateTime() > 0) {
            pos += (long) ((SystemClock.elapsedRealtime() - s.getLastPositionUpdateTime()) * s.getPlaybackSpeed());
        }
        return Math.max(0, duration > 0 ? Math.min(pos, duration) : pos);
    }

    /** Bitmap in the metadata: ART, then ALBUM_ART, then DISPLAY_ICON. */
    static Bitmap bitmapArt(MediaMetadata meta) {
        if (meta == null) return null;
        for (String k : ArtworkPick.BITMAP_KEYS) {
            Bitmap b = meta.getBitmap(k);
            if (b != null && !b.isRecycled()) return b;
        }
        return null;
    }

    /** First local artwork URI: ART_URI, ALBUM_ART_URI, DISPLAY_ICON_URI. */
    static String artUri(MediaMetadata meta) {
        if (meta == null) return null;
        for (String k : ArtworkPick.URI_KEYS) {
            String s = meta.getString(k);
            if (ArtworkPick.localUri(s)) return s;
        }
        return null;
    }

    /** Decode a local artwork URI; never http(s). Call off the main thread. */
    static Bitmap decodeUri(Context context, String value) {
        if (!ArtworkPick.localUri(value) || context == null) return null;
        Uri uri = Uri.parse(value);
        try (InputStream in = context.getContentResolver().openInputStream(uri)) {
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inSampleSize = 2;
            return BitmapFactory.decodeStream(in, null, o);
        } catch (Exception e) {
            Log.i(TAG, "artwork " + uri + ": " + e);
            return null;
        }
    }

    /** Decode {@code uri} off the main thread and post the bitmap (or null) to {@code handler}. */
    static void decodeUriAsync(Context context, String uri, Handler handler, Consumer<Bitmap> done) {
        ART_IO.execute(() -> {
            Bitmap b = decodeUri(context, uri);
            handler.post(() -> done.accept(b));
        });
    }
}
