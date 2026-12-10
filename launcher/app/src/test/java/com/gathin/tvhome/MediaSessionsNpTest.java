package com.gathin.tvhome;

import android.app.Activity;
import android.media.session.MediaSessionManager;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.TextView;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.annotation.Config;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

@RunWith(org.robolectric.RobolectricTestRunner.class)
@Config(sdk = 30)
public class MediaSessionsNpTest {

    @Test
    public void glassNpLogsGrantedAndCount() {
        Activity a = Robolectric.buildActivity(Activity.class).create().get();
        MediaSessionManager msm = a.getSystemService(MediaSessionManager.class);
        String log = MediaSessions.logGlassNp(a, msm);
        assertNotNull(log);
        assertTrue(log, log.contains("granted="));
        assertTrue(log, log.contains("n="));
        assertEquals(log, MediaSessions.lastLog);
        assertFalse(MediaSessions.listenerGranted(a));
    }

    @Test
    public void deniedCardSaysAllowAccess() {
        Activity a = Robolectric.buildActivity(Activity.class).create().get();
        View card = LayoutInflater.from(a).inflate(R.layout.now_playing_alfie_home, null, false);
        AlfieHome.bindNowPlayingDenied(card);
        assertEquals("Allow access", String.valueOf(((TextView) card.findViewById(R.id.npTitle)).getText()));
        assertEquals(View.VISIBLE, card.getVisibility());
    }

    @Test
    public void idleCardSaysNothingPlaying() {
        Activity a = Robolectric.buildActivity(Activity.class).create().get();
        View card = LayoutInflater.from(a).inflate(R.layout.now_playing_alfie_home, null, false);
        AlfieHome.bindNowPlayingIdle(card);
        assertEquals("Nothing playing", String.valueOf(((TextView) card.findViewById(R.id.npTitle)).getText()));
    }
}
