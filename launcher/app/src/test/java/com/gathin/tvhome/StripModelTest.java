package com.gathin.tvhome;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/** Widget-strip page model, rotation, keys, inner Now Playing controls, seek clamp. */
public class StripModelTest {

    @Test
    public void pagesAddAndRemoveNowPlaying() {
        StripModel m = ready();
        assertEquals(2, m.pageCount());
        assertEquals(StripModel.PAGE_WEATHER, m.page());
        m.setPlaying(true, 0);
        assertEquals(3, m.pageCount());
        assertEquals(StripModel.PAGE_NOW_PLAYING, m.pageAt(0));
        assertEquals(StripModel.PAGE_NOW_PLAYING, m.page());
        m.setPlaying(false, 1_000);
        assertEquals(2, m.pageCount());
        assertEquals(StripModel.PAGE_WEATHER, m.page());
        assertFalse(m.inner);
        assertFalse(m.manual);
    }

    @Test
    public void playbackWhileManualPickKeepsThePage() {
        StripModel m = ready();
        m.setFocused(true, 0);
        assertEquals(StripModel.ACT_SLIDE, m.onKey(StripModel.KEY_RIGHT, true));
        assertEquals(StripModel.PAGE_PRAYER, m.page());
        assertTrue(m.manual);
        m.setPlaying(true, 10);
        assertEquals(StripModel.PAGE_PRAYER, m.page());
        assertEquals(2, m.index);
    }

    @Test
    public void playbackStopWhileInnerDropsToOuterOnNextPage() {
        StripModel m = ready();
        m.setPlaying(true, 0);
        m.setFocused(true, 0);
        assertEquals(StripModel.ACT_ENTER, m.onKey(StripModel.KEY_OK, true));
        assertTrue(m.inner);
        m.setPlaying(false, 50);
        assertFalse(m.inner);
        assertEquals(StripModel.PAGE_WEATHER, m.page());
        assertTrue(m.focused);
    }

    @Test
    public void manualPickPausesThenResumesAfter30s() {
        StripModel m = ready();
        m.setFocused(true, 0);
        m.onKey(StripModel.KEY_RIGHT, true);
        assertEquals(StripModel.PAGE_PRAYER, m.page());
        m.setFocused(false, 1_000);
        assertEquals(1_000 + StripModel.RESUME_MS, m.resumeAt);
        assertFalse(m.tick(1_000 + 10_000));
        assertTrue(m.manual);
        assertFalse(m.tick(1_000 + StripModel.RESUME_MS - 1));
        assertFalse(m.tick(1_000 + StripModel.RESUME_MS));
        assertFalse(m.manual);
        assertTrue(m.tick(1_000 + StripModel.RESUME_MS + StripModel.ROTATE_MS));
        assertEquals(StripModel.PAGE_WEATHER, m.page());
    }

    @Test
    public void rotationSkipsNowPlayingDefaultAndWalksWeatherPrayer() {
        StripModel m = ready();
        m.tick(0);
        assertTrue(m.tick(StripModel.ROTATE_MS));
        assertEquals(StripModel.PAGE_PRAYER, m.page());
        assertTrue(m.tick(StripModel.ROTATE_MS * 2));
        assertEquals(StripModel.PAGE_WEATHER, m.page());
        m.setPlaying(true, 0);
        assertEquals(StripModel.PAGE_NOW_PLAYING, m.page());
        assertFalse(m.tick(StripModel.ROTATE_MS * 3));
        assertEquals(StripModel.PAGE_NOW_PLAYING, m.page());
    }

    @Test
    public void leftRightConsumedInStripAndStopAtEnds() {
        StripModel m = ready();
        m.setFocused(true, 0);
        assertEquals(StripModel.PAGE_WEATHER, m.page());
        assertEquals(StripModel.ACT_CONSUMED, m.onKey(StripModel.KEY_LEFT, true));
        assertEquals(0, m.index);
        assertEquals(StripModel.ACT_CONSUMED, m.onKey(StripModel.KEY_LEFT, false));
        assertEquals(StripModel.ACT_SLIDE, m.onKey(StripModel.KEY_RIGHT, true));
        assertEquals(StripModel.PAGE_PRAYER, m.page());
        assertEquals(StripModel.ACT_CONSUMED, m.onKey(StripModel.KEY_RIGHT, true));
        assertEquals(StripModel.PAGE_PRAYER, m.page());
    }

    @Test
    public void upDownNotConsumedAtOuter() {
        StripModel m = ready();
        m.setFocused(true, 0);
        assertEquals(StripModel.ACT_LEAVE, m.onKey(StripModel.KEY_UP, true));
        assertEquals(StripModel.ACT_LEAVE, m.onKey(StripModel.KEY_DOWN, true));
        assertEquals(StripModel.ACT_NONE, m.onKey(StripModel.KEY_BACK, true));
        assertTrue(m.focused);
        assertFalse(m.inner);
    }

    @Test
    public void innerEnterExitOkBackUpDown() {
        StripModel m = ready();
        m.setPlaying(true, 0);
        m.setFocused(true, 0);
        assertEquals(StripModel.ACT_ENTER, m.onKey(StripModel.KEY_OK, true));
        assertTrue(m.inner);
        assertEquals(StripModel.CTRL_PLAY, m.control);
        assertEquals(StripModel.ACT_CONSUMED, m.onKey(StripModel.KEY_OK, false));
        assertEquals(StripModel.ACT_EXIT, m.onKey(StripModel.KEY_BACK, true));
        assertFalse(m.inner);
        assertEquals(StripModel.ACT_CONSUMED, m.onKey(StripModel.KEY_BACK, false));
        m.onKey(StripModel.KEY_OK, true);
        assertEquals(StripModel.ACT_EXIT, m.onKey(StripModel.KEY_UP, true));
        assertFalse(m.inner);
        m.onKey(StripModel.KEY_OK, true);
        assertEquals(StripModel.ACT_EXIT, m.onKey(StripModel.KEY_DOWN, true));
        assertFalse(m.inner);
        assertTrue(m.focused);
    }

    @Test
    public void innerControlTraversalAndOkDispatchesTransport() {
        StripModel m = ready();
        m.setPlaying(true, 0);
        m.setFocused(true, 0);
        m.onKey(StripModel.KEY_OK, true);
        assertEquals(StripModel.ACT_PLAY, m.onKey(StripModel.KEY_OK, true));
        assertEquals(StripModel.ACT_CONSUMED, m.onKey(StripModel.KEY_LEFT, true));
        assertEquals(StripModel.CTRL_PREV, m.control);
        assertEquals(StripModel.ACT_PREV, m.onKey(StripModel.KEY_OK, true));
        m.onKey(StripModel.KEY_RIGHT, true);
        m.onKey(StripModel.KEY_RIGHT, true);
        assertEquals(StripModel.CTRL_NEXT, m.control);
        assertEquals(StripModel.ACT_NEXT, m.onKey(StripModel.KEY_OK, true));
        m.onKey(StripModel.KEY_RIGHT, true);
        assertEquals(StripModel.CTRL_SEEK, m.control);
        assertFalse(m.seek.scrub);
        assertEquals(StripModel.ACT_CONSUMED, m.onKey(StripModel.KEY_LEFT, true));
        assertEquals(StripModel.CTRL_NEXT, m.control);
        m.onKey(StripModel.KEY_RIGHT, true);
        assertEquals(StripModel.CTRL_SEEK, m.control);
        assertEquals(StripModel.ACT_CONSUMED, m.onKey(StripModel.KEY_RIGHT, true));
        assertEquals(StripModel.CTRL_SEEK, m.control);
        assertFalse(m.seek.scrub);
    }

    @Test
    public void seekBarFocusThenScrubStateMachine() {
        StripModel m = ready();
        m.setPlaying(true, 0);
        m.setFocused(true, 0);
        assertEquals(StripModel.ACT_ENTER, m.onKey(StripModel.KEY_OK, true));
        assertEquals(StripModel.CTRL_PLAY, m.control);
        assertEquals(StripModel.ACT_CONSUMED, m.onKey(StripModel.KEY_RIGHT, true));
        assertEquals(StripModel.CTRL_NEXT, m.control);
        assertEquals(StripModel.ACT_CONSUMED, m.onKey(StripModel.KEY_RIGHT, true));
        assertEquals(StripModel.CTRL_SEEK, m.control);
        assertFalse(m.seek.scrub);
        assertEquals("left while merely focused must leave the seek bar",
                StripModel.ACT_CONSUMED, m.onKey(StripModel.KEY_LEFT, true));
        assertEquals(StripModel.CTRL_NEXT, m.control);
        m.onKey(StripModel.KEY_RIGHT, true);
        assertEquals(StripModel.ACT_CONSUMED, m.onKey(StripModel.KEY_OK, true));
        assertTrue(m.seek.scrub);
        assertTrue(m.inner);
        assertEquals(StripModel.CTRL_SEEK, m.control);
        assertEquals(StripModel.ACT_SEEK, m.onKey(StripModel.KEY_LEFT, true));
        assertEquals(-1, m.seekDir);
        assertEquals(StripModel.ACT_SEEK, m.onKey(StripModel.KEY_RIGHT, true));
        assertEquals(1, m.seekDir);
        assertEquals(StripModel.ACT_SEEK, m.onKey(StripModel.KEY_RIGHT, true));
        assertEquals(1, m.seekDir);
        assertEquals(StripModel.CTRL_SEEK, m.control);
        assertTrue(m.inner);
        assertEquals(StripModel.ACT_CONSUMED, m.onKey(StripModel.KEY_OK, true));
        assertFalse(m.seek.scrub);
        assertTrue("OK must leave scrub without leaving the widget", m.inner);
        assertEquals(StripModel.CTRL_SEEK, m.control);
        assertEquals(StripModel.ACT_CONSUMED, m.onKey(StripModel.KEY_OK, true));
        assertTrue(m.seek.scrub);
        assertEquals(StripModel.ACT_CONSUMED, m.onKey(StripModel.KEY_BACK, true));
        assertFalse(m.seek.scrub);
        assertTrue("Back in scrub must stay inside the widget", m.inner);
        assertEquals(StripModel.CTRL_SEEK, m.control);
        assertEquals(StripModel.ACT_CONSUMED, m.onKey(StripModel.KEY_LEFT, true));
        assertEquals(StripModel.CTRL_NEXT, m.control);
        assertEquals(StripModel.ACT_EXIT, m.onKey(StripModel.KEY_BACK, true));
        assertFalse(m.inner);
        assertFalse(m.seek.scrub);
    }

    @Test
    public void seekClampedToZeroAndDuration() {
        assertEquals(5_000, StripModel.seekTo(0, 60_000, 1));
        assertEquals(0, StripModel.seekTo(4_000, 60_000, -1));
        assertEquals(60_000, StripModel.seekTo(56_000, 60_000, 1));
        assertEquals(0, StripModel.seekTo(0, 0, -1));
        assertEquals(0, StripModel.seekTo(0, 0, 1));
        assertEquals(10_000, StripModel.seekTo(5_000, 30_000, 1));
        assertEquals(15_000, StripModel.seekTo(StripModel.seekTo(StripModel.seekTo(0, 60_000, 1), 60_000, 1), 60_000, 1));
    }

    @Test
    public void okIsNoOpOnWeatherAndPrayer() {
        StripModel m = ready();
        m.setFocused(true, 0);
        assertEquals(StripModel.PAGE_WEATHER, m.page());
        assertEquals(StripModel.ACT_CONSUMED, m.onKey(StripModel.KEY_OK, true));
        assertFalse(m.inner);
        m.onKey(StripModel.KEY_RIGHT, true);
        assertEquals(StripModel.PAGE_PRAYER, m.page());
        assertEquals(StripModel.ACT_CONSUMED, m.onKey(StripModel.KEY_OK, true));
        assertFalse(m.inner);
    }

    private static StripModel ready() {
        StripModel m = new StripModel();
        m.setWeather(true);
        m.setPrayer(true);
        return m;
    }
}
