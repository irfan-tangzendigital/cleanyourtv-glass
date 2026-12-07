package com.gathin.tvhome;

/**
 * Geometry of the now-playing progress bar: one horizontal round-rect track and a played fill on the
 * same band. No arch, drift, rotation or scale.
 */
final class NowPlayingBar {

    static final float PAD_DP = 12f;
    static final float TRACK_H_DP = 6f;

    static final class Layout {
        final float left, top, right, bottom, radius, playedRight;
        final boolean known;

        Layout(float left, float top, float right, float bottom, float radius, float playedRight, boolean known) {
            this.left = left;
            this.top = top;
            this.right = right;
            this.bottom = bottom;
            this.radius = radius;
            this.playedRight = playedRight;
            this.known = known;
        }

        float height() {
            return bottom - top;
        }
    }

    private NowPlayingBar() {
    }

    static Layout layout(int widthPx, int heightPx, float density, float progress) {
        float pad = PAD_DP * Math.max(0f, density);
        float h = TRACK_H_DP * Math.max(0f, density);
        float left = pad;
        float right = Math.max(pad, widthPx - pad);
        float top = Math.max(0f, (heightPx - h) / 2f);
        float bottom = top + h;
        float radius = h / 2f;
        boolean known = progress >= 0f;
        float p = known ? Math.min(1f, progress) : 0f;
        return new Layout(left, top, right, bottom, radius, left + (right - left) * p, known);
    }

    /** True when the bar (and its parents) have no 3D tilt and are not scaled. */
    static boolean isFlat(float rotationX, float rotationY, float rotation, float scaleX, float scaleY) {
        return rotationX == 0f && rotationY == 0f && rotation == 0f && scaleX == 1f && scaleY == 1f;
    }
}
