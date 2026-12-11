package com.gathin.tvhome;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * InputKeyService window fallback: a short HOME then stock home within 3s redirects once.
 * No press, a second event, setup/settings, and a thrown handler all fail open.
 */
public class HomeCatchTest {

    private static final String TV = HomeCatch.TVLAUNCHER;
    private static final String LAUNCHERX = HomeCatch.LAUNCHERX;
    private static final String PATCHWALL = HomeCatch.MITV;

    @Test
    public void homePressThenStockHomeWithinWindowRedirectsOnce() {
        HomeCatch c = new HomeCatch();
        c.noteHomeKey(1_000);
        assertTrue(c.armed(1_000));
        assertTrue(c.armed(1_000 + HomeCatch.WINDOW_MS));
        assertEquals(HomeCatch.REDIRECT, c.onWindow(1_200, TV));
        assertEquals("redirect", c.lastSkip());
        assertEquals(HomeCatch.SKIP, c.onWindow(1_400, TV));
        assertEquals("already redirected", c.lastSkip());
    }

    @Test
    public void stockHomeWithoutAPressDoesNotRedirect() {
        HomeCatch c = new HomeCatch();
        assertEquals(HomeCatch.SKIP, c.onWindow(1_000, TV));
        assertEquals("not armed", c.lastSkip());
        assertEquals(HomeCatch.SKIP, c.onWindow(1_000, LAUNCHERX));
        assertEquals(HomeCatch.SKIP, c.onWindow(1_000, PATCHWALL));
        assertFalse(c.armed(1_000));
    }

    @Test
    public void secondEventInTheSamePressDoesNotRedirect() {
        HomeCatch c = new HomeCatch();
        c.noteHomeKey(0);
        assertEquals(HomeCatch.REDIRECT, c.onWindow(10, LAUNCHERX, "com.google.android.apps.tv.launcherx.HomeActivity"));
        assertEquals(HomeCatch.SKIP, c.onWindow(20, LAUNCHERX));
        assertEquals(HomeCatch.SKIP, c.onWindow(30, TV));
    }

    @Test
    public void exceptionFailsOpen() {
        HomeCatch c = new HomeCatch();
        c.noteHomeKey(0);
        c.throwNext = true;
        assertEquals(HomeCatch.SKIP, c.onWindow(10, TV));
        assertEquals("exception", c.lastSkip());
        c.throwNext = true;
        assertEquals(HomeCatch.SKIP, c.consumePending(10));
        assertEquals("exception", c.lastSkip());
        assertEquals(HomeCatch.REDIRECT, c.onWindow(20, TV));
    }

    @Test
    public void windowAfterTheArmedWindowIsLeftAlone() {
        HomeCatch c = new HomeCatch();
        c.noteHomeKey(1_000);
        assertFalse(c.armed(1_000 + HomeCatch.WINDOW_MS + 1));
        assertEquals(HomeCatch.SKIP, c.onWindow(1_000 + HomeCatch.WINDOW_MS + 1, TV));
        assertEquals("not armed", c.lastSkip());
    }

    @Test
    public void windowBeforeKeyUpStillRedirectsOnce() {
        HomeCatch c = new HomeCatch();
        assertEquals(HomeCatch.SKIP, c.onWindow(50, TV));
        c.noteHomeKey(80);
        assertEquals(HomeCatch.REDIRECT, c.consumePending(80));
        assertEquals(HomeCatch.SKIP, c.onWindow(100, TV));
    }

    @Test
    public void setupSettingsFactoryAndSelfNeverCountAsStockHome() {
        assertFalse(HomeCatch.isStockHome("com.google.android.tungsten.setupwraith", null));
        assertFalse(HomeCatch.isStockHome("com.android.tv.settings", "FallbackHome"));
        assertFalse(HomeCatch.isStockHome("com.android.settings", "com.android.settings.FallbackHome"));
        assertFalse(HomeCatch.isStockHome("com.duokan.factorytest", "com.duokan.factorytest.FactoryLauncher"));
        assertFalse(HomeCatch.isStockHome(HomeCatch.SELF, "com.gathin.tvhome.MainActivity"));
        assertTrue(HomeCatch.isProtected("com.google.android.tungsten.setupwraith"));
        HomeCatch c = new HomeCatch();
        c.noteHomeKey(0);
        assertEquals(HomeCatch.SKIP, c.onWindow(10, "com.google.android.tungsten.setupwraith"));
        assertEquals("not stock", c.lastSkip());
        assertEquals(HomeCatch.SKIP, c.onWindow(10, HomeCatch.SELF));
    }

    @Test
    public void patchwallAndFallbackHomeOnTvlauncherAreStock() {
        assertTrue(HomeCatch.isStockHome(PATCHWALL, null));
        assertTrue(HomeCatch.isStockHome(HomeCatch.XIAOMI_MITV, null));
        assertTrue(HomeCatch.isStockHome("com.mitv.tvhome.atv", null));
        assertTrue(HomeCatch.isStockHome(TV, "com.google.android.tvlauncher.FallbackHome"));
        assertTrue(HomeCatch.isStockHome("android", "com.android.internal.app.FallbackHome"));
        HomeCatch c = new HomeCatch();
        c.noteHomeKey(0);
        assertEquals(HomeCatch.REDIRECT, c.onWindow(10, PATCHWALL));
        c.noteHomeKey(100);
        assertEquals(HomeCatch.REDIRECT, c.onWindow(110, TV, "com.google.android.tvlauncher.FallbackHome"));
    }

    @Test
    public void stockHomeWhileStillHoldingIsPendingUntilShortUp() {
        HomeCatch c = new HomeCatch();
        c.noteHomeKey(0);
        assertEquals(HomeCatch.SKIP, c.onWindow(10, TV, null, true));
        assertEquals("held", c.lastSkip());
        assertEquals(HomeCatch.REDIRECT, c.consumePending(80));
        assertEquals(HomeCatch.SKIP, c.onWindow(100, TV));
        assertEquals("already redirected", c.lastSkip());
        HomeCatch fallback = new HomeCatch();
        fallback.noteHomeKey(0);
        assertEquals(HomeCatch.SKIP,
                fallback.onWindow(10, "android", "com.android.internal.app.FallbackHome", true));
        assertEquals(HomeCatch.REDIRECT, fallback.consumePending(80));
    }

    @Test
    public void longHomeDisarmLeavesStockHome() {
        HomeCatch c = new HomeCatch();
        c.noteHomeKey(0);
        c.disarm();
        assertEquals(HomeCatch.SKIP, c.onWindow(200, LAUNCHERX));
        assertEquals("not armed", c.lastSkip());
    }
}
