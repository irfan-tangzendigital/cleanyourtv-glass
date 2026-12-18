package com.gathin.tvhome;

import org.junit.Test;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * InputKeyService on Android 11: DPAD/BACK must reach the focused app; mapped handling must never
 * swallow HOME (HomeOverride decides a short press). A thrown handler must not swallow the key.
 */
public class KeyFilterTest {

    @Test
    public void dpadBackEnterAndHomePassThrough() {
        assertTrue(KeyFilter.passthrough(KeyFilter.DPAD_UP));
        assertTrue(KeyFilter.passthrough(KeyFilter.DPAD_DOWN));
        assertTrue(KeyFilter.passthrough(KeyFilter.DPAD_LEFT));
        assertTrue(KeyFilter.passthrough(KeyFilter.DPAD_RIGHT));
        assertTrue(KeyFilter.passthrough(KeyFilter.DPAD_CENTER));
        assertTrue(KeyFilter.passthrough(KeyFilter.ENTER));
        assertTrue(KeyFilter.passthrough(KeyFilter.NUMPAD_ENTER));
        assertTrue(KeyFilter.passthrough(KeyFilter.BACK));
        assertTrue(KeyFilter.passthrough(KeyFilter.HOME));
    }

    @Test
    public void shortHomeIsNeverConsumedEvenWhenTheHoldPanelIsOn() {
        assertFalse(KeyFilter.consume(KeyFilter.HOME, true));
        assertFalse(KeyFilter.consume(KeyFilter.DPAD_CENTER, true));
        assertFalse(KeyFilter.consume(KeyFilter.BACK, true));
    }

    @Test
    public void youtubeButtonMayBeConsumed() {
        // KEYCODE_BUTTON_3, the remote's YouTube key mapped in config.xml app_keys.
        assertTrue(KeyFilter.consume(190, true));
        assertFalse(KeyFilter.consume(190, false));
    }

    @Test
    public void aThrownHandlerPassesTheKeyThrough() {
        assertFalse(KeyFilter.consumeOnError());
    }
}
