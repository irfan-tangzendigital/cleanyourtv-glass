package com.gathin.tvhome;

import android.app.Activity;
import android.view.View;
import android.widget.FrameLayout;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.annotation.Config;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/** Fan Jarvis video: cold startup once, warm still+loop, pause releases the decoder. */
@RunWith(org.robolectric.RobolectricTestRunner.class)
@Config(sdk = 30)
public class JarvisBackdropTest {

    private Activity activity;
    private FrameLayout root;

    @Before
    public void setUp() {
        activity = Robolectric.buildActivity(Activity.class).create().get();
        root = new FrameLayout(activity);
        JarvisBackdrop.processCold = true;
        JarvisBackdrop.skipCodec = true;
    }

    @After
    public void tearDown() {
        JarvisBackdrop.processCold = true;
        JarvisBackdrop.skipCodec = false;
    }

    @Test
    public void coldStartPlaysStartupThenLoopStill() {
        JarvisBackdrop j = new JarvisBackdrop(root);
        assertTrue(j.showingBlack);
        assertFalse(j.showingStill);
        assertEquals(View.VISIBLE, root.findViewById(R.id.jarvisStill).getVisibility());
        assertEquals(View.VISIBLE, root.findViewById(R.id.jarvisVideo).getVisibility());
        assertEquals(0, root.indexOfChild(root.findViewById(R.id.jarvisStill)));
        assertEquals(1, root.indexOfChild(root.findViewById(R.id.jarvisVideo)));
        assertEquals(2, root.indexOfChild(root.findViewById(R.id.jarvisBlack)));
        j.onStart();
        assertEquals(R.raw.jarvis_bg_loop_tv, j.playingRaw);
        assertTrue(j.showingStill);
        assertFalse(j.showingBlack);
        assertEquals(View.GONE, root.findViewById(R.id.jarvisBlack).getVisibility());
        assertEquals(View.VISIBLE, root.findViewById(R.id.jarvisVideo).getVisibility());
        assertTrue(j.videoAlpha() < 0.01f);
        assertTrue(j.lastLog.contains("skip") || j.lastLog.contains("still"));
        assertTrue(j.playerReleased());
    }

    @Test
    public void pauseReleasesAndWarmResumeDoesNotReplayStartup() {
        JarvisBackdrop j = new JarvisBackdrop(root);
        j.onStart();
        int afterCold = j.playingRaw;
        assertEquals(R.raw.jarvis_bg_loop_tv, afterCold);
        j.onPause();
        assertTrue(j.playerReleased());
        j.onStop();
        assertTrue(j.playerReleased());
        j.onResume();
        assertTrue(j.showingStill);
        assertEquals(R.raw.jarvis_bg_loop_tv, j.playingRaw);
        assertFalse(JarvisBackdrop.processCold);
        j.onPause();
        j.onResume();
        assertEquals(R.raw.jarvis_bg_loop_tv, j.playingRaw);
        assertTrue(j.showingStill);
    }

    @Test
    public void codecErrorFallsBackToStill() {
        JarvisBackdrop.skipCodec = false;
        JarvisBackdrop.processCold = false;
        JarvisBackdrop j = new JarvisBackdrop(root);
        j.onResume();
        assertTrue(j.showingStill);
        assertTrue(j.playerReleased());
        assertTrue(j.lastLog.contains("fallback") || j.lastLog.contains("still")
                || j.lastLog.contains("wait-surface") || j.lastLog.contains("skip"));
    }

    @Test
    public void startupIsUnmutedAndLoopCompletionRebuildsWhenPlayerGone() {
        JarvisBackdrop j = new JarvisBackdrop(root);
        j.onStart();
        assertEquals(1f, j.lastStartupVolume, 0.01f);
        assertTrue(j.startupPlays >= 1);
        assertEquals(0f, j.lastVolume, 0.01f);
        assertEquals(R.raw.jarvis_bg_loop_tv, j.playingRaw);
        assertFalse(j.handleLoopComplete());
        assertTrue(j.lastLog.contains("loop-rebuild") || j.lastLog.contains("skip"));
        assertEquals(R.raw.jarvis_bg_loop_tv, j.playingRaw);
    }

    @Test
    public void preparedCancelsBlackTimeout() {
        JarvisBackdrop.skipCodec = false;
        JarvisBackdrop.processCold = true;
        JarvisBackdrop j = new JarvisBackdrop(root);
        j.onStart();
        assertTrue(j.blackTimeoutPending());
        j.cancelBlackTimeout();
        assertFalse(j.blackTimeoutPending());
    }

    @Test
    public void midWakeReleaseReplaysStartupInsteadOfLoop() {
        JarvisBackdrop.skipCodec = false;
        JarvisBackdrop.processCold = true;
        JarvisBackdrop j = new JarvisBackdrop(root);
        j.onStart();
        assertTrue(j.startupPending);
        assertTrue(j.startupStillOwed());
        assertEquals(R.raw.jarvis_startup_tv, j.playingRaw);
        int plays = j.startupPlays;
        j.onPause();
        assertTrue(j.startupPending);
        assertTrue(j.startupStillOwed());
        assertTrue(j.playerReleased());
        j.onResume();
        assertEquals(plays + 1, j.startupPlays);
        assertEquals(R.raw.jarvis_startup_tv, j.playingRaw);
        assertTrue(j.startupPending);
        j.onStop();
        assertTrue(j.startupStillOwed());
        j.completeStartup();
        assertFalse(j.startupStillOwed());
        j.onPause();
        j.onResume();
        assertEquals(plays + 1, j.startupPlays);
        assertEquals(R.raw.jarvis_bg_loop_tv, j.playingRaw);
        assertTrue(j.showingStill);
    }

    @Test
    public void standbyWakeReplaysStartupOnceWarmResumeDoesNot() {
        JarvisBackdrop j = new JarvisBackdrop(root);
        j.onStart();
        int afterCold = j.startupPlays;
        assertTrue(afterCold >= 1);
        j.onPause();
        j.onResume();
        assertEquals(afterCold, j.startupPlays);
        assertEquals(R.raw.jarvis_bg_loop_tv, j.playingRaw);
        j.onScreenOff();
        assertTrue(j.pendingStandbyReplay);
        j.onPause();
        j.onStop();
        j.onScreenOn(false);
        assertTrue(j.pendingStandbyReplay);
        j.onStart();
        assertEquals(afterCold + 1, j.startupPlays);
        assertFalse(j.pendingStandbyReplay);
        j.onPause();
        j.onResume();
        assertEquals(afterCold + 1, j.startupPlays);
        j.onScreenOff();
        j.onScreenOn(true);
        assertEquals(afterCold + 2, j.startupPlays);
        assertFalse(j.pendingStandbyReplay);
    }
}
