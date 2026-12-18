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
import org.robolectric.annotation.LooperMode;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/** Fan Jarvis video: cold startup once, warm still+loop, pause releases the decoder. */
@RunWith(org.robolectric.RobolectricTestRunner.class)
@Config(sdk = 30)
@LooperMode(LooperMode.Mode.PAUSED)
public class JarvisBackdropTest {

    private Activity activity;
    private FrameLayout root;

    @Before
    public void setUp() {
        activity = Robolectric.buildActivity(Activity.class).create().get();
        root = new FrameLayout(activity);
        View content = new View(activity);
        content.setId(R.id.homeContent);
        root.addView(content);
        View rail = new View(activity);
        rail.setId(R.id.fanRail);
        root.addView(rail);
        View clock = new View(activity);
        clock.setId(R.id.clockStack);
        root.addView(clock);
        GlassProfile.set(activity, GlassProfile.DEFAULT);
        JarvisBackdrop.processCold = true;
        JarvisBackdrop.skipCodec = true;
        JarvisBackdrop.testHdmiPresent = true;
    }

    @After
    public void tearDown() {
        GlassProfile.set(activity, GlassProfile.DEFAULT);
        JarvisBackdrop.processCold = true;
        JarvisBackdrop.skipCodec = false;
        JarvisBackdrop.testHdmiPresent = null;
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
        assertEquals(1f, FanHome.hudAlpha(root), 0.01f);
        assertFalse(j.hudHidden);
        assertEquals(View.GONE, root.findViewById(R.id.jarvisBlack).getVisibility());
        assertEquals(View.VISIBLE, root.findViewById(R.id.jarvisVideo).getVisibility());
        assertTrue(j.videoAlpha() < 0.01f);
        assertTrue(j.lastLog.contains("skip") || j.lastLog.contains("still"));
        assertTrue(j.playerReleased());
    }

    @Test
    public void daydreamReturnResumesLoopWithRetainedSurfaceAndReleasedPlayer() {
        JarvisBackdrop j = new JarvisBackdrop(root);
        j.onStart();
        int plays = j.startupPlays;
        assertEquals(R.raw.jarvis_bg_loop_tv, j.playingRaw);
        assertFalse(j.pendingStandbyReplay);

        // Daydream: onPause/onStop release the decoder; TextureView often keeps its ST.
        j.setSurfaceReadyForTest(true);
        j.onPause();
        j.onStop();
        assertTrue(j.playerReleased());
        assertTrue(j.surfaceIsReady());
        assertFalse(j.pendingStandbyReplay);

        j.onStart();
        j.onResume();
        assertEquals("loop must play again after screensaver return",
                R.raw.jarvis_bg_loop_tv, j.playingRaw);
        assertEquals("screensaver return must not replay startup", plays, j.startupPlays);
        assertTrue("log=" + j.lastLog, j.lastLog.contains("loop-rebuild")
                || j.lastLog.contains("skip") || j.lastLog.contains("still")
                || j.lastLog.contains("loop-resume"));
        assertTrue(j.showingStill || j.lastLog.contains("loop-resume"));

        // Same return with a live player still bound to a retained surface: start() again.
        j.attachLivePlayerForTest();
        j.setSurfaceReadyForTest(true);
        j.ensureLoopPlaying();
        assertEquals(R.raw.jarvis_bg_loop_tv, j.playingRaw);
        assertEquals("loop-resume", j.lastLog);
        assertEquals(plays, j.startupPlays);
        assertFalse(j.playerReleased());

        // Released player, ST gone, then TextureView offers a new surface.
        j.onPause();
        assertTrue(j.playerReleased());
        j.setSurfaceReadyForTest(false);
        j.onStart();
        j.onResume();
        assertEquals(R.raw.jarvis_bg_loop_tv, j.playingRaw);
        j.offerSurfaceForTest();
        assertEquals(R.raw.jarvis_bg_loop_tv, j.playingRaw);
        assertEquals(plays, j.startupPlays);
        assertFalse(j.pendingStandbyReplay);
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
    public void fanStartupUsesMediaFocusNoPreferredDevice() {
        GlassProfile.set(activity, GlassProfile.FAN);
        JarvisBackdrop.skipCodec = false;
        JarvisBackdrop.processCold = true;
        JarvisBackdrop.testHdmiPresent = true;
        JarvisBackdrop j = new JarvisBackdrop(root);
        j.setSurfaceReadyForTest(true);
        j.onStart();
        assertEquals(R.raw.jarvis_startup_tv, j.playingRaw);
        assertEquals(1f, j.lastVolume, 0.01f);
        assertEquals(android.media.AudioAttributes.USAGE_MEDIA, j.lastAudioUsage);
        assertEquals(android.media.AudioAttributes.CONTENT_TYPE_MOVIE, j.lastAudioContent);
        assertEquals("none", j.lastPreferredDevice);
        assertFalse(j.lastSetPreferredDevice);
        assertTrue(j.lastWillNotPauseWhenDucked);
        assertFalse("HDMI already listed: no wait", j.outputWaitPending());
        assertEquals("ready", j.lastOutputWait);
        j.close();
    }

    @Test
    public void fanColdBootWaitsForHdmiThenTimeout() {
        GlassProfile.set(activity, GlassProfile.FAN);
        JarvisBackdrop.skipCodec = false;
        JarvisBackdrop.processCold = true;
        JarvisBackdrop.testHdmiPresent = false;
        JarvisBackdrop j = new JarvisBackdrop(root);
        j.setSurfaceReadyForTest(true);
        j.onStart();
        assertTrue(j.outputWaitPending());
        assertEquals("waiting", j.lastOutputWait);
        assertTrue(j.showingBlack);
        j.fireOutputWaitTimeoutForTest();
        assertEquals("timeout", j.lastOutputWait);
        assertFalse(j.outputWaitPending());
        j.close();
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

    @Test
    public void hudHiddenDuringStartupThenRevealedOnComplete() {
        JarvisBackdrop.skipCodec = false;
        JarvisBackdrop.processCold = true;
        JarvisBackdrop j = new JarvisBackdrop(root);
        j.onStart();
        assertEquals(0f, FanHome.hudAlpha(root), 0.01f);
        assertTrue(j.hudHidden);
        assertTrue(j.hudRevealPending());
        assertEquals(R.raw.jarvis_startup_tv, j.playingRaw);
        j.completeStartup();
        assertEquals(1f, FanHome.hudAlpha(root), 0.01f);
        assertFalse(j.hudHidden);
        assertFalse(j.hudRevealPending());
    }

    @Test
    public void hudFadesInAtRevealMs() {
        JarvisBackdrop.skipCodec = false;
        JarvisBackdrop.processCold = true;
        JarvisBackdrop j = new JarvisBackdrop(root);
        j.onStart();
        j.cancelBlackTimeout();
        assertEquals(0f, FanHome.hudAlpha(root), 0.01f);
        assertTrue(j.hudHidden);
        assertTrue(j.hudRevealPending());
        org.robolectric.Shadows.shadowOf(activity.getMainLooper())
                .idleFor(java.time.Duration.ofMillis(JarvisBackdrop.HUD_REVEAL_MS + 40));
        assertFalse(j.hudHidden);
        assertFalse(j.hudRevealPending());
        FanHome.revealHud(root, false);
        assertEquals(1f, FanHome.hudAlpha(root), 0.01f);
    }

    @Test
    public void hudFadesInOnStartupErrorFallback() {
        JarvisBackdrop.skipCodec = false;
        JarvisBackdrop.processCold = true;
        JarvisBackdrop j = new JarvisBackdrop(root);
        j.onStart();
        assertEquals(0f, FanHome.hudAlpha(root), 0.01f);
        j.completeStartup();
        assertEquals(1f, root.findViewById(R.id.homeContent).getAlpha(), 0.01f);
        assertFalse(j.hudHidden);
    }

    @Test
    public void hudFadesInOnBlackTimeoutFallback() {
        JarvisBackdrop.skipCodec = false;
        JarvisBackdrop.processCold = true;
        JarvisBackdrop j = new JarvisBackdrop(root);
        j.onStart();
        assertEquals(0f, FanHome.hudAlpha(root), 0.01f);
        assertTrue(j.blackTimeoutPending());
        org.robolectric.Shadows.shadowOf(activity.getMainLooper())
                .idleFor(java.time.Duration.ofMillis(JarvisBackdrop.BLACK_TIMEOUT_MS + 40));
        assertEquals(1f, FanHome.hudAlpha(root), 0.01f);
        assertFalse(j.hudHidden);
        assertTrue(j.showingStill);
    }
}
