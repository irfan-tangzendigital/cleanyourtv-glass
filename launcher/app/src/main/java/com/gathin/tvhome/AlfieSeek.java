package com.gathin.tvhome;

import android.media.session.PlaybackState;
import android.view.KeyEvent;

/**
 * Alfie home now-playing seeker: focused LEFT/RIGHT step ±10 s, clamped to the
 * track, through {@code seekTo}. The default Home strip still uses 5 s scrub.
 */
final class AlfieSeek {

    static final long STEP_MS = 10_000L;

    interface Transport {
        void seekTo(long positionMs);
    }

    private AlfieSeek() {
    }

    static boolean canSeek(long actions, long duration) {
        return duration > 0 && (actions & PlaybackState.ACTION_SEEK_TO) != 0;
    }

    /** Position after one ±10 s step, clamped to {@code 0..duration}. */
    static long target(long position, long duration, int dir) {
        if (duration < 0) duration = 0;
        if (position < 0) position = 0;
        long t = position + (long) dir * STEP_MS;
        if (t < 0) t = 0;
        if (t > duration) t = duration;
        return t;
    }

    /**
     * LEFT/RIGHT on the focused seeker. Calls {@link Transport#seekTo} when the
     * session allows it. Consumes the key so focus does not leave the bar.
     */
    static boolean onKey(int code, int action, boolean focused, long position, long duration,
            long actions, Transport transport) {
        if (!focused) return false;
        if (code != KeyEvent.KEYCODE_DPAD_LEFT && code != KeyEvent.KEYCODE_DPAD_RIGHT) return false;
        if (action != KeyEvent.ACTION_DOWN && action != KeyEvent.ACTION_UP) return false;
        if (action == KeyEvent.ACTION_DOWN && canSeek(actions, duration) && transport != null) {
            int dir = code == KeyEvent.KEYCODE_DPAD_RIGHT ? 1 : -1;
            transport.seekTo(target(position, duration, dir));
        }
        return true;
    }
}
