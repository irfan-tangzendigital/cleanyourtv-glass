package com.gathin.tvhome;

import org.junit.Test;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * InputKeyService on Android 11: DPAD/BACK/short HOME must reach the focused app. A thrown handler must
 * not swallow the key (that freeze left Fan on Lights with a dead remote).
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
