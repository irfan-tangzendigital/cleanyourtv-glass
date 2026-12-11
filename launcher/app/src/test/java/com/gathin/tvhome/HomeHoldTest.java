package com.gathin.tvhome;

import org.junit.Test;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * HOME hold vs short press, including a delayed up (the bedroom-TV race). Timestamps only.
 */
public class HomeHoldTest {

    private static final long HOLD = HomeHold.HOLD_MS;

    @Test
    public void shortPressWithDelayedUpDoesNotOpenThePanelWhileGlassIsInFront() {
        HomeHold h = new HomeHold();
        h.onDown(1_000);
        // Up happened at 1_120 (short) but is processed at 1_600, after HOLD_MS.
        assertFalse(h.shouldOpen(1_600, true, HOLD));
        h.onUp();
        assertTrue(h.shouldDismissOnUp(true));
        assertFalse(h.held());
        assertFalse(h.shouldOpen(1_700, true, HOLD));
        assertFalse(h.shouldOpen(1_700, false, HOLD));
    }

    @Test
    public void upClearedBeforeTheTimerFiresNeverOpens() {
        HomeHold h = new HomeHold();
        h.onDown(1_000);
        h.onUp();
        assertFalse(h.shouldOpen(1_600, false, HOLD));
        assertFalse(h.opened());
        assertTrue(h.shouldDismissOnUp(true));
    }

    @Test
    public void timerFiredThenShortUpStillDismisses() {
        HomeHold h = new HomeHold();
        h.onDown(1_000);
        // Another app in front: a late timer would open, then the short up closes it.
        assertTrue(h.shouldOpen(1_600, false, HOLD));
        assertTrue(h.opened());
        h.onUp();
        assertTrue(h.shouldDismissOnUp(true));
        assertFalse(h.held());
    }

    @Test
    public void longPressWhileAnotherAppIsInFrontOpens() {
        HomeHold h = new HomeHold();
        h.onDown(1_000);
        assertFalse(h.shouldOpen(1_400, false, HOLD));
        assertTrue(h.shouldOpen(1_500, false, HOLD));
        h.onUp();
        assertFalse(h.shouldDismissOnUp(false));
    }

    @Test
    public void longPressWhileGlassIsInFrontDoesNotOpenThePanel() {
        HomeHold h = new HomeHold();
        h.onDown(1_000);
        assertFalse(h.shouldOpen(1_600, true, HOLD));
        assertFalse(h.opened());
        h.onUp();
        assertFalse(h.shouldDismissOnUp(false));
    }

    @Test
    public void canceledPressNeverOpens() {
        HomeHold h = new HomeHold();
        h.onDown(1_000);
        h.onCancel();
        assertFalse(h.shouldOpen(1_600, false, HOLD));
        assertFalse(h.held());
    }

    @Test
    public void unbindClearsAHeldPress() {
        HomeHold h = new HomeHold();
        h.onDown(1_000);
        h.onUnbind();
        assertFalse(h.shouldOpen(1_600, false, HOLD));
        assertFalse(h.held());
    }
}
