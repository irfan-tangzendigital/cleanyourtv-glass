package com.gathin.tvhome;

import android.media.session.MediaController;
import android.media.session.PlaybackState;
import android.util.Log;
import android.view.KeyEvent;

/**
 * Home now-playing transport: {@link MediaController#getTransportControls()} when the
 * session advertises the action, else media-key {@code ACTION_DOWN} + {@code ACTION_UP}
 * ({@link MediaController#dispatchMediaButtonEvent} then
 * {@code AudioManager.dispatchMediaKeyEvent}). Spotify TV / YouTube TV often omit
 * {@code ACTION_PLAY}/{@code ACTION_PAUSE} or throw from transport.
 */
final class MediaTransport {

    static final String TAG = "GlassNP";
    /** Last GlassNP press/seek line, for tests. */
    static String lastLog = "";

    enum Button { PLAY_PAUSE, PREV, NEXT, SEEK }

    interface Controller {
        String pkg();
        int state();
        long actions();
        void play();
        void pause();
        void skipPrevious();
        void skipNext();
        void seekTo(long positionMs);
        boolean dispatchMediaButton(KeyEvent event);
    }

    interface MediaKeys {
        void dispatch(KeyEvent event);
    }

    private MediaTransport() {
    }

    static Controller from(MediaController c) {
        if (c == null) return null;
        return new Controller() {
            @Override public String pkg() {
                try {
                    String p = c.getPackageName();
                    return p == null ? "" : p;
                } catch (RuntimeException e) {
                    return "";
                }
            }

            @Override public int state() {
                try {
                    PlaybackState s = c.getPlaybackState();
                    return s == null ? 0 : s.getState();
                } catch (RuntimeException e) {
                    return 0;
                }
            }

            @Override public long actions() {
                try {
                    PlaybackState s = c.getPlaybackState();
                    return s == null ? 0 : s.getActions();
                } catch (RuntimeException e) {
                    return 0;
                }
            }

            @Override public void play() {
                c.getTransportControls().play();
            }

            @Override public void pause() {
                c.getTransportControls().pause();
            }

            @Override public void skipPrevious() {
                c.getTransportControls().skipToPrevious();
            }

            @Override public void skipNext() {
                c.getTransportControls().skipToNext();
            }

            @Override public void seekTo(long positionMs) {
                c.getTransportControls().seekTo(positionMs);
            }

            @Override public boolean dispatchMediaButton(KeyEvent event) {
                return c.dispatchMediaButtonEvent(event);
            }
        };
    }

    static boolean isPlaying(int state) {
        return state == PlaybackState.STATE_PLAYING
                || state == PlaybackState.STATE_BUFFERING;
    }

    static boolean canTransport(Button button, long actions, boolean playing) {
        if (button == null) return false;
        switch (button) {
            case PLAY_PAUSE:
                long playOrPause = playing ? PlaybackState.ACTION_PAUSE : PlaybackState.ACTION_PLAY;
                return (actions & PlaybackState.ACTION_PLAY_PAUSE) != 0
                        || (actions & playOrPause) != 0;
            case PREV:
                return (actions & PlaybackState.ACTION_SKIP_TO_PREVIOUS) != 0;
            case NEXT:
                return (actions & PlaybackState.ACTION_SKIP_TO_NEXT) != 0;
            case SEEK:
                return (actions & PlaybackState.ACTION_SEEK_TO) != 0;
            default:
                return false;
        }
    }

    static int mediaKeyCode(Button button) {
        if (button == Button.PLAY_PAUSE) return KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE;
        if (button == Button.PREV) return KeyEvent.KEYCODE_MEDIA_PREVIOUS;
        if (button == Button.NEXT) return KeyEvent.KEYCODE_MEDIA_NEXT;
        return 0;
    }

    static String fire(Button button, Controller controller, MediaKeys keys) {
        return fire(button, controller, keys, -1L);
    }

    /**
     * Run transport when advertised; otherwise media-key DOWN+UP. Logs one
     * {@code GlassNP} line: button, bound package, state/actions, path
     * ({@code transport} or {@code mediaKey}).
     */
    static String fire(Button button, Controller controller, MediaKeys keys, long seekToMs) {
        if (button == null) button = Button.PLAY_PAUSE;
        String pkg = "";
        int state = 0;
        long actions = 0;
        if (controller != null) {
            pkg = controller.pkg() == null ? "" : controller.pkg();
            state = controller.state();
            actions = controller.actions();
        }
        boolean playing = isPlaying(state);
        String path = "none";
        boolean done = false;
        boolean advertised = canTransport(button, actions, playing);
        if (controller != null && (advertised || button == Button.SEEK)) {
            try {
                runTransport(button, controller, playing, seekToMs);
                done = true;
                path = advertised ? "transport" : "seekToUnadvertised";
            } catch (RuntimeException e) {
                path = "transportThrow";
            }
        }
        if (!done && button != Button.SEEK) {
            sendMediaKeys(button, controller, keys);
            path = "none".equals(path) ? "mediaKey" : path + "+mediaKey";
        }
        lastLog = "press=" + button
                + " bound=" + (controller != null)
                + " pkg=" + pkg
                + " state=" + stateLabel(state)
                + " actions=" + actions
                + " path=" + path;
        Log.i(TAG, lastLog);
        return path;
    }

    static String stateLabel(int state) {
        switch (state) {
            case PlaybackState.STATE_NONE:
                return "none";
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
                return String.valueOf(state);
        }
    }

    private static void runTransport(Button button, Controller c, boolean playing, long seekToMs) {
        switch (button) {
            case PLAY_PAUSE:
                if (playing) c.pause();
                else c.play();
                break;
            case PREV:
                c.skipPrevious();
                break;
            case NEXT:
                c.skipNext();
                break;
            case SEEK:
                c.seekTo(seekToMs);
                break;
        }
    }

    /**
     * {@link MediaController#dispatchMediaButtonEvent} first when a controller is
     * bound, then {@code AudioManager.dispatchMediaKeyEvent} for both DOWN and UP.
     */
    static void sendMediaKeys(Button button, Controller controller, MediaKeys keys) {
        int code = mediaKeyCode(button);
        if (code == 0) return;
        KeyEvent down = new KeyEvent(KeyEvent.ACTION_DOWN, code);
        KeyEvent up = new KeyEvent(KeyEvent.ACTION_UP, code);
        boolean viaController = false;
        if (controller != null) {
            try {
                boolean d = controller.dispatchMediaButton(down);
                boolean u = controller.dispatchMediaButton(up);
                viaController = d && u;
            } catch (RuntimeException ignored) {
                viaController = false;
            }
        }
        if (!viaController && keys != null) {
            keys.dispatch(down);
            keys.dispatch(up);
        }
    }
}
