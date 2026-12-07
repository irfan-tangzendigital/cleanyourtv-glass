package com.gathin.tvhome;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

/**
 * Home's wallpaper stack: the photo from ThemeProvider's wallpapers/ folder is the background. A playing
 * session may only add a light colour wash; it must not cover the photo with a blurred artwork layer or
 * ambient glow. A failed decode falls back to the solid base colour, never the glow.
 */
final class WallpaperHome {

    /** Wash over the photo: 16 % of the track colour. Any higher and the picture reads as a blob. */
    static final float WASH_ALPHA = 0.16f;

    private WallpaperHome() {
    }

    /**
     * The ThemeProvider path for a collection image, then the files {@link WallpaperRotation#images} would
     * pick up from that folder — the same path Home uses after a content write.
     */
    static List<File> fromProviderWrite(File themeDir, String relativePath) {
        List<File> out = new ArrayList<>();
        if (themeDir == null || relativePath == null || !ThemeReload.wallpapersOnly(relativePath)) return out;
        File folder = new File(themeDir, ThemeFiles.WALLPAPERS);
        out.addAll(WallpaperRotation.images(folder));
        return out;
    }

    static boolean photoVisible(boolean wallpaperOnScreen, float washAlpha, boolean ambientGlow,
                                boolean opaqueMediaBackdrop) {
        return wallpaperOnScreen && washAlpha <= WASH_ALPHA + 0.001f && !ambientGlow && !opaqueMediaBackdrop;
    }

    /** Decode failed: solid {@code backgroundColor}, glow off, no media backdrop. */
    static boolean solidFallback(boolean decoded, boolean glowOn, boolean opaqueMediaBackdrop) {
        return !decoded && !glowOn && !opaqueMediaBackdrop;
    }
}
