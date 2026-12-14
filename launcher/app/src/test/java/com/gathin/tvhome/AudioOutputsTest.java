package com.gathin.tvhome;

import android.content.ComponentName;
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
 * Sound output: MediaRouter void select is not success, setCommunicationDevice
 * is not a media switch, no-op falls through to TV settings — never Surround.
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
    public void communicationDeviceIsNotAMediaSwitch() {
        assertFalse(AudioOutputs.communicationDeviceSwitchesMedia());
    }

    @Test
    public void voidMediaRouterSelectIsNotASwitch() {
        assertFalse(AudioOutputs.voidSelectRouteIsSwitch());
        assertFalse(AudioOutputs.selectDefaultRoute(RuntimeEnvironment.getApplication()));
        assertFalse(AudioOutputs.selectNamedRoute(
                RuntimeEnvironment.getApplication(), "AA:BB:CC:DD:EE:FF", "JBL"));
    }

    @Test
    public void noOpRouteChangeIsNotVerified() {
        assertFalse(AudioOutputs.verifiedOutputChange(true, false, false));
        assertFalse(AudioOutputs.verifiedOutputChange(false, false, false));
        assertFalse(AudioOutputs.verifiedOutputChange(true, true, true));
        assertFalse(AudioOutputs.verifiedOutputChange(false, true, true));
        assertTrue(AudioOutputs.verifiedOutputChange(true, true, false));
        assertTrue(AudioOutputs.verifiedOutputChange(false, false, true));
    }

    @Test
    public void noOpSelectFallsThroughToSettings() {
        Intent fb = new Intent(Settings.ACTION_SETTINGS);
        assertNull(AudioOutputs.afterSelect(true, false, fb));
        assertNull(AudioOutputs.afterSelect(false, true, fb));
        Intent open = AudioOutputs.afterSelect(false, false, fb);
        assertNotNull(open);
        assertEquals(Settings.ACTION_SETTINGS, open.getAction());
        assertFalse(Settings.ACTION_SOUND_SETTINGS.equals(open.getAction()));
        Context ctx = RuntimeEnvironment.getApplication();
        assertFalse(AudioOutputs.tryVerifiedSwitch(ctx, true, null, "TV speakers"));
        assertFalse(AudioOutputs.tryVerifiedSwitch(ctx, false, "AA:BB", "JBL"));
        Intent after = AudioOutputs.afterSelect(
                AudioOutputs.tryVerifiedSwitch(ctx, false, "AA:BB", "JBL"),
                false,
                AudioOutputs.tvAudioPicker(ctx));
        assertNotNull(after);
        assertFalse(Settings.ACTION_SOUND_SETTINGS.equals(after.getAction()));
    }

    @Test
    public void firstUsableSkipsSurroundAndPhoneSoundStub() {
        Intent sound = new Intent(Settings.ACTION_SOUND_SETTINGS);
        Intent surround = new Intent().setComponent(ComponentName.unflattenFromString(
                "com.android.tv.settings/com.android.tv.settings.device.displaysound.SurroundSoundActivity"));
        Intent display = new Intent().setComponent(ComponentName.unflattenFromString(
                "com.android.tv.settings/com.android.tv.settings.device.displaysound.DisplaySoundActivity"));
        Intent settings = new Intent(Settings.ACTION_SETTINGS);
        Intent picked = AudioOutputs.firstUsable(
                new AudioOutputs.Candidate(sound, "com.android.settings",
                        "com.android.settings.Settings$SoundSettingsActivity"),
                new AudioOutputs.Candidate(surround, "com.android.tv.settings",
                        "com.android.tv.settings.device.displaysound.SurroundSoundActivity"),
                new AudioOutputs.Candidate(display, "com.android.tv.settings",
                        "com.android.tv.settings.device.displaysound.DisplaySoundActivity"),
                new AudioOutputs.Candidate(settings, "com.android.tv.settings",
                        "com.android.tv.settings.MainSettings"));
        assertNotNull(picked);
        assertEquals(display.getComponent(), picked.getComponent());
        assertFalse(Settings.ACTION_SOUND_SETTINGS.equals(picked.getAction()));
        assertFalse(AudioOutputs.isSurround(
                "com.android.tv.settings.device.displaysound.DisplaySoundActivity"));
        assertTrue(AudioOutputs.isSurround(
                "com.android.tv.settings.device.displaysound.SurroundSoundActivity"));
        assertTrue(AudioOutputs.isSurround(
                "com.android.tv.settings.device.displaysound.AdvancedSoundActivity"));
    }

    @Test
    public void bluetoothPickerSkipsPhoneStub() {
        Intent stub = new Intent(Settings.ACTION_BLUETOOTH_SETTINGS);
        Intent accessories = new Intent().setComponent(ComponentName.unflattenFromString(
                "com.android.tv.settings/com.android.tv.settings.accessories.AccessoriesActivity"));
        Intent settings = new Intent(Settings.ACTION_SETTINGS);
        Intent picked = AudioOutputs.firstUsable(
                new AudioOutputs.Candidate(stub, "com.android.settings",
                        "com.android.settings.Settings$BluetoothSettingsActivity"),
                new AudioOutputs.Candidate(accessories, "com.android.tv.settings",
                        "com.android.tv.settings.accessories.AccessoriesActivity"),
                new AudioOutputs.Candidate(settings, "com.android.tv.settings",
                        "com.android.tv.settings.MainSettings"));
        assertEquals(accessories.getComponent(), picked.getComponent());
        assertFalse(Settings.ACTION_SOUND_SETTINGS.equals(picked.getAction()));
    }

    @Test
    public void pickersNeverSoundSettings() {
        Context ctx = RuntimeEnvironment.getApplication();
        assertFalse(Settings.ACTION_SOUND_SETTINGS.equals(
                AudioOutputs.tvAudioPicker(ctx).getAction()));
        assertFalse(Settings.ACTION_SOUND_SETTINGS.equals(
                AudioOutputs.bluetoothPicker(ctx).getAction()));
        assertFalse(Settings.ACTION_SOUND_SETTINGS.equals(
                AudioOutputs.fallback(ctx).getAction()));
    }

    @Test
    public void hdmiSinkTypesCoverArcAndEarc() {
        assertTrue(AudioOutputs.isHdmiSink(android.media.AudioDeviceInfo.TYPE_HDMI));
        assertTrue(AudioOutputs.isHdmiSink(android.media.AudioDeviceInfo.TYPE_HDMI_ARC));
        assertTrue(AudioOutputs.isHdmiSink(29));
        assertFalse(AudioOutputs.isHdmiSink(android.media.AudioDeviceInfo.TYPE_BUILTIN_SPEAKER));
        assertFalse(AudioOutputs.isHdmiSink(android.media.AudioDeviceInfo.TYPE_BLUETOOTH_A2DP));
        android.media.AudioManager am = (android.media.AudioManager)
                RuntimeEnvironment.getApplication().getSystemService(Context.AUDIO_SERVICE);
        assertFalse("Robolectric has no HDMI-ARC; Glass must wait on a real TV",
                AudioOutputs.hasHdmiOutput(am));
        assertNotNull(AudioOutputs.describeOutputs(am));
    }

    @Test
    public void describeAndLog() {
        AudioOutputs.log("tap speakers name=TV speakers addr=null");
        assertTrue(AudioOutputs.lastLog.contains("tap speakers"));
        Intent settings = new Intent(Settings.ACTION_SETTINGS);
        assertEquals(Settings.ACTION_SETTINGS, AudioOutputs.describe(settings));
        Intent explicit = new Intent().setComponent(ComponentName.unflattenFromString(
                "com.android.tv.settings/com.android.tv.settings.MainSettings"));
        assertTrue(AudioOutputs.describe(explicit).contains("tv.settings"));
        assertEquals("none", AudioOutputs.describe(null));
    }
}
