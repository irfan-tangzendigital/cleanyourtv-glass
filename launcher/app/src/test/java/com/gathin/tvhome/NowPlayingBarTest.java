package com.gathin.tvhome;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/** Home's now-playing bar is a straight round-rect; no arch, rotation or scale. */
public class NowPlayingBarTest {

    @Test
    public void trackAndPlayedShareOneHorizontalBand() {
        NowPlayingBar.Layout bar = NowPlayingBar.layout(960, 80, 2f, 0.5f);
        assertEquals(bar.top, 34f, 0.01f);
        assertEquals(bar.bottom, 46f, 0.01f);
        assertEquals(bar.height(), 12f, 0.01f);
        assertEquals(bar.radius, bar.height() / 2f, 0.01f);
        assertEquals(bar.playedRight, (bar.left + bar.right) / 2f, 0.01f);
        assertTrue(bar.known);
    }

    @Test
    public void unknownLengthHasNoPlayedFill() {
        NowPlayingBar.Layout bar = NowPlayingBar.layout(400, 40, 1f, -1f);
        assertFalse(bar.known);
        assertEquals(bar.playedRight, bar.left, 0.01f);
        assertEquals(bar.top, bar.bottom - bar.height(), 0.01f);
    }

    @Test
    public void barViewsAreNotRotatedOrScaled() {
        assertTrue(NowPlayingBar.isFlat(0f, 0f, 0f, 1f, 1f));
        assertFalse(NowPlayingBar.isFlat(12f, 0f, 0f, 1f, 1f));
        assertFalse(NowPlayingBar.isFlat(0f, 8f, 0f, 1f, 1f));
        assertFalse(NowPlayingBar.isFlat(0f, 0f, 15f, 1f, 1f));
        assertFalse(NowPlayingBar.isFlat(0f, 0f, 0f, 1.1f, 1f));
        assertFalse(NowPlayingBar.isFlat(0f, 0f, 0f, 1f, 0.9f));
    }

    @Test
    public void timestampsSitBelowTheBarAlignedToItsEnds() {
        NowPlayingBar.Layout bar = NowPlayingBar.layout(960, 80, 2f, 0.5f);
        NowPlayingBar.Times times = NowPlayingBar.times(bar, 2f, 180_000);
        assertTrue("elapsed must sit under the bar", times.elapsedTop >= bar.bottom);
        assertTrue("duration must sit under the bar", times.durationTop >= bar.bottom);
        assertEquals(bar.left, times.elapsedLeft, 0.01f);
        assertEquals(bar.right, times.durationRight, 0.01f);
        assertTrue(times.durationVisible);
        assertFalse(NowPlayingBar.times(bar, 2f, 0).durationVisible);
        assertFalse(NowPlayingBar.times(bar, 2f, -1).durationVisible);
        assertTrue(NowPlayingBar.isFlat(0f, 0f, 0f, 1f, 1f));
    }
}
