package com.gathin.tvhome;

import org.junit.Test;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class WallpaperAnimTest {

    @Test
    public void targetSizeCapsAt1920x1080() {
        assertArrayEquals(new int[]{1920, 1080}, WallpaperAnim.targetSize(1920, 1080));
        assertArrayEquals(new int[]{1280, 720}, WallpaperAnim.targetSize(1280, 720));
        assertArrayEquals(new int[]{1920, 1080}, WallpaperAnim.targetSize(3840, 2160));
        assertArrayEquals(new int[]{1080, 1080}, WallpaperAnim.targetSize(3000, 3000));
    }

    @Test
    public void stillFrameOnLowRamOomOrTrim() {
        assertTrue(WallpaperAnim.stillFrameOnly(true, false, false));
        assertTrue(WallpaperAnim.stillFrameOnly(false, true, false));
        assertTrue(WallpaperAnim.stillFrameOnly(false, false, true));
        assertFalse(WallpaperAnim.stillFrameOnly(false, false, false));
    }

    @Test
    public void gifAndWebpAreAnimatedCandidates() {
        assertTrue(WallpaperAnim.maybeAnimated("loop.GIF"));
        assertTrue(WallpaperAnim.maybeAnimated("sky.webp"));
        assertFalse(WallpaperAnim.maybeAnimated("01-night-drive.jpg"));
    }
}
