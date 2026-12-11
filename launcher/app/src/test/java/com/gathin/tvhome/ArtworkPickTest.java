package com.gathin.tvhome;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/** Track art: ART, ALBUM_ART, DISPLAY_ICON, then local URIs; app icon only when there is no art. */
public class ArtworkPickTest {

    @Test
    public void bitmapsWinInOrderBeforeUrisAndTheAppIcon() {
        String https = "https://i.scdn.co/image/ab";
        String local = "content://com.spotify.music/art/1";
        assertEquals(ArtworkPick.ART, ArtworkPick.first(true, true, true, local, local, local));
        assertEquals(ArtworkPick.ALBUM_ART, ArtworkPick.first(false, true, true, local, local, local));
        assertEquals(ArtworkPick.DISPLAY_ICON, ArtworkPick.first(false, false, true, local, local, local));
        assertEquals(ArtworkPick.ART_URI, ArtworkPick.first(false, false, false, local, local, local));
        assertEquals(ArtworkPick.ALBUM_ART_URI, ArtworkPick.first(false, false, false, https, local, local));
        assertEquals(ArtworkPick.DISPLAY_ICON_URI, ArtworkPick.first(false, false, false, https, https, local));
        assertEquals(ArtworkPick.APP_ICON, ArtworkPick.first(false, false, false, https, https, https));
        assertEquals(ArtworkPick.APP_ICON, ArtworkPick.first(false, false, false, null, null, null));
    }

    @Test
    public void httpUrisAreNotLocal() {
        assertTrue(ArtworkPick.localUri("content://media/external/images/1"));
        assertTrue(ArtworkPick.localUri("file:///sdcard/art.jpg"));
        assertTrue(ArtworkPick.localUri("android.resource://pkg/1"));
        assertFalse(ArtworkPick.localUri("https://i.scdn.co/image/ab"));
        assertFalse(ArtworkPick.localUri("http://example/art"));
        assertFalse(ArtworkPick.localUri(""));
        assertFalse(ArtworkPick.localUri(null));
    }
}
