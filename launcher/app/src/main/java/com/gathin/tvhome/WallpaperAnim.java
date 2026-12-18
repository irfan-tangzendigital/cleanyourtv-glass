package com.gathin.tvhome;

/**
 * Animated wallpaper bounds: gif/webp decoded at most 1920×1080, first frame only on a low-RAM
 * TV, an OOM, or a trim. MP4 is skipped this round (it would fight streaming apps for the decoder).
 */
final class WallpaperAnim {

    static final int MAX_W = 1920;
    static final int MAX_H = 1080;

    private WallpaperAnim() {
    }

    /** Target width/height that fit inside {@link #MAX_W}×{@link #MAX_H}, keeping aspect. */
    static int[] targetSize(int width, int height) {
        if (width <= 0 || height <= 0) return new int[]{1, 1};
        if (width <= MAX_W && height <= MAX_H) return new int[]{width, height};
        float s = Math.min(MAX_W / (float) width, MAX_H / (float) height);
        return new int[]{Math.max(1, Math.round(width * s)), Math.max(1, Math.round(height * s))};
    }

    static boolean stillFrameOnly(boolean lowRamDevice, boolean oom, boolean memoryTrim) {
        return lowRamDevice || oom || memoryTrim;
    }

    static boolean maybeAnimated(String name) {
        if (name == null) return false;
        String n = name.toLowerCase();
        return n.endsWith(".gif") || n.endsWith(".webp");
    }
}
