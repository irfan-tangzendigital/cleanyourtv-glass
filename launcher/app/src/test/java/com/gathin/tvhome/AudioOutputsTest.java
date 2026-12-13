package com.gathin.tvhome;

import android.content.Context;
import android.content.Intent;
import android.provider.Settings;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/**
 * Sound output list: MediaRouter name match, stay-on-list when switched,
 * Bluetooth/Settings fallback — never ACTION_SOUND_SETTINGS.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 30)
public class AudioOutputsTest {

    @Test
    public void routeMatchesDeviceNameOrAddress() {
        assertTrue(AudioOutputs.routeMatches("Kitchen speaker", "Kitchen speaker", "AA:BB"));
        assertTrue(AudioOutputs.routeMatches("AA:BB:CC:DD:EE:FF", "JBL", "AA:BB:CC:DD:EE:FF"));
        assertFalse(AudioOutputs.routeMatches("TV", "Kitchen speaker", "AA:BB"));
        assertFalse(AudioOutputs.routeMatches(null, "Kitchen", "AA"));
        assertFalse(AudioOutputs.routeMatches("  ", "Kitchen", "AA"));
    }

    @Test
    public void afterSelectStaysWhenSwitchedOrHelper() {
        Intent fb = AudioOutputs.pickFallback(true, null);
        assertNull(AudioOutputs.afterSelect(true, false, fb));
        assertNull(AudioOutputs.afterSelect(false, true, fb));
        Intent open = AudioOutputs.afterSelect(false, false, fb);
        assertNotNull(open);
        assertEquals(Settings.ACTION_BLUETOOTH_SETTINGS, open.getAction());
        assertFalse(Settings.ACTION_SOUND_SETTINGS.equals(open.getAction()));
    }

    @Test
    public void pickFallbackBluetoothOrSettingsNeverSound() {
        Intent bt = AudioOutputs.pickFallback(true, null);
        assertEquals(Settings.ACTION_BLUETOOTH_SETTINGS, bt.getAction());
        Context ctx = RuntimeEnvironment.getApplication();
        Intent settings = AudioOutputs.pickFallback(false, ctx);
        assertEquals(Settings.ACTION_SETTINGS, settings.getAction());
        assertFalse(Settings.ACTION_SOUND_SETTINGS.equals(bt.getAction()));
        assertFalse(Settings.ACTION_SOUND_SETTINGS.equals(settings.getAction()));
        assertFalse(Settings.ACTION_SOUND_SETTINGS.equals(
                AudioOutputs.fallback(ctx).getAction()));
    }

    @Test
    public void switchToSpeakersOnApi30IsBestEffortNotVerified() {
        Context ctx = RuntimeEnvironment.getApplication();
        // API 30 has no setCommunicationDevice; MediaRouter default is unverifiable.
        assertFalse(AudioOutputs.switchToSpeakers(ctx));
        assertFalse(AudioOutputs.switchToBluetooth(ctx, "AA:BB:CC:DD:EE:FF", "JBL"));
    }
}
