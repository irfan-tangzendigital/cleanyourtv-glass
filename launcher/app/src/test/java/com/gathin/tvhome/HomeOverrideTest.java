package com.gathin.tvhome;

import org.junit.Test;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * Short HOME launches Glass and is consumed only when the start succeeds. A failed start and a
 * long press pass through to launcherx.
 */
public class HomeOverrideTest {

    private static final long TIMEOUT = 400L;

    @Test
    public void shortPressLaunchesAndConsumesWhenStartSucceeds() {
        assertTrue(HomeOverride.shouldLaunch(HomeOverride.ACTION_UP, false, 1_000, 1_120, TIMEOUT));
        assertTrue(HomeOverride.consume(true));
    }

    @Test
    public void launchFailurePassesThrough() {
        assertTrue(HomeOverride.shouldLaunch(HomeOverride.ACTION_UP, false, 1_000, 1_120, TIMEOUT));
        assertFalse(HomeOverride.consume(false));
    }

    @Test
    public void longPressPassesThrough() {
        assertFalse(HomeOverride.shouldLaunch(HomeOverride.ACTION_UP, false, 1_000, 1_400, TIMEOUT));
        assertFalse(HomeOverride.consume(false));
    }

    @Test
    public void downAndCanceledUpDoNotLaunch() {
        assertFalse(HomeOverride.shouldLaunch(HomeOverride.ACTION_DOWN, false, 1_000, 1_000, TIMEOUT));
        assertFalse(HomeOverride.shouldLaunch(HomeOverride.ACTION_UP, true, 1_000, 1_120, TIMEOUT));
    }
}
