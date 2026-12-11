package com.gathin.tvhome;

import android.app.Activity;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.annotation.Config;

import java.util.Arrays;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/** Alfie pin set: short default, no auto-pin, persist, unpin. */
@RunWith(org.robolectric.RobolectricTestRunner.class)
@Config(sdk = 30)
public class AlfiePinsTest {

    private static final List<String> INSTALLED = Arrays.asList(
            "com.netflix.ninja",
            "com.google.android.youtube.tv",
            "com.disney.disneyplus",
            "com.wbd.stream",
            "com.amazon.amazonvideo.livingroom",
            "com.bilibili.bilithv",
            "com.spotify.tv.android",
            "com.zeus.browser",
            "com.android.vending");

    private Activity ctx;

    @Before
    public void prefs() {
        ctx = Robolectric.buildActivity(Activity.class).create().get();
        ctx.getSharedPreferences(AlfieHome.DOCK_PREFS, 0).edit().clear().commit();
    }

    @Test
    public void defaultPinsAreTheShortSetPlusAppsAndSkipZeus() {
        List<String> pins = AlfieHome.defaultPins(INSTALLED);
        assertEquals(Arrays.asList(
                "com.netflix.ninja",
                "com.google.android.youtube.tv",
                "com.disney.disneyplus",
                "com.wbd.stream",
                "com.amazon.amazonvideo.livingroom",
                "com.bilibili.bilithv",
                AlfieHome.APPS_KEY), pins);
        assertFalse(pins.contains("com.zeus.browser"));
        assertFalse(pins.contains("com.spotify.tv.android"));
        assertFalse(pins.contains("com.android.vending"));
    }

    @Test
    public void missingSlotIsSkipped() {
        List<String> installed = Arrays.asList(
                "com.netflix.ninja", "com.zeus.browser", "com.google.android.youtube.tv");
        assertEquals(Arrays.asList(
                "com.netflix.ninja",
                "com.google.android.youtube.tv",
                AlfieHome.APPS_KEY), AlfieHome.defaultPins(installed));
    }

    @Test
    public void newInstallsDoNotAutoPin() {
        List<String> saved = Arrays.asList(
                "com.netflix.ninja", AlfieHome.APPS_KEY);
        List<String> installed = Arrays.asList(
                "com.netflix.ninja", "com.zeus.browser", "com.spotify.tv.android");
        assertEquals(Arrays.asList("com.netflix.ninja", AlfieHome.APPS_KEY),
                AlfieHome.restorePins(saved, installed, true));
        assertFalse(AlfieHome.restorePins(saved, installed, true).contains("com.zeus.browser"));
    }

    @Test
    public void unpinnedAndUninstalledDropOut() {
        List<String> saved = Arrays.asList(
                "com.netflix.ninja", "gone.app", "com.google.android.youtube.tv", AlfieHome.APPS_KEY);
        List<String> installed = Arrays.asList(
                "com.google.android.youtube.tv", "com.netflix.ninja", "com.zeus.browser");
        assertEquals(Arrays.asList(
                "com.netflix.ninja", "com.google.android.youtube.tv", AlfieHome.APPS_KEY),
                AlfieHome.restorePins(saved, installed, true));
    }

    @Test
    public void firstLaunchUsesDefaultNotSavedJunk() {
        List<String> leftover = Arrays.asList(
                "com.netflix.ninja", "com.zeus.browser", "com.android.vending");
        assertEquals(AlfieHome.defaultPins(INSTALLED),
                AlfieHome.restorePins(leftover, INSTALLED, false));
        assertFalse(AlfieHome.restorePins(leftover, INSTALLED, false).contains("com.zeus.browser"));
    }

    @Test
    public void pinUnpinAndOrderPersist() {
        AlfieHome.savePins(ctx, AlfieHome.defaultPins(INSTALLED));
        assertTrue(ctx.getSharedPreferences(AlfieHome.DOCK_PREFS, 0)
                .getBoolean(AlfieHome.DOCK_SAVED, false));
        AlfieHome.unpin(ctx, "com.netflix.ninja");
        assertFalse(AlfieHome.isPinned(ctx, "com.netflix.ninja"));
        assertTrue(AlfieHome.editablePins(ctx).contains(AlfieHome.APPS_KEY));
        AlfieHome.pin(ctx, "com.spotify.tv.android");
        assertTrue(AlfieHome.isPinned(ctx, "com.spotify.tv.android"));
        List<String> moved = Arrays.asList(
                "com.google.android.youtube.tv",
                "com.disney.disneyplus",
                AlfieHome.APPS_KEY);
        AlfieHome.savePins(ctx, moved);
        assertEquals(moved, AlfieHome.restorePins(AlfieHome.editablePins(ctx), INSTALLED, true));
        Activity again = Robolectric.buildActivity(Activity.class).create().get();
        assertEquals(moved, AlfieHome.editablePins(again));
    }

    @Test
    public void cannotUnpinApps() {
        AlfieHome.savePins(ctx, Arrays.asList("com.netflix.ninja", AlfieHome.APPS_KEY));
        AlfieHome.unpin(ctx, AlfieHome.APPS_KEY);
        assertTrue(AlfieHome.editablePins(ctx).contains(AlfieHome.APPS_KEY));
        assertEquals(2, AlfieHome.editablePins(ctx).size());
    }

    @Test
    public void oldAutoAddPathAppendedEveryLaunchable() {
        // Round 23: AlfieHome.defaultPackages() then ReorderModel.restore appended every leftover
        // WatchNext.launchablePackages() entry (Zeus). restorePins does not.
        List<String> saved = Arrays.asList("com.netflix.ninja");
        List<String> installed = Arrays.asList("com.netflix.ninja", "com.zeus.browser");
        assertEquals(Arrays.asList("com.netflix.ninja", "com.zeus.browser"),
                ReorderModel.restore(saved, installed));
        assertFalse(AlfieHome.restorePins(saved, installed, true).contains("com.zeus.browser"));
        assertNotNull(AlfieHome.defaultPackages(ctx));
    }

    @Test
    public void simpleIconsForKnownBrandsGenericOtherwise() {
        assertTrue(AlfieIcons.known("com.netflix.ninja"));
        assertTrue(AlfieIcons.known("com.google.android.youtube.tv"));
        assertFalse(AlfieIcons.known("com.wbd.stream"));
        assertTrue(AlfieIcons.known("com.spotify.tv.android"));
        assertTrue(AlfieIcons.known("com.bilibili.bilithv"));
        assertTrue(AlfieIcons.known("com.bstar.intl"));
        assertFalse(AlfieIcons.known("com.disney.disneyplus"));
        assertFalse(AlfieIcons.known("com.amazon.amazonvideo.livingroom"));
        assertFalse(AlfieIcons.known("com.zeus.browser"));
        assertEquals(R.drawable.ic_si_netflix, AlfieIcons.resFor("com.netflix.ninja"));
        assertEquals(R.drawable.ic_alfie_cat_browser, AlfieIcons.resFor("com.zeus.browser"));
        assertEquals(R.drawable.ic_si_bilibili, AlfieIcons.resFor("com.bstar.intl"));
        assertEquals(0, AlfieIcons.resFor("com.disney.disneyplus"));
        assertEquals(0, AlfieIcons.resFor("com.wbd.stream"));
        assertEquals("Disney+", AlfieIcons.wordmark("com.disney.disneyplus"));
        assertEquals("prime video", AlfieIcons.wordmark("com.amazon.amazonvideo.livingroom"));
        assertEquals("HBO Max", AlfieIcons.wordmark("com.wbd.stream"));
        assertNull(AlfieIcons.wordmark("com.zeus.browser"));
        assertEquals(R.drawable.ic_alfie_apps, AlfieIcons.resFor(AlfieHome.APPS_KEY));
        assertEquals("Apps", AlfieIcons.label(ctx, AlfieHome.APPS_KEY));
        assertEquals("Play Store", AlfieIcons.label(ctx, "com.android.vending"));
        assertEquals("Zeus", AlfieIcons.label(ctx, "com.zeus.browser"));
        assertEquals("Plex", AlfieIcons.label(ctx, "com.plexapp.android"));
        assertEquals(R.drawable.ic_alfie_cat_mic, AlfieIcons.resFor("com.yokee.karaoke"));
        assertEquals(R.drawable.ic_alfie_cat_livetv, AlfieIcons.categoryRes("com.example.livetv", "LiveTV"));
        assertTrue(AlfieIcons.hideFromAllApps(ctx, "com.netflix.observer"));
        assertTrue(AlfieIcons.hideFromAllApps(ctx, "com.liskovsoft.leankeykeyboard"));
        assertFalse(AlfieIcons.hideFromAllApps(ctx, "com.zeus.browser"));
    }

    @Test
    public void biliSlotMatchesInstalledVariants() {
        List<String> installed = Arrays.asList(
                "com.netflix.ninja",
                "com.google.android.youtube.tv",
                "com.disney.disneyplus",
                "com.wbd.stream",
                "com.amazon.amazonvideo.livingroom",
                "com.bstar.intl");
        assertEquals(Arrays.asList(
                "com.netflix.ninja",
                "com.google.android.youtube.tv",
                "com.disney.disneyplus",
                "com.wbd.stream",
                "com.amazon.amazonvideo.livingroom",
                "com.bstar.intl",
                AlfieHome.APPS_KEY), AlfieHome.defaultPins(installed));
        assertEquals("com.bilibili.tv", AlfieHome.firstBili(Arrays.asList("com.bilibili.tv")));
        assertFalse(AlfieHome.focusDownFromTop(null));
    }

}
