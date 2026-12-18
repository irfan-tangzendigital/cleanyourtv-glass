package com.gathin.tvhome;

import android.app.Activity;
import android.media.session.MediaController;
import android.media.session.MediaSession;
import android.media.session.PlaybackState;
import android.view.KeyEvent;

import org.junit.After;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.util.ArrayList;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

/** Transport when advertised; media-key DOWN+UP when the controller is null, lacks the action, or throws. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 30)
public class MediaTransportTest {

    private MediaSession session;

    @After
    public void release() {
        if (session != null) {
            session.release();
            session = null;
        }
    }

    @Test
    public void transportPlayWhenActionAdvertised() {
        Fake c = new Fake("com.spotify.tv.android", PlaybackState.STATE_PAUSED,
                PlaybackState.ACTION_PLAY | PlaybackState.ACTION_PAUSE);
        List<KeyEvent> keys = new ArrayList<>();
        String path = MediaTransport.fire(MediaTransport.Button.PLAY_PAUSE, c, keys::add);
        assertEquals("transport", path);
        assertEquals(1, c.play);
        assertEquals(0, c.pause);
        assertEquals(0, keys.size());
        assertTrue(MediaTransport.lastLog, MediaTransport.lastLog.contains("press=PLAY_PAUSE"));
        assertTrue(MediaTransport.lastLog, MediaTransport.lastLog.contains("bound=true"));
        assertTrue(MediaTransport.lastLog, MediaTransport.lastLog.contains("pkg=com.spotify.tv.android"));
        assertTrue(MediaTransport.lastLog, MediaTransport.lastLog.contains("path=transport"));
        assertTrue(MediaTransport.lastLog, MediaTransport.lastLog.contains("state=PAUSED"));
    }

    @Test
    public void transportPauseWhenPlaying() {
        Fake c = new Fake("yt", PlaybackState.STATE_PLAYING, PlaybackState.ACTION_PAUSE);
        String path = MediaTransport.fire(MediaTransport.Button.PLAY_PAUSE, c, e -> {});
        assertEquals("transport", path);
        assertEquals(1, c.pause);
        assertEquals(0, c.play);
    }

    @Test
    public void transportSkipPrevNext() {
        long actions = PlaybackState.ACTION_SKIP_TO_PREVIOUS | PlaybackState.ACTION_SKIP_TO_NEXT;
        Fake c = new Fake("pkg", PlaybackState.STATE_PLAYING, actions);
        assertEquals("transport", MediaTransport.fire(MediaTransport.Button.PREV, c, e -> {}));
        assertEquals(1, c.prev);
        assertEquals("transport", MediaTransport.fire(MediaTransport.Button.NEXT, c, e -> {}));
        assertEquals(1, c.next);
        assertTrue(MediaTransport.lastLog.contains("press=NEXT"));
        assertTrue(MediaTransport.lastLog.contains("path=transport"));
    }

    @Test
    public void mediaKeyWhenControllerNull() {
        List<KeyEvent> keys = new ArrayList<>();
        String path = MediaTransport.fire(MediaTransport.Button.PLAY_PAUSE, null, keys::add);
        assertEquals("mediaKey", path);
        assertEquals(2, keys.size());
        assertEquals(KeyEvent.ACTION_DOWN, keys.get(0).getAction());
        assertEquals(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, keys.get(0).getKeyCode());
        assertEquals(KeyEvent.ACTION_UP, keys.get(1).getAction());
        assertEquals(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, keys.get(1).getKeyCode());
        assertTrue(MediaTransport.lastLog.contains("bound=false"));
        assertTrue(MediaTransport.lastLog.contains("path=mediaKey"));
    }

    @Test
    public void mediaKeyWhenActionMissing() {
        Fake c = new Fake("com.google.android.youtube.tv", PlaybackState.STATE_PLAYING, 0);
        List<KeyEvent> keys = new ArrayList<>();
        String path = MediaTransport.fire(MediaTransport.Button.PLAY_PAUSE, c, keys::add);
        assertEquals("mediaKey", path);
        assertEquals(0, c.play);
        assertEquals(0, c.pause);
        assertEquals(2, keys.size());
        assertEquals(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, keys.get(0).getKeyCode());
        assertTrue(MediaTransport.lastLog.contains("path=mediaKey"));
        assertTrue(MediaTransport.canTransport(MediaTransport.Button.PLAY_PAUSE,
                PlaybackState.ACTION_PLAY_PAUSE, true));
        assertFalse(MediaTransport.canTransport(MediaTransport.Button.PLAY_PAUSE, 0, true));
    }

    @Test
    public void mediaKeyWhenTransportThrows() {
        Fake c = new Fake("spotify", PlaybackState.STATE_PAUSED, PlaybackState.ACTION_PLAY);
        c.throwOnTransport = true;
        List<KeyEvent> keys = new ArrayList<>();
        String path = MediaTransport.fire(MediaTransport.Button.PLAY_PAUSE, c, keys::add);
        assertEquals("transportThrow+mediaKey", path);
        assertEquals(2, keys.size());
        assertEquals(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, keys.get(0).getKeyCode());
        assertTrue(MediaTransport.lastLog.contains("path=transportThrow+mediaKey"));
    }

    @Test
    public void mediaKeyPrevNextWhenSkipMissing() {
        Fake c = new Fake("yt", PlaybackState.STATE_PLAYING, PlaybackState.ACTION_PLAY);
        List<KeyEvent> keys = new ArrayList<>();
        MediaTransport.fire(MediaTransport.Button.PREV, c, keys::add);
        MediaTransport.fire(MediaTransport.Button.NEXT, c, keys::add);
        assertEquals(0, c.prev);
        assertEquals(0, c.next);
        assertEquals(4, keys.size());
        assertEquals(KeyEvent.KEYCODE_MEDIA_PREVIOUS, keys.get(0).getKeyCode());
        assertEquals(KeyEvent.KEYCODE_MEDIA_NEXT, keys.get(2).getKeyCode());
        assertEquals(KeyEvent.ACTION_DOWN, keys.get(2).getAction());
        assertEquals(KeyEvent.ACTION_UP, keys.get(3).getAction());
    }

    @Test
    public void mediaControllerTransportControlsPlay() {
        Activity a = Robolectric.buildActivity(Activity.class).create().get();
        session = new MediaSession(a, "glass-np");
        session.setFlags(MediaSession.FLAG_HANDLES_TRANSPORT_CONTROLS
                | MediaSession.FLAG_HANDLES_MEDIA_BUTTONS);
        session.setPlaybackState(new PlaybackState.Builder()
                .setState(PlaybackState.STATE_PAUSED, 0, 1f)
                .setActions(PlaybackState.ACTION_PLAY | PlaybackState.ACTION_PAUSE
                        | PlaybackState.ACTION_PLAY_PAUSE)
                .build());
        session.setActive(true);
        MediaController mc = session.getController();
        MediaTransport.Controller wrap = MediaTransport.from(mc);
        wrap.play();
        wrap.pause();
        wrap.skipNext();
        wrap.skipPrevious();
        List<KeyEvent> keys = new ArrayList<>();
        String path = MediaTransport.fire(MediaTransport.Button.PLAY_PAUSE, wrap, keys::add);
        assertTrue(path, path.equals("transport") || path.contains("mediaKey"));
        assertTrue(MediaTransport.lastLog, MediaTransport.lastLog.contains("bound=true"));
        assertTrue(MediaTransport.lastLog, MediaTransport.lastLog.contains("press=PLAY_PAUSE"));
        assertNotNull(wrap.pkg());
    }

    @Test
    public void seekUsesTransportWhenAdvertised() {
        Fake c = new Fake("pkg", PlaybackState.STATE_PLAYING, PlaybackState.ACTION_SEEK_TO);
        String path = MediaTransport.fire(MediaTransport.Button.SEEK, c, e -> {}, 128_000L);
        assertEquals("transport", path);
        assertEquals(128_000L, c.seekTo);
        assertTrue(MediaTransport.lastLog.contains("press=SEEK"));
    }

    @Test
    public void seekTriesEvenWhenActionNotAdvertised() {
        Fake c = new Fake("pkg", PlaybackState.STATE_PLAYING, 0);
        String path = MediaTransport.fire(MediaTransport.Button.SEEK, c, e -> {}, 50_000L);
        assertEquals("seekToUnadvertised", path);
        assertEquals(50_000L, c.seekTo);
    }

    private static final class Fake implements MediaTransport.Controller {
        final String pkg;
        final int state;
        final long actions;
        boolean throwOnTransport;
        int play, pause, prev, next;
        long seekTo = -1;
        boolean mediaButton;

        Fake(String pkg, int state, long actions) {
            this.pkg = pkg;
            this.state = state;
            this.actions = actions;
        }

        @Override public String pkg() { return pkg; }
        @Override public int state() { return state; }
        @Override public long actions() { return actions; }
        @Override public void play() {
            if (throwOnTransport) throw new IllegalStateException("no play");
            play++;
        }
        @Override public void pause() {
            if (throwOnTransport) throw new IllegalStateException("no pause");
            pause++;
        }
        @Override public void skipPrevious() {
            if (throwOnTransport) throw new IllegalStateException("no prev");
            prev++;
        }
        @Override public void skipNext() {
            if (throwOnTransport) throw new IllegalStateException("no next");
            next++;
        }
        @Override public void seekTo(long positionMs) {
            if (throwOnTransport) throw new IllegalStateException("no seek");
            seekTo = positionMs;
        }
        @Override public boolean dispatchMediaButton(KeyEvent event) { return mediaButton; }
    }
}
