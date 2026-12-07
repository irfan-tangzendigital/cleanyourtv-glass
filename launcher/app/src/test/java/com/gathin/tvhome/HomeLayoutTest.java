package com.gathin.tvhome;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

/** 1080p TV (960×540 dp): dock under the top bar, second row above the 5 % bottom overscan. */
public class HomeLayoutTest {

    private static final float D = 2f;
    private static final int SCREEN_W = 1920;
    private static final int SCREEN_H = 1080;
    private static final int INNER = 1696;
    private static final int GRID_H = 846;

    @Test
    public void overscanIsFivePercent() {
        assertEquals(54, HomeLayout.overscanPx(SCREEN_H));
        assertEquals(96, HomeLayout.overscanPx(SCREEN_W));
    }

    @Test
    public void dockIsNotParkedAtTheBottom() {
        int top = HomeLayout.gridPaddingTopPx(true, false, D);
        assertTrue("top padding " + top + " would recreate the empty hero gap", top < SCREEN_H / 6);
        assertEquals(Math.round(AppAdapter.TOP_ROOM_DP * D), top);
    }

    @Test
    public void dockAndOneRowFitAboveBottomOverscanAt960x540() {
        int bottom = HomeLayout.gridPaddingBottomPx(Math.round(40 * D), SCREEN_H);
        int tileW = AppAdapter.tileWidthPx(INNER, GRID_H, 5, 1, false, true, D);
        assertTrue(HomeLayout.rowsFit(GRID_H, tileW, 1, true, false, D, bottom));
    }

    @Test
    public void sidesAreAtLeastFivePercent() {
        int xml = Math.round(66 * D);
        assertTrue(HomeLayout.gridPaddingSidePx(xml, SCREEN_W) >= HomeLayout.overscanPx(SCREEN_W));
    }
}
