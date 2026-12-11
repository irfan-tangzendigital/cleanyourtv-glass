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

    /** 5 % of the screen width: the top bar and every row sit inside this. */
    static int gridPaddingSidePx(int screenWidthPx) {
        return overscanPx(screenWidthPx);
    }

    /** A laid-out box in screen pixels. Empty (width or height 0) is hidden Now Playing. */
    static final class Box {
        final int left, top, right, bottom;

        Box(int left, int top, int right, int bottom) {
            this.left = left;
            this.top = top;
            this.right = right;
            this.bottom = bottom;
        }

        int width() {
            return Math.max(0, right - left);
        }

        int height() {
            return Math.max(0, bottom - top);
        }

        boolean isEmpty() {
            return width() <= 0 || height() <= 0;
        }

        boolean overlaps(Box other) {
            if (isEmpty() || other.isEmpty()) return false;
            return left < other.right && right > other.left && top < other.bottom && bottom > other.top;
        }
    }

    /**
     * Clock and date on the left of the top bar, buttons on the right, Now Playing on the next row
     * (empty when hidden). 5 % side insets. Date is clipped before the buttons so they never overlap.
     */
    static Box[] topBarBoxes(int screenWidthPx, int clockW, int dateW, int nowPlayingW, int buttonsW,
                             int barH, int nowPlayingH, boolean nowPlayingVisible) {
        int inset = overscanPx(screenWidthPx);
        int innerRight = screenWidthPx - inset;
        int gap = 8;
        int clockRight = inset + Math.max(0, clockW);
        int buttonsLeft = innerRight - Math.max(0, buttonsW);
        int dateRight = Math.min(clockRight + Math.max(0, dateW), Math.max(clockRight, buttonsLeft - gap));
        Box clock = new Box(inset, 0, clockRight, barH);
        Box date = new Box(clockRight, 0, dateRight, barH);
        Box buttons = new Box(buttonsLeft, 0, innerRight, barH);
        Box nowPlaying;
        if (nowPlayingVisible && nowPlayingH > 0) {
            int npW = Math.min(Math.max(0, nowPlayingW), innerRight - inset);
            nowPlaying = new Box(inset, barH, inset + npW, barH + nowPlayingH);
        } else {
            nowPlaying = new Box(inset, barH, inset, barH);
        }
        return new Box[]{clock, date, nowPlaying, buttons};
    }

    /** True when every visible top-bar box sits inside the 5 % sides and none overlap. */
    static boolean topBarFits(int screenWidthPx, int clockW, int dateW, int nowPlayingW, int buttonsW,
                              int barH, int nowPlayingH, boolean nowPlayingVisible) {
        if (screenWidthPx <= 0 || barH <= 0) return false;
        int inset = overscanPx(screenWidthPx);
        Box[] boxes = topBarBoxes(screenWidthPx, clockW, dateW, nowPlayingW, buttonsW, barH, nowPlayingH,
                nowPlayingVisible);
        for (Box box : boxes) {
            if (box.isEmpty()) continue;
            if (box.left < inset || box.right > screenWidthPx - inset) return false;
        }
        for (int i = 0; i < boxes.length; i++) {
            for (int j = i + 1; j < boxes.length; j++) {
                if (boxes[i].overlaps(boxes[j])) return false;
            }
        }
        return true;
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
