package com.gathin.tvhome;

import org.junit.Test;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class ThemeReloadTest {

    @Test
    public void wallpaperWritesDoNotNeedAForceStop() {
        assertTrue(ThemeReload.wallpapersOnly("wallpapers/01-night-drive.jpg"));
        assertTrue(ThemeReload.wallpapersOnly("wallpapers"));
        assertTrue(ThemeReload.wallpapersOnly("wallpaper.jpg"));
        assertFalse(ThemeReload.wallpapersOnly("config.json"));
        assertFalse(ThemeReload.wallpapersOnly(null));
    }
}
