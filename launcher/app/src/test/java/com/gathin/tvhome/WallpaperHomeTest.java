package com.gathin.tvhome;

import org.junit.Test;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.file.Files;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * ThemeProvider writes wallpapers/&lt;name&gt;.jpg; Home must show that bitmap, not a media glow over it.
 */
public class WallpaperHomeTest {

    @Test
    public void aWrittenJpegIsTheHomeBackgroundNotTheGlow() throws Exception {
        File theme = Files.createTempDirectory("theme").toFile();
        File folder = new File(theme, ThemeFiles.WALLPAPERS);
        assertTrue(folder.mkdirs());
        File jpeg = new File(folder, "02-ice-canyon.jpg");
        try (FileOutputStream out = new FileOutputStream(jpeg)) {
            // Minimal JPEG SOI/EOI so the file is a real .jpg on the ThemeProvider path; decode is
            // Android BitmapFactory (not on this JVM). Rotation still lists it as a wallpaper.
            out.write(new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xD9});
            out.write(new byte[400]);
        }
        String relative = ThemeFiles.path(java.util.Arrays.asList("wallpapers", "02-ice-canyon.jpg"));
        assertEquals("wallpapers/02-ice-canyon.jpg", relative);
        assertTrue(ThemeReload.wallpapersOnly(relative));
        List<File> files = WallpaperHome.fromProviderWrite(theme, relative);
        assertEquals(1, files.size());
        assertEquals("02-ice-canyon.jpg", files.get(0).getName());
        assertTrue("decoded photo must sit behind the rows",
                WallpaperHome.photoVisible(true, WallpaperHome.WASH_ALPHA, false, false));
        assertFalse("opaque Spotify-green backdrop must not cover the photo",
                WallpaperHome.photoVisible(true, 1f, false, true));
        assertFalse(WallpaperHome.photoVisible(true, WallpaperHome.WASH_ALPHA, true, false));
    }

    @Test
    public void decodeFailureUsesTheSolidBaseNeverTheGlow() {
        assertTrue(WallpaperHome.solidFallback(false, false, false));
        assertFalse(WallpaperHome.solidFallback(false, true, false));
        assertFalse(WallpaperHome.solidFallback(false, false, true));
        assertFalse(WallpaperHome.solidFallback(true, false, false));
    }
}
