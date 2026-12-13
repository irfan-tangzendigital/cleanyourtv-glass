package com.gathin.tvhome;

import android.media.session.PlaybackState;
import android.view.KeyEvent;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/** Alfie home seeker: focused LEFT/RIGHT call seekTo ±10 s, clamped to the track. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 30)
public class AlfieSeekTest {

    private static final long POS = 138_000L;
    private static final long DUR = 239_000L;
    private static final long SEEK = PlaybackState.ACTION_SEEK_TO;

    @Test
    public void focusedSeekerLeftRightCallsSeekTo() {
        long[] got = {-1L};
        AlfieSeek.Transport t = ms -> got[0] = ms;
        assertTrue(AlfieSeek.onKey(KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.ACTION_DOWN, true,
                POS, DUR, SEEK, t));
        assertEquals(128_000L, got[0]);
        assertTrue(AlfieSeek.onKey(KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.ACTION_DOWN, true,
                POS, DUR, SEEK, t));
        assertEquals(148_000L, got[0]);
    }

    @Test
    public void seekToClampedToZeroAndDuration() {
        long[] got = {-1L};
        AlfieSeek.Transport t = ms -> got[0] = ms;
        AlfieSeek.onKey(KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.ACTION_DOWN, true,
                5_000L, DUR, SEEK, t);
        assertEquals(0L, got[0]);
        AlfieSeek.onKey(KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.ACTION_DOWN, true,
                235_000L, DUR, SEEK, t);
        assertEquals(DUR, got[0]);
        assertEquals(0L, AlfieSeek.target(0, 0, 1));
        assertEquals(10_000L, AlfieSeek.target(0, 60_000, 1));
    }

    @Test
    public void noSeekWithoutActionOrFocus() {
        long[] got = {-1L};
        AlfieSeek.Transport t = ms -> got[0] = ms;
        assertTrue(AlfieSeek.onKey(KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.ACTION_DOWN, true,
                POS, DUR, 0, t));
        assertEquals(-1L, got[0]);
        assertFalse(AlfieSeek.onKey(KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.ACTION_DOWN, false,
                POS, DUR, SEEK, t));
        assertEquals(-1L, got[0]);
        assertFalse(AlfieSeek.onKey(KeyEvent.KEYCODE_DPAD_UP, KeyEvent.ACTION_DOWN, true,
                POS, DUR, SEEK, t));
        assertTrue(AlfieSeek.canSeek(SEEK, DUR));
        assertFalse(AlfieSeek.canSeek(0, DUR));
        assertFalse(AlfieSeek.canSeek(SEEK, 0));
    }
}
