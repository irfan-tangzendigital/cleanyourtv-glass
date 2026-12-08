package com.gathin.tvhome;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * Short HOME launches Glass and is consumed only when the start succeeds. A failed start and a
 * long press pass through to launcherx. Glass already in front resets Home; it never opens a sidebar.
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
        assertFalse(HomeOverride.consumeDown(false));
        assertFalse(HomeOverride.consumeUp(false, false));
    }

    @Test
    public void longPressPassesThrough() {
        assertFalse(HomeOverride.shouldLaunch(HomeOverride.ACTION_UP, false, 1_000, 1_400, TIMEOUT));
        assertFalse(HomeOverride.consume(false));
        assertEquals(HomeOverride.PASS, HomeOverride.decision(false, true));
        assertEquals(HomeOverride.PASS, HomeOverride.decision(false, false));
        assertFalse(HomeOverride.consumeDown(false));
        assertFalse(HomeOverride.consumeUp(false, false));
    }

    @Test
    public void downAndCanceledUpDoNotLaunch() {
        assertFalse(HomeOverride.shouldLaunch(HomeOverride.ACTION_DOWN, false, 1_000, 1_000, TIMEOUT));
        assertFalse(HomeOverride.shouldLaunch(HomeOverride.ACTION_UP, true, 1_000, 1_120, TIMEOUT));
        assertEquals(HomeOverride.PASS, HomeOverride.decision(false, true));
    }

    @Test
    public void shortHomeWhileGlassInFrontResetsAndDoesNotOpenASidebar() {
        assertTrue(HomeOverride.shouldLaunch(HomeOverride.ACTION_UP, false, 1_000, 1_120, TIMEOUT));
        int want = HomeOverride.decision(true, true);
        assertEquals(HomeOverride.RESET, want);
        assertFalse(HomeOverride.opensSidebar(want));
        assertEquals(HomeOverride.RESET, HomeOverride.withLaunch(want, true));
        assertTrue(HomeOverride.consume(HomeOverride.withLaunch(want, true)));
        assertEquals(HomeOverride.PASS, HomeOverride.withLaunch(want, false));
        assertTrue(HomeOverride.consumeDown(true));
        assertTrue(HomeOverride.consumeUp(true, true));
        // Down was consumed: up stays consumed even if startActivity threw (accessibility symmetry).
        assertTrue(HomeOverride.consumeUp(true, false));
    }

    @Test
    public void resetFromALowerRowDoesNotOpenTheSidebar() {
        assertTrue(HomeOverride.shouldLaunch(HomeOverride.ACTION_UP, false, 1_000, 1_120, TIMEOUT));
        int want = HomeOverride.decision(true, true);
        assertEquals(HomeOverride.RESET, want);
        assertFalse(HomeOverride.opensSidebar(want));
        assertFalse(HomeOverride.opensSidebarFromLowerRow());
        assertTrue(HomeOverride.consumeDown(true));
        assertTrue(HomeOverride.consumeUp(true, true));
        assertTrue(HomeOverride.swallowHomeInActivity());
    }

    @Test
    public void downIsConsumedOnlyWhenGlassIsInFront() {
        assertTrue(HomeOverride.consumeDown(true));
        assertFalse(HomeOverride.consumeDown(false));
        assertTrue(HomeOverride.consumeUp(false, true));
        assertFalse(HomeOverride.consumeUp(false, false));
    }

    @Test
    public void shortHomeWhileAnotherAppInFrontBringsGlassForward() {
        int want = HomeOverride.decision(true, false);
        assertEquals(HomeOverride.BRING_TO_FRONT, want);
        assertFalse(HomeOverride.opensSidebar(want));
        assertEquals(HomeOverride.BRING_TO_FRONT, HomeOverride.withLaunch(want, true));
        assertTrue(HomeOverride.consume(HomeOverride.withLaunch(want, true)));
        assertEquals(HomeOverride.PASS, HomeOverride.withLaunch(want, false));
        assertFalse(HomeOverride.consume(HomeOverride.withLaunch(want, false)));
        assertFalse(HomeOverride.consumeDown(false));
        assertTrue(HomeOverride.consumeUp(false, true));
    }
}
