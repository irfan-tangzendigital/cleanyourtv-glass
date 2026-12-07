package com.gathin.tvhome;

import org.junit.Test;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/** Leanback tiles: a white or empty icon is blank; a coloured one is kept. */
public class IconPickTest {

    @Test
    public void tinyOrEmptyPixelsAreBlank() {
        assertTrue(AppAdapter.isBlankPixels(new int[]{0}));
        assertTrue(AppAdapter.isBlankPixels(new int[0]));
        assertTrue(AppAdapter.isBlankPixels(new int[]{0xFFFFFFFF, 0xFFFFFFFF, 0xFFFFFFFF}));
    }

    @Test
    public void aColouredIconIsKept() {
        // Saturated red, as a real TV-app glyph (not a white placeholder).
        int[] red = new int[16];
        for (int i = 0; i < red.length; i++) red[i] = 0xFFE50914;
        assertFalse(AppAdapter.isBlankPixels(red));
    }

    @Test
    public void aWhiteGlyphOnTransparentIsKept() {
        int[] bulb = new int[]{0x00000000, 0xFFFFFFFF, 0xFFFFFFFF, 0x00000000};
        assertFalse(AppAdapter.isBlankPixels(bulb));
    }

    @Test
    public void wideBannersStillCountAsBanners() {
        assertTrue(AppAdapter.isBannerShaped(320, 180));
        assertFalse(AppAdapter.isBannerShaped(64, 64));
    }
}
