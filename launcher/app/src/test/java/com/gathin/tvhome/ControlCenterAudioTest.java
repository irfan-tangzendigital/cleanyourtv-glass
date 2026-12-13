package com.gathin.tvhome;

import android.content.Intent;
import android.provider.Settings;
import android.view.KeyEvent;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.LooperMode;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

/**
 * Control Center Audio opens the in-app output list (TV speakers, pair more),
 * and a row that cannot switch in-app opens Bluetooth/Settings — not Sound.
 */
@RunWith(org.robolectric.RobolectricTestRunner.class)
@Config(sdk = 30, qualifiers = "w1920dp-h1080dp-mdpi")
@LooperMode(LooperMode.Mode.PAUSED)
public class ControlCenterAudioTest {

    @Test
    public void audioTileOpensOutputListWithTvSpeakersAndPair() {
        ActivityController<ControlCenterActivity> c =
                Robolectric.buildActivity(ControlCenterActivity.class);
        ControlCenterActivity a = c.create().start().resume().get();
        View tiles = a.findViewById(R.id.tiles);
        View audioPage = a.findViewById(R.id.audioPage);
        assertEquals(View.VISIBLE, tiles.getVisibility());
        assertEquals(View.GONE, audioPage.getVisibility());
        a.findViewById(R.id.tileAudio).performClick();
        shadowOf(a.getMainLooper()).idle();
        assertEquals(View.GONE, tiles.getVisibility());
        assertEquals(View.VISIBLE, audioPage.getVisibility());
        LinearLayout rows = a.findViewById(R.id.audioRows);
        assertTrue("TV speakers + pair", rows.getChildCount() >= 2);
        TextView first = rows.getChildAt(0).findViewById(R.id.title);
        assertEquals(a.getString(R.string.cc_tv_speakers), String.valueOf(first.getText()));
        TextView last = rows.getChildAt(rows.getChildCount() - 1).findViewById(R.id.title);
        assertEquals(a.getString(R.string.cc_pair), String.valueOf(last.getText()));
        a.onKeyDown(KeyEvent.KEYCODE_BACK, new KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_BACK));
        assertEquals(View.VISIBLE, tiles.getVisibility());
        assertEquals(View.GONE, audioPage.getVisibility());
        c.destroy();
    }

    @Test
    public void pairRowOpensBluetoothOrSettingsNeverSoundStub() {
        ActivityController<ControlCenterActivity> c =
                Robolectric.buildActivity(ControlCenterActivity.class);
        ControlCenterActivity a = c.create().start().resume().get();
        a.findViewById(R.id.tileAudio).performClick();
        shadowOf(a.getMainLooper()).idle();
        LinearLayout rows = a.findViewById(R.id.audioRows);
        View pair = rows.getChildAt(rows.getChildCount() - 1);
        pair.performClick();
        shadowOf(a.getMainLooper()).idle();
        Intent started = shadowOf(a).getNextStartedActivity();
        assertNotNull(started);
        assertFalse(Settings.ACTION_SOUND_SETTINGS.equals(started.getAction()));
        assertTrue(Settings.ACTION_BLUETOOTH_SETTINGS.equals(started.getAction())
                || Settings.ACTION_SETTINGS.equals(started.getAction()));
        c.destroy();
    }

    @Test
    public void speakersRowWithNoBluetoothStaysOnList() {
        ActivityController<ControlCenterActivity> c =
                Robolectric.buildActivity(ControlCenterActivity.class);
        ControlCenterActivity a = c.create().start().resume().get();
        a.findViewById(R.id.tileAudio).performClick();
        shadowOf(a.getMainLooper()).idle();
        LinearLayout rows = a.findViewById(R.id.audioRows);
        rows.getChildAt(0).performClick();
        shadowOf(a.getMainLooper()).idle();
        Intent started = shadowOf(a).getNextStartedActivity();
        assertTrue("already on TV speakers: do not bounce to Sound settings",
                started == null
                        || !Settings.ACTION_SOUND_SETTINGS.equals(started.getAction()));
        assertEquals(View.VISIBLE, a.findViewById(R.id.audioPage).getVisibility());
        c.destroy();
    }
}
