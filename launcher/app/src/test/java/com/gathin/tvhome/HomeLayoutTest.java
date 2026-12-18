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
        assertEquals(HomeLayout.overscanPx(SCREEN_W), HomeLayout.gridPaddingSidePx(SCREEN_W));
    }

    /**
     * 960×540 dp (1080p): clock, date, Now Playing and the top buttons stay inside the 5 % sides and
     * do not overlap, with a long date and a long Now Playing title, both shown and hidden.
     */
    @Test
    public void topBarFitsAt960x540WithNowPlayingShownAndHidden() {
        int w = Math.round(960 * D);
        int clockW = Math.round(96 * D); // "12:00" at 40sp, stacked above the date
        int dateW = 0; // date sits under the clock in the same column
        int buttonsW = Math.round(220 * D); // icon-only Inputs, Store, Wi-Fi, Control Center, settings
        int barH = Math.round(64 * D);
        int npW = Math.round(420 * D); // a long track title
        int npH = Math.round(110 * D);
        assertTopBar(w, clockW, dateW, npW, buttonsW, barH, npH, true);
        assertTopBar(w, clockW, dateW, npW, buttonsW, barH, npH, false);
    }

    private static void assertTopBar(int screenW, int clockW, int dateW, int npW, int buttonsW,
                                     int barH, int npH, boolean nowPlayingVisible) {
        assertTrue(HomeLayout.topBarFits(screenW, clockW, dateW, npW, buttonsW, barH, npH, nowPlayingVisible));
        int inset = HomeLayout.overscanPx(screenW);
        HomeLayout.Box[] boxes = HomeLayout.topBarBoxes(screenW, clockW, dateW, npW, buttonsW, barH, npH,
                nowPlayingVisible);
        HomeLayout.Box clock = boxes[0], date = boxes[1], nowPlaying = boxes[2], buttons = boxes[3];
        if (!nowPlayingVisible) {
            assertTrue("hidden Now Playing must collapse", nowPlaying.isEmpty());
        } else {
            assertTrue("Now Playing must have its own row", !nowPlaying.isEmpty());
            assertTrue("Now Playing must sit under the clock, not on it", nowPlaying.top >= clock.bottom);
            assertTrue("Now Playing must sit under the date, not on it", nowPlaying.top >= date.bottom);
        }
        for (HomeLayout.Box box : boxes) {
            if (box.isEmpty()) continue;
            assertTrue("left of 5% inset: " + box.left, box.left >= inset);
            assertTrue("right of 5% inset: " + box.right, box.right <= screenW - inset);
        }
        HomeLayout.Box[] visible = nowPlayingVisible
                ? new HomeLayout.Box[]{clock, date, nowPlaying, buttons}
                : new HomeLayout.Box[]{clock, date, buttons};
        for (int i = 0; i < visible.length; i++) {
            if (visible[i].isEmpty()) continue;
            for (int j = i + 1; j < visible.length; j++) {
                if (visible[j].isEmpty()) continue;
                assertTrue("overlap " + i + " / " + j, !visible[i].overlaps(visible[j]));
            }
        }
    }
}
