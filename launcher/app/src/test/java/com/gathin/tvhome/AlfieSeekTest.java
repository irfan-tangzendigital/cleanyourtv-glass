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
    public void seekToWithoutAdvertisedActionStillTries() {
        long[] got = {-1L};
        AlfieSeek.Transport t = ms -> got[0] = ms;
        assertTrue(AlfieSeek.onKey(KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.ACTION_DOWN, true,
                POS, DUR, 0, t));
        assertEquals(148_000L, got[0]);
        assertFalse(AlfieSeek.canSeek(0, DUR));
        assertTrue(AlfieSeek.canSeek(SEEK, DUR));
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
        assertEquals(10_000L, AlfieSeek.target(0, 0, 1));
        assertEquals(10_000L, AlfieSeek.target(0, 60_000, 1));
        assertEquals(0L, AlfieSeek.target(3_000, 0, -1));
    }

    @Test
    public void noSeekWithoutFocus() {
        long[] got = {-1L};
        AlfieSeek.Transport t = ms -> got[0] = ms;
        assertFalse(AlfieSeek.onKey(KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.ACTION_DOWN, false,
                POS, DUR, SEEK, t));
        assertEquals(-1L, got[0]);
        assertFalse(AlfieSeek.onKey(KeyEvent.KEYCODE_DPAD_UP, KeyEvent.ACTION_DOWN, true,
                POS, DUR, SEEK, t));
        assertFalse(AlfieSeek.canSeek(SEEK, 0));
    }

    @Test
    public void currentPositionExtrapolatesWhenPlayingAndClamps() {
        long now = 10_000L;
        long last = 8_000L;
        assertEquals(140_000L, NowPlaying.currentPosition(PlaybackState.STATE_PLAYING,
                138_000L, last, 1f, now, 239_000L));
        assertEquals(138_000L, NowPlaying.currentPosition(PlaybackState.STATE_PAUSED,
                138_000L, last, 1f, now, 239_000L));
        assertEquals(138_000L, NowPlaying.currentPosition(PlaybackState.STATE_STOPPED,
                138_000L, last, 1f, now, 239_000L));
        assertEquals(239_000L, NowPlaying.currentPosition(PlaybackState.STATE_PLAYING,
                238_000L, last, 1f, now, 239_000L));
        assertEquals(4_000L, NowPlaying.currentPosition(PlaybackState.STATE_PLAYING,
                2_000L, last, 1f, now, 0));
        assertEquals(0L, NowPlaying.clampPosition(-12, 100));
        assertEquals(138_000L, NowPlaying.currentPosition(PlaybackState.STATE_PLAYING,
                138_000L, last, -1f, now, 239_000L));
        assertEquals(1000L, NowPlaying.TICK_MS);
    }
}
