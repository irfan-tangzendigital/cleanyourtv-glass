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
import static org.junit.Assert.assertTrue;

/** Control Center Sound: ACTION_SOUND_SETTINGS when usable, else ACTION_SETTINGS. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 30)
public class SystemSettingsTest {

    @Test
    public void pickSoundUsesSoundSettingsWhenResolved() {
        Intent i = SystemSettings.pickSound(true, null);
        assertEquals(Settings.ACTION_SOUND_SETTINGS, i.getAction());
    }

    @Test
    public void pickSoundFallsBackToSettingsWhenUnresolved() {
        Context ctx = RuntimeEnvironment.getApplication();
        Intent i = SystemSettings.pickSound(false, ctx);
        assertEquals(Settings.ACTION_SETTINGS, i.getAction());
    }

    @Test
    public void usableHandlerAcceptsTvSound() {
        assertTrue(SystemSettings.usableHandler(
                "com.android.tv.settings",
                "com.android.tv.settings.device.displaysound.DisplaySoundActivity"));
    }

    @Test
    public void usableHandlerRejectsSurroundSound() {
        assertFalse(SystemSettings.usableHandler(
                "com.android.tv.settings",
                "com.android.tv.settings.device.displaysound.SurroundSoundActivity"));
        assertFalse(SystemSettings.usableHandler(
                "com.android.tv.settings",
                "com.android.tv.settings.device.displaysound.AdvancedSoundActivity"));
    }

    @Test
    public void usableHandlerRejectsPhoneSoundStub() {
        assertFalse(SystemSettings.usableHandler(
                "com.android.settings",
                "com.android.settings.Settings$SoundSettingsActivity"));
    }

    @Test
    public void usableHandlerRejectsCtsDummy() {
        assertFalse(SystemSettings.usableHandler(
                "com.android.settings",
                "com.android.settings.Settings$CTSDummyActivity"));
    }

    @Test
    public void usableHandlerRejectsPhoneBluetoothStub() {
        assertFalse(SystemSettings.usableHandler(
                "com.android.settings",
                "com.android.settings.Settings$BluetoothSettingsActivity"));
    }

    @Test
    public void usableHandlerAcceptsTvBluetooth() {
        assertTrue(SystemSettings.usableHandler(
                "com.android.tv.settings",
                "com.android.tv.settings.accessories.AccessoriesActivity"));
    }

    @Test
    public void pickOutputFallbackPrefersBluetoothNeverSound() {
        Intent bt = SystemSettings.pickOutputFallback(true, null);
        assertEquals(Settings.ACTION_BLUETOOTH_SETTINGS, bt.getAction());
        assertFalse(Settings.ACTION_SOUND_SETTINGS.equals(bt.getAction()));
        Context ctx = RuntimeEnvironment.getApplication();
        Intent settings = SystemSettings.pickOutputFallback(false, ctx);
        assertEquals(Settings.ACTION_SETTINGS, settings.getAction());
        assertFalse(Settings.ACTION_SOUND_SETTINGS.equals(settings.getAction()));
    }

    @Test
    public void soundIntentOnRobolectricFallsBackToSettings() {
        Context ctx = RuntimeEnvironment.getApplication();
        Intent i = SystemSettings.soundIntent(ctx);
        assertNotNull(i);
        assertTrue(Settings.ACTION_SOUND_SETTINGS.equals(i.getAction())
                || Settings.ACTION_SETTINGS.equals(i.getAction()));
    }

    @Test
    public void outputFallbackNeverSoundSettings() {
        Context ctx = RuntimeEnvironment.getApplication();
        Intent i = SystemSettings.outputFallback(ctx);
        assertNotNull(i);
        assertFalse(Settings.ACTION_SOUND_SETTINGS.equals(i.getAction()));
        assertTrue(Settings.ACTION_BLUETOOTH_SETTINGS.equals(i.getAction())
                || Settings.ACTION_SETTINGS.equals(i.getAction()));
    }
}
