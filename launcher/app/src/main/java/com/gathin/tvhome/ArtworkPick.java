package com.gathin.tvhome;

import android.media.MediaMetadata;

/**
 * Track artwork keys, in the order Home and the Control Center try them: bitmaps first, then local URIs,
 * then the app icon. HTTP(S) URIs are skipped (artwork is never fetched; INTERNET is for weather and prayer).
 */
final class ArtworkPick {

    static final String ART = MediaMetadata.METADATA_KEY_ART;
    static final String ALBUM_ART = MediaMetadata.METADATA_KEY_ALBUM_ART;
    static final String DISPLAY_ICON = MediaMetadata.METADATA_KEY_DISPLAY_ICON;
    static final String ART_URI = MediaMetadata.METADATA_KEY_ART_URI;
    static final String ALBUM_ART_URI = MediaMetadata.METADATA_KEY_ALBUM_ART_URI;
    static final String DISPLAY_ICON_URI = MediaMetadata.METADATA_KEY_DISPLAY_ICON_URI;
    static final String APP_ICON = "APP_ICON";

    static final String[] BITMAP_KEYS = {ART, ALBUM_ART, DISPLAY_ICON};
    static final String[] URI_KEYS = {ART_URI, ALBUM_ART_URI, DISPLAY_ICON_URI};

    private ArtworkPick() {
    }

    /** A content, file or android.resource URI the launcher can open; not http(s). */
    static boolean localUri(String value) {
        if (value == null || value.isEmpty()) return false;
        int colon = value.indexOf(':');
        if (colon <= 0) return false;
        String scheme = value.substring(0, colon);
        return "content".equals(scheme) || "file".equals(scheme) || "android.resource".equals(scheme);
    }

    /**
     * Which source wins: the first present bitmap key, else the first local URI key, else the app icon.
     * {@code art}/{@code albumArt}/{@code displayIcon} are true when that bitmap is present.
     */
    static String first(boolean art, boolean albumArt, boolean displayIcon,
                        String artUri, String albumArtUri, String displayIconUri) {
        if (art) return ART;
        if (albumArt) return ALBUM_ART;
        if (displayIcon) return DISPLAY_ICON;
        if (localUri(artUri)) return ART_URI;
        if (localUri(albumArtUri)) return ALBUM_ART_URI;
        if (localUri(displayIconUri)) return DISPLAY_ICON_URI;
        return APP_ICON;
    }
}
