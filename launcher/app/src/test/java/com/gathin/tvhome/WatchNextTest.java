package com.gathin.tvhome;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/** Continue Watching path: Watch Next programs, else recent apps Home opened, else hide. */
public class WatchNextTest {

    @Test
    public void pathPrefersWatchNextThenRecentThenEmpty() {
        assertEquals(WatchNext.WATCH_NEXT, WatchNext.path(true, 3, 2));
        assertEquals(WatchNext.WATCH_NEXT, WatchNext.path(true, 1, 0));
        assertEquals(WatchNext.RECENT, WatchNext.path(true, 0, 4));
        assertEquals(WatchNext.RECENT, WatchNext.path(false, 0, 1));
        assertEquals(WatchNext.EMPTY, WatchNext.path(true, 0, 0));
        assertEquals(WatchNext.EMPTY, WatchNext.path(false, 0, 0));
        assertEquals(WatchNext.EMPTY, WatchNext.path(false, 2, 0));
    }

    @Test
    public void progressFromPlaybackPosition() {
        WatchNext.Item half = new WatchNext.Item("Show", "S1 E2", null, null, "pkg", 30_000, 60_000, false);
        assertEquals(0.5f, half.progress(), 0.01f);
        WatchNext.Item none = new WatchNext.Item("Show", "", null, null, "pkg", 0, 0, false);
        assertEquals(-1f, none.progress(), 0.01f);
        WatchNext.Item recent = new WatchNext.Item("YouTube", "", null, null, "yt", 0, 0, true);
        assertTrue(recent.recentApp);
        assertEquals(WatchNext.RECENT, AlfieHome.continuePath(java.util.Collections.singletonList(recent)));
        assertEquals(WatchNext.WATCH_NEXT, AlfieHome.continuePath(java.util.Collections.singletonList(half)));
        assertEquals(WatchNext.EMPTY, AlfieHome.continuePath(java.util.Collections.emptyList()));
        assertEquals(WatchNext.EMPTY, AlfieHome.continuePath(null));
    }

    @Test
    public void posterIgnoresEmpty() {
        WatchNext.Item item = new WatchNext.Item("t", "", "", null, "pkg", 0, 0, false);
        assertNull(WatchNext.poster(item));
        assertNull(WatchNext.poster(null));
    }
}
