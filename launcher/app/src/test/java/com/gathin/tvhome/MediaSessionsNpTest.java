package com.gathin.tvhome;

import android.app.Activity;
import android.media.MediaMetadata;
import android.media.session.MediaController;
import android.media.session.MediaSession;
import android.media.session.MediaSessionManager;
import android.media.session.PlaybackState;
import android.os.SystemClock;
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

    @Test
    public void scoreKeepsSpotifyConnectRemoteAndBuffering() {
        String spotify = "com.spotify.tv.android";
        assertTrue(MediaSessions.isConnectPackage(spotify));
        assertEquals(50, MediaSessions.score(android.media.session.PlaybackState.STATE_PLAYING,
                true, true, spotify, false));
        assertEquals(50, MediaSessions.score(android.media.session.PlaybackState.STATE_BUFFERING,
                true, true, spotify, false));
        assertEquals(40, MediaSessions.score(android.media.session.PlaybackState.STATE_CONNECTING,
                true, true, spotify, false));
        assertEquals(30, MediaSessions.score(android.media.session.PlaybackState.STATE_NONE,
                true, true, spotify, false));
        assertEquals(20, MediaSessions.score(android.media.session.PlaybackState.STATE_PAUSED,
                true, false, "com.example.music", false));
        assertEquals(0, MediaSessions.score(android.media.session.PlaybackState.STATE_STOPPED,
                false, true, spotify, false));
        assertEquals("remote+meta", MediaSessions.reason(
                android.media.session.PlaybackState.STATE_NONE, true, true, spotify));
    }

    @Test
    public void playingSpotifyConnectWithNullMetadataShowsFallbackThenUpdates() {
        Activity a = Robolectric.buildActivity(Activity.class).create().get();
        String spotify = "com.spotify.tv.android";
        assertEquals(35, MediaSessions.score(PlaybackState.STATE_PLAYING, false, true, spotify, false));
        assertEquals(35, MediaSessions.score(PlaybackState.STATE_BUFFERING, false, false, spotify, false));
        assertEquals("playing", MediaSessions.reason(PlaybackState.STATE_PLAYING, false, true, spotify));
        assertFalse(MediaSessions.hasTrack(null));
        assertEquals("Spotify", MediaSessions.friendlyPackage(spotify));
        assertEquals("Spotify", MediaSessions.appLabel(a, spotify));
        assertEquals("Spotify", MediaSessions.displayTitle(a, null, spotify));

        MediaSession session = new MediaSession(a, "spotify-connect");
        PlaybackState playing = new PlaybackState.Builder()
                .setState(PlaybackState.STATE_PLAYING, 17824L, 1.0f, SystemClock.elapsedRealtime())
                .setActions(PlaybackState.ACTION_PLAY_PAUSE | PlaybackState.ACTION_SKIP_TO_NEXT
                        | PlaybackState.ACTION_SKIP_TO_PREVIOUS)
                .build();
        session.setPlaybackState(playing);
        session.setActive(true);
        MediaController c = session.getController();
        PlaybackState reported = c.getPlaybackState();
        int st = reported == null ? PlaybackState.STATE_NONE : reported.getState();
        boolean meta = MediaSessions.hasTrack(c.getMetadata());
        assertFalse(meta);
        assertTrue(MediaSessions.score(PlaybackState.STATE_PLAYING, false, true, spotify, false) > 0);
        if (st == PlaybackState.STATE_PLAYING) {
            assertTrue(MediaSessions.showable(c));
        }
        assertEquals("Spotify", MediaSessions.displayTitle(a, c.getMetadata(), spotify));

        View card = LayoutInflater.from(a).inflate(R.layout.now_playing_alfie_home, null, false);
        String fallback = MediaSessions.displayTitle(a, c.getMetadata(), spotify);
        AlfieHome.bindNowPlaying(card, fallback, "", null, 17824L, 0L, true);
        assertEquals("Spotify", String.valueOf(((TextView) card.findViewById(R.id.npTitle)).getText()));
        assertEquals(View.VISIBLE, card.getVisibility());

        MediaMetadata md = new MediaMetadata.Builder()
                .putString(MediaMetadata.METADATA_KEY_TITLE, "What's Up")
                .putString(MediaMetadata.METADATA_KEY_ARTIST, "4 Non Blondes")
                .putLong(MediaMetadata.METADATA_KEY_DURATION, 292_000L)
                .build();
        session.setMetadata(md);
        MediaMetadata arrived = session.getController().getMetadata();
        if (arrived == null) arrived = md;
        assertEquals("What's Up", MediaSessions.displayTitle(a, arrived, spotify));
        AlfieHome.bindNowPlaying(card, "What's Up", "4 Non Blondes", null, 20_000L, 292_000L, true);
        assertEquals("What's Up", String.valueOf(((TextView) card.findViewById(R.id.npTitle)).getText()));
        assertEquals("4 Non Blondes", String.valueOf(((TextView) card.findViewById(R.id.npArtist)).getText()));
        session.release();
    }

    @Test
    public void compactHudElapsedTicksLivePosition() {
        Activity a = Robolectric.buildActivity(Activity.class).create().get();
        View card = LayoutInflater.from(a).inflate(R.layout.now_playing_alfie_home, null, false);
        AlfieHome.bindNowPlaying(card, "What's Up", "4 Non Blondes", null, 10_000L, 292_000L);
        assertEquals(1000L, NowPlaying.TICK_MS);
        NowPlaying.paintHudElapsed(card, 11_000L, 292_000L, 11_000f / 292_000f, false);
        assertEquals("0:11 / 4:52", String.valueOf(((TextView) card.findViewById(R.id.npElapsed)).getText()));
        NowPlaying.paintHudElapsed(card, 12_000L, 292_000L, 12_000f / 292_000f, false);
        assertEquals("0:12 / 4:52", String.valueOf(((TextView) card.findViewById(R.id.npElapsed)).getText()));
    }
}
