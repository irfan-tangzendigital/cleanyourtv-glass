package com.gathin.tvhome;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.annotation.Config;

import java.util.Arrays;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/** Continue Watching path: Watch Next, else LastOpened, else installed apps. */
@RunWith(org.robolectric.RobolectricTestRunner.class)
@Config(sdk = 30)
public class WatchNextTest {

    @Test
    public void pathPrefersWatchNextThenRecentThenInstalled() {
        assertEquals(WatchNext.WATCH_NEXT, WatchNext.path(true, 3, 2));
        assertEquals(WatchNext.WATCH_NEXT, WatchNext.path(true, 1, 0));
        assertEquals(WatchNext.RECENT, WatchNext.path(true, 0, 4));
        assertEquals(WatchNext.RECENT, WatchNext.path(false, 0, 1));
        assertEquals(WatchNext.EMPTY, WatchNext.path(true, 0, 0));
        assertEquals(WatchNext.EMPTY, WatchNext.path(false, 0, 0));
        assertEquals(WatchNext.EMPTY, WatchNext.path(false, 2, 0));
        assertEquals(WatchNext.WATCH_NEXT, WatchNext.path(2, 1, 5));
        assertEquals(WatchNext.RECENT, WatchNext.path(0, 4, 5));
        assertEquals(WatchNext.INSTALLED, WatchNext.path(0, 0, 3));
        assertEquals(WatchNext.EMPTY, WatchNext.path(0, 0, 0));
    }

    @Test
    public void glassCwLogNamesSourceAndWatchNextStatus() {
        android.content.Context ctx = org.robolectric.RuntimeEnvironment.getApplication();
        WatchNext.load(ctx, 6);
        assertTrue(WatchNext.lastLog, WatchNext.lastLog.contains("source="));
        assertTrue(WatchNext.lastLog, WatchNext.lastLog.contains(" n="));
        assertTrue(WatchNext.lastLog, WatchNext.lastLog.contains("watchNext="));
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

    @Test
    public void dockOrderPersistsAndRestoreDropsUninstalled() {
        android.content.Context ctx = org.robolectric.RuntimeEnvironment.getApplication();
        List<String> saved = Arrays.asList("com.netflix.ninja", "gone.app", AlfieHome.APPS_KEY);
        AlfieHome.savePins(ctx, saved);
        String raw = ctx.getSharedPreferences("alfie_dock_order", 0).getString("pins", "");
        assertEquals("com.netflix.ninja,gone.app," + AlfieHome.APPS_KEY, raw);
        List<String> installed = Arrays.asList("com.netflix.ninja", "new.app");
        assertEquals(Arrays.asList("com.netflix.ninja", AlfieHome.APPS_KEY),
                AlfieHome.restorePins(saved, installed, true));
        assertFalse(AlfieHome.restorePins(saved, installed, true).contains("new.app"));
    }
}
