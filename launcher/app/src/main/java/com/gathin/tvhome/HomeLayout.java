package com.gathin.tvhome;

/**
 * Home grid padding. The dock sits under the top bar (a small top room), not parked at the bottom of a
 * 1080p screen with a empty hero gap. Overscan is 5 % of the screen on the bottom and sides.
 */
final class HomeLayout {

    static final float OVERSCAN = 0.05f;

    private HomeLayout() {
    }

    static int overscanPx(int screenPx) {
        return Math.round(OVERSCAN * Math.max(0, screenPx));
    }

    /**
     * Top padding of the app grid. {@code dock_row} used to fill leftover height so the dock sat on the
     * bottom edge; that left a large empty band under the clock and pushed the second row into overscan.
     */
    static int gridPaddingTopPx(boolean dockRow, boolean dockTitle, float density) {
        if (!dockRow) return Math.round(AppAdapter.TOP_ROOM_DP * density);
        int top = Math.round(AppAdapter.TOP_ROOM_DP * density);
        if (dockTitle) top = Math.max(top, Math.round(AppAdapter.TITLE_ROOM_DP * density));
        return top;
    }

    static int gridPaddingBottomPx(int xmlPaddingPx, int screenHeightPx) {
        return Math.max(xmlPaddingPx, overscanPx(screenHeightPx));
    }

    static int gridPaddingSidePx(int xmlPaddingPx, int screenWidthPx) {
        return Math.max(xmlPaddingPx, overscanPx(screenWidthPx));
    }

    /**
     * Dock plus {@code rowsBelowDock} grid rows, with top room and bottom overscan, must fit {@code gridHeightPx}.
     */
    static boolean rowsFit(int gridHeightPx, int tileWidthPx, int rowsBelowDock, boolean dockRow, boolean dockTitle,
                           float density, int bottomOverscanPx) {
        if (gridHeightPx <= 0) return false;
        int itemH = AppAdapter.itemHeightPx(AppAdapter.tileHeightPx(tileWidthPx), dockRow, density);
        int dock = dockRow ? itemH + Math.round(AppAdapter.DOCK_EXTRA_DP * density) : itemH;
        int rows = itemH * Math.max(0, rowsBelowDock);
        int top = gridPaddingTopPx(dockRow, dockTitle, density);
        return top + dock + rows + bottomOverscanPx <= gridHeightPx + 2;
    }
}
