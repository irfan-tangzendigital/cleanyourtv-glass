package com.gathin.tvhome;

import android.graphics.Bitmap;

/**
 * Cover art for the clock / dream now-playing block: a metadata bitmap, else a local URI
 * decoded through ContentResolver, else the music-note tile so the layout does not shift.
 */
final class ClockArt {

    static final int BITMAP = 0, URI = 1, FALLBACK = 2;

    private ClockArt() {
    }

    /**
     * Which source to show. Bitmaps (ART / ALBUM_ART / DISPLAY_ICON) win; then a local
     * ART_URI / ALBUM_ART_URI / DISPLAY_ICON_URI; otherwise the note fallback.
     */
    static int source(Bitmap bitmap, String uri) {
        if (bitmap != null && !bitmap.isRecycled()) return BITMAP;
        if (ArtworkPick.localUri(uri)) return URI;
        return FALLBACK;
    }
}
