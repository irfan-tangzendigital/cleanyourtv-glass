package com.gathin.tvhome;

import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.ContextWrapper;
import android.content.Intent;
import android.net.Uri;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.annotation.Config;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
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
    public void livingFilterKeepsWatchNextWithArtAndDropsAppLaunches() {
        WatchNext.Item show = new WatchNext.Item("Stranger Things", "S4 E3",
                "https://cdn/st.jpg", null, "com.netflix.ninja", 10, 100, false);
        WatchNext.Item thumb = new WatchNext.Item("Bluey", "", null, "https://cdn/b.jpg",
                null, "com.disney.disneyplus", 0, 0, false);
        WatchNext.Item linkedin = new WatchNext.Item("LinkedIn", "", null, null,
                "com.linkedin.android.tv", 0, 0, true);
        WatchNext.Item roblox = new WatchNext.Item("Roblox", "", "https://cdn/icon.png",
                null, "com.roblox.client", 0, 0, true);
        WatchNext.Item noArt = new WatchNext.Item("Orphan", "S1", null, null,
                "com.netflix.ninja", 1, 2, false);
        WatchNext.Item blank = new WatchNext.Item("  ", "", "https://cdn/x.jpg", null,
                "com.netflix.ninja", 1, 2, false);
        assertTrue(WatchNext.isContinueMedia(show));
        assertTrue(WatchNext.isContinueMedia(thumb));
        assertFalse(WatchNext.isContinueMedia(linkedin));
        assertFalse(WatchNext.isContinueMedia(roblox));
        assertFalse(WatchNext.isContinueMedia(noArt));
        assertFalse(WatchNext.isContinueMedia(blank));
        java.util.List<WatchNext.Item> mixed = java.util.Arrays.asList(
                linkedin, show, roblox, noArt, thumb, blank);
        java.util.List<WatchNext.Item> kept = WatchNext.mediaItems(mixed);
        assertEquals(2, kept.size());
        assertEquals("Stranger Things", kept.get(0).title);
        assertEquals("Bluey", kept.get(1).title);
        android.content.Context ctx = org.robolectric.RuntimeEnvironment.getApplication();
        GlassProfile.set(ctx, GlassProfile.LIVING);
        WatchNext.loadMedia(ctx, 6);
        assertTrue(WatchNext.lastLog, WatchNext.lastLog.contains("mediaOnly=1"));
        GlassProfile.set(ctx, GlassProfile.DEFAULT);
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
    public void pickArtPrefersPosterThenThumbnail() {
        assertEquals("poster://a", WatchNext.pickArt("poster://a", "thumb://b"));
        assertEquals("thumb://b", WatchNext.pickArt("", "thumb://b"));
        assertEquals("thumb://b", WatchNext.pickArt(null, " thumb://b "));
        assertEquals("poster://a", WatchNext.pickArt(" poster://a ", "thumb://b"));
        assertNull(WatchNext.pickArt("", "  "));
        assertNull(WatchNext.pickArt(null, null));
        WatchNext.Item both = new WatchNext.Item("Loki", "S1", "https://cdn/poster.jpg",
                "https://cdn/thumb.jpg", null, "com.disney.disneyplus", 0, 0, false);
        assertEquals(android.net.Uri.parse("https://cdn/poster.jpg"), WatchNext.poster(both));
        assertEquals(java.util.Arrays.asList("https://cdn/poster.jpg", "https://cdn/thumb.jpg"),
                WatchNext.artCandidates(both));
        WatchNext.Item thumbOnly = new WatchNext.Item("Loki", "", null, "https://cdn/thumb.jpg",
                null, "com.disney.disneyplus", 0, 0, false);
        assertEquals("https://cdn/thumb.jpg", WatchNext.pickArt(thumbOnly.posterUri, thumbOnly.thumbnailUri));
        assertEquals(java.util.Collections.singletonList("https://cdn/thumb.jpg"),
                WatchNext.artCandidates(thumbOnly));
        assertTrue(WatchNext.artCandidates(null).isEmpty());
    }

    @Test
    public void httpsDeepLinkIsScopedToOwningPackage() {
        android.content.Context ctx = org.robolectric.RuntimeEnvironment.getApplication();
        String url = "https://www.disneyplus.com/video/abc123";
        WatchNext.Item item = new WatchNext.Item("Loki", "S1 E1", null, url,
                "com.disney.disneyplus", 1_000, 2_000, false);
        Intent i = WatchNext.openIntent(ctx, item);
        assertNotNull(i);
        assertEquals(Intent.ACTION_VIEW, i.getAction());
        assertEquals(Uri.parse(url), i.getData());
        assertEquals("com.disney.disneyplus", i.getPackage());
        assertTrue((i.getFlags() & Intent.FLAG_ACTIVITY_NEW_TASK) != 0);
    }

    @Test
    public void httpsDeepLinkWithoutPackageStaysUnscoped() {
        android.content.Context ctx = org.robolectric.RuntimeEnvironment.getApplication();
        WatchNext.Item item = new WatchNext.Item("Loki", "", null,
                "https://www.disneyplus.com/video/abc123", "", 0, 0, false);
        Intent i = WatchNext.openIntent(ctx, item);
        assertNotNull(i);
        assertNull(i.getPackage());
        assertEquals("https://www.disneyplus.com/video/abc123", i.getDataString());
    }

    @Test
    public void scopedLaunchFallsBackToUnscopedThenPackageLaunch() {
        android.content.Context ctx = org.robolectric.RuntimeEnvironment.getApplication();
        String url = "https://www.disneyplus.com/video/abc123";
        WatchNext.Item item = new WatchNext.Item("Loki", "S1", null, url,
                ctx.getPackageName(), 0, 0, false);
        RecordingContext failScoped = new RecordingContext(ctx, 1);
        assertTrue(WatchNext.tryOpen(failScoped, item));
        assertEquals(2, failScoped.started.size());
        assertEquals(ctx.getPackageName(), failScoped.started.get(0).getPackage());
        assertEquals(url, failScoped.started.get(0).getDataString());
        assertNull(failScoped.started.get(1).getPackage());
        assertEquals(url, failScoped.started.get(1).getDataString());

        RecordingContext failBothDeep = new RecordingContext(ctx, 2);
        assertTrue(WatchNext.tryOpen(failBothDeep, item));
        assertTrue(failBothDeep.started.size() >= 3);
        Intent last = failBothDeep.started.get(failBothDeep.started.size() - 1);
        assertEquals(ctx.getPackageName(), last.getPackage());
        assertTrue(last.getComponent() != null
                || Intent.ACTION_MAIN.equals(last.getAction()));
    }

    @Test
    public void tryOpenFalseWhenNothingStarts() {
        android.content.Context ctx = org.robolectric.RuntimeEnvironment.getApplication();
        WatchNext.Item item = new WatchNext.Item("Gone", "", null,
                "https://example.invalid/show", "pkg.not.installed", 0, 0, false);
        RecordingContext failAll = new RecordingContext(ctx, 99);
        assertFalse(WatchNext.tryOpen(failAll, item));
        assertTrue(failAll.started.size() >= 2);
        assertEquals("pkg.not.installed", failAll.started.get(0).getPackage());
        assertNull(failAll.started.get(1).getPackage());
    }

    private static final class RecordingContext extends ContextWrapper {
        final List<Intent> started = new ArrayList<>();
        final int failFirst;

        RecordingContext(Context base, int failFirst) {
            super(base);
            this.failFirst = failFirst;
        }

        @Override
        public void startActivity(Intent intent) {
            started.add(new Intent(intent));
            if (started.size() <= failFirst) {
                throw new ActivityNotFoundException("fail " + started.size());
            }
        }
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
