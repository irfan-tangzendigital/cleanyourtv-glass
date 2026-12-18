package com.gathin.tvhome;

import android.app.Activity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;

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

/** Living cats / Alfie city: unmuted startup, muted loop, hard-cut. Fan stays Jarvis. */
@RunWith(org.robolectric.RobolectricTestRunner.class)
@Config(sdk = 30)
@LooperMode(LooperMode.Mode.PAUSED)
public class LivingBackdropTest {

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
    public void livingSelectsCatsAssetsAndHandoffKeepsStartupAudio() {
        GlassProfile.set(activity, GlassProfile.LIVING);
        JarvisBackdrop j = new JarvisBackdrop(root);
        assertEquals(R.drawable.cats_bg_clean, j.assets.still);
        assertEquals(R.raw.cats_startup_tv, j.assets.startup);
        assertEquals(R.raw.cats_bg_loop_tv, j.assets.loop);
        assertTrue(j.assets.cutToLoop);
        ImageView still = root.findViewById(R.id.jarvisStill);
        assertEquals("poster must stay hidden until the loop or a fallback",
                View.INVISIBLE, still.getVisibility());
        j.onStart();
        assertEquals(R.raw.cats_bg_loop_tv, j.playingRaw);
        assertEquals(1f, j.lastStartupVolume, 0.01f);
        assertTrue(j.startupPlays >= 1);
        assertEquals(0f, j.lastVolume, 0.01f);
        assertFalse(j.lastSetLooping);
        assertTrue(j.showingStill);
        assertEquals(View.VISIBLE, still.getVisibility());
        assertTrue(j.playerReleased());
    }

    @Test
    public void livingHardCutsStartupIntoLoopWithoutDroppingAlpha() {
        GlassProfile.set(activity, GlassProfile.LIVING);
        JarvisBackdrop.skipCodec = false;
        JarvisBackdrop j = new JarvisBackdrop(root);
        j.playCutToLoopForTest();
        assertTrue("cats last frame must cut into the loop", j.lastKeptFrame);
        assertEquals(R.raw.cats_bg_loop_tv, j.playingRaw);
        j.close();
    }

    @Test
    public void fanAssetsStayJarvisAndDoNotHardCut() {
        GlassProfile.set(activity, GlassProfile.FAN);
        JarvisBackdrop j = new JarvisBackdrop(root);
        assertEquals(R.drawable.jarvis_bg_clean, j.assets.still);
        assertEquals(R.raw.jarvis_startup_tv, j.assets.startup);
        assertEquals(R.raw.jarvis_bg_loop_tv, j.assets.loop);
        assertFalse(j.assets.cutToLoop);
        j.onStart();
        assertEquals(R.raw.jarvis_bg_loop_tv, j.playingRaw);
        assertEquals(1f, j.lastStartupVolume, 0.01f);
        JarvisBackdrop.skipCodec = false;
        j.playCutToLoopForTest();
        assertFalse(j.lastKeptFrame);
        assertTrue(j.videoAlpha() < 0.01f);
        j.close();
    }

    @Test
    public void livingLoopDoesNotUseSetLoopingAndWatchdogRestarts() {
        GlassProfile.set(activity, GlassProfile.LIVING);
        JarvisBackdrop.skipCodec = false;
        JarvisBackdrop.processCold = false;
        JarvisBackdrop j = new JarvisBackdrop(root);
        int before = j.surfaceRebindCount;
        j.ensureLoopPlaying();
        assertEquals("warm rebuild must rebind once (play), not twice",
                before + 1, j.surfaceRebindCount);
        j.playCutToLoopForTest();
        assertFalse("MStar setLooping swallows onCompletion; living must seek instead",
                j.lastSetLooping);
        assertEquals(R.raw.cats_bg_loop_tv, j.playingRaw);
        assertEquals(0f, j.lastVolume, 0.01f);
        assertEquals("none", j.lastFocusResult);
        j.attachLivePlayerForTest();
        String beforeLog = j.lastLog;
        j.fireLoopWatchdogForTest();
        assertTrue("watchdog log=" + j.lastLog + " before=" + beforeLog,
                j.lastLog.contains("loop-restart") || j.lastLog.contains("loop-rebuild")
                        || j.lastLog.contains("loop-watchdog") || j.lastLog.contains("loop-stuck"));
        j.close();
    }

    @Test
    public void livingAlreadyRunningOnStartDoesNotRebuildOrDoubleRebind() {
        GlassProfile.set(activity, GlassProfile.LIVING);
        JarvisBackdrop.skipCodec = false;
        JarvisBackdrop.processCold = false;
        JarvisBackdrop j = new JarvisBackdrop(root);
        j.attachLivePlayerForTest();
        j.setSurfaceReadyForTest(true);
        int before = j.surfaceRebindCount;
        j.onStart();
        assertEquals("am start on a living Home that is already looping must not rebind",
                before, j.surfaceRebindCount);
        assertEquals("loop-inflight", j.lastLog);
        j.onResume();
        assertEquals("onResume while the loop player is live must not rebuild",
                before, j.surfaceRebindCount);
        assertEquals("loop-inflight", j.lastLog);
        assertEquals(R.raw.cats_bg_loop_tv, j.playingRaw);
        assertFalse(j.playerReleased());
        j.close();
    }

    @Test
    public void coldBootWaitsForHdmiBeforeStartThenPlaysAtFullVolume() {
        GlassProfile.set(activity, GlassProfile.LIVING);
        JarvisBackdrop.skipCodec = false;
        JarvisBackdrop.processCold = true;
        JarvisBackdrop.testHdmiPresent = false;
        JarvisBackdrop j = new JarvisBackdrop(root);
        j.setSurfaceReadyForTest(true);
        j.onStart();
        assertEquals(R.raw.cats_startup_tv, j.playingRaw);
        assertTrue("cold boot must wait for HDMI-ARC log=" + j.lastLog, j.outputWaitPending());
        assertEquals("waiting", j.lastOutputWait);
        assertFalse("must not start() before ARC is listed", j.playbackStarted);
        assertEquals(1f, j.lastVolume, 0.01f);
        assertEquals(android.media.AudioAttributes.USAGE_MEDIA, j.lastAudioUsage);
        assertEquals(android.media.AudioAttributes.CONTENT_TYPE_MOVIE, j.lastAudioContent);
        assertFalse(j.lastSetPreferredDevice);
        j.notifyHdmiForTest();
        assertFalse(j.outputWaitPending());
        assertEquals("hdmi", j.lastOutputWait);
        assertTrue("start after ARC log=" + j.lastLog, j.playbackStarted || j.lastLog.contains("startup-playing")
                || j.lastLog.contains("prepared-wait") || j.lastLog.contains("output-hdmi"));
        assertEquals(1f, j.lastVolume, 0.01f);
        j.close();
    }

    @Test
    public void homeRailReplayDoesNotWaitForHdmi() {
        GlassProfile.set(activity, GlassProfile.LIVING);
        JarvisBackdrop.skipCodec = false;
        JarvisBackdrop.processCold = false;
        JarvisBackdrop.testHdmiPresent = false;
        JarvisBackdrop j = new JarvisBackdrop(root);
        j.setSurfaceReadyForTest(true);
        j.replayStartup();
        assertFalse("Home tap must not wait for HDMI", j.outputWaitPending());
        assertEquals("no-wait", j.lastOutputWait);
        j.close();
    }

    @Test
    public void coldBootTimeoutStartsAnyway() {
        GlassProfile.set(activity, GlassProfile.LIVING);
        JarvisBackdrop.skipCodec = false;
        JarvisBackdrop.processCold = true;
        JarvisBackdrop.testHdmiPresent = false;
        JarvisBackdrop j = new JarvisBackdrop(root);
        j.setSurfaceReadyForTest(true);
        j.onStart();
        assertTrue(j.outputWaitPending());
        j.fireOutputWaitTimeoutForTest();
        assertFalse(j.outputWaitPending());
        assertEquals("timeout", j.lastOutputWait);
        j.close();
    }

    @Test
    public void livingStartupRequestsMediaFocusAtFullVolume() {
        GlassProfile.set(activity, GlassProfile.LIVING);
        JarvisBackdrop.skipCodec = false;
        JarvisBackdrop.processCold = true;
        JarvisBackdrop j = new JarvisBackdrop(root);
        j.setSurfaceReadyForTest(true);
        j.onStart();
        assertEquals(R.raw.cats_startup_tv, j.playingRaw);
        assertEquals(1f, j.lastVolume, 0.01f);
        assertEquals(1f, j.lastStartupVolume, 0.01f);
        assertFalse("living startup must request AUDIOFOCUS_GAIN on STREAM_MUSIC",
                "none".equals(j.lastFocusResult));
        assertEquals(android.media.AudioAttributes.USAGE_MEDIA, j.lastAudioUsage);
        assertEquals(android.media.AudioAttributes.CONTENT_TYPE_MOVIE, j.lastAudioContent);
        assertEquals("none", j.lastPreferredDevice);
        assertFalse("must not call setPreferredDevice", j.lastSetPreferredDevice);
        assertEquals(1f, j.lastVolume, 0.01f);
        j.close();
    }

    @Test
    public void livingStartupPreparesDuringBlackBeforeSurface() {
        GlassProfile.set(activity, GlassProfile.LIVING);
        JarvisBackdrop.skipCodec = false;
        JarvisBackdrop.processCold = true;
        JarvisBackdrop j = new JarvisBackdrop(root);
        j.setSurfaceReadyForTest(false);
        j.onStart();
        assertEquals(R.raw.cats_startup_tv, j.playingRaw);
        assertTrue("must prepare during black log=" + j.lastLog, j.preparedDuringBlack);
        assertTrue("black log=" + j.lastLog + " still=" + j.showingStill, j.showingBlack);
        j.offerSurfaceForTest();
        j.close();
    }

    @Test
    public void livingStartupStaysBlackNotPosterAndRequestsFocus() {
        GlassProfile.set(activity, GlassProfile.LIVING);
        JarvisBackdrop.skipCodec = false;
        JarvisBackdrop.processCold = true;
        JarvisBackdrop j = new JarvisBackdrop(root);
        j.setSurfaceReadyForTest(false);
        assertTrue(j.showingBlack);
        ImageView still = root.findViewById(R.id.jarvisStill);
        View black = root.findViewById(R.id.jarvisBlack);
        assertEquals(View.INVISIBLE, still.getVisibility());
        assertEquals(View.VISIBLE, black.getVisibility());
        j.onStart();
        assertEquals(R.raw.cats_startup_tv, j.playingRaw);
        assertEquals(1f, j.lastVolume, 0.01f);
        assertEquals(1f, j.lastStartupVolume, 0.01f);
        assertEquals("still vis log=" + j.lastLog, View.INVISIBLE, still.getVisibility());
        assertTrue(j.showingBlack);
        org.robolectric.Shadows.shadowOf(activity.getMainLooper())
                .idleFor(java.time.Duration.ofMillis(JarvisBackdrop.BLACK_TIMEOUT_MS + 40));
        assertTrue("poster must not replace black at the 2.5s fan timeout", j.showingBlack);
        assertEquals(View.INVISIBLE, still.getVisibility());
        assertFalse(j.showingStill);
        j.close();
    }

    @Test
    public void fanWarmRebuildStillUsesSetLooping() {
        GlassProfile.set(activity, GlassProfile.FAN);
        JarvisBackdrop.skipCodec = false;
        JarvisBackdrop j = new JarvisBackdrop(root);
        j.playCutToLoopForTest();
        assertTrue(j.lastSetLooping);
        assertFalse(j.lastKeptFrame);
        j.close();
    }

    @Test
    public void livingDefersAfterStartupUntilComplete() {
        GlassProfile.set(activity, GlassProfile.LIVING);
        JarvisBackdrop.skipCodec = false;
        JarvisBackdrop j = new JarvisBackdrop(root);
        final int[] n = {0};
        j.runAfterStartup(() -> n[0]++);
        assertEquals("living must not inflate rows during the intro", 0, n[0]);
        j.completeStartup();
        assertEquals(1, n[0]);
        j.runAfterStartup(() -> n[0]++);
        assertEquals("already complete runs immediately", 2, n[0]);
        j.close();
    }

    @Test
    public void livingDoesNotArmHudUntilFirstFrame() {
        GlassProfile.set(activity, GlassProfile.LIVING);
        JarvisBackdrop.skipCodec = false;
        JarvisBackdrop.processCold = true;
        JarvisBackdrop j = new JarvisBackdrop(root);
        j.onStart();
        assertFalse("living HUD timer starts at MEDIA_INFO_VIDEO_RENDERING_START",
                j.hudRevealPending());
        j.close();
    }

    @Test
    public void defaultProfileResolvesJarvisAssetsWithoutBuildingABed() {
        GlassProfile.set(activity, GlassProfile.DEFAULT);
        JarvisBackdrop.Assets a = JarvisBackdrop.Assets.forProfile(activity);
        assertEquals(R.raw.jarvis_startup_tv, a.startup);
        assertFalse(a.cutToLoop);
        JarvisBackdrop.Assets cats = JarvisBackdrop.Assets.cats();
        assertEquals(R.raw.cats_startup_tv, cats.startup);
        assertTrue(cats.cutToLoop);
        assertEquals(JarvisBackdrop.LIVING_VIDEO_SCALE, cats.cropScale, 0.001f);
    }

    @Test
    public void alfiePicksCityClipsAndCutsToLoopWithoutCatsCrop() {
        GlassProfile.set(activity, GlassProfile.ALFIE);
        JarvisBackdrop.Assets a = JarvisBackdrop.Assets.forProfile(activity);
        assertEquals(0, a.still);
        assertEquals(R.raw.city_startup_tv, a.startup);
        assertEquals(R.raw.city_bg_loop_tv, a.loop);
        assertTrue(a.cutToLoop);
        assertEquals(1f, a.cropScale, 0.001f);
        JarvisBackdrop j = new JarvisBackdrop(root);
        assertEquals(R.raw.city_startup_tv, j.assets.startup);
        assertEquals(R.raw.city_bg_loop_tv, j.assets.loop);
        assertTrue(j.assets.cutToLoop);
        assertEquals(1f, j.assets.cropScale, 0.001f);
        j.applyLivingCrop();
        j.close();
    }

    @Test
    public void alfieLoopStartsMuted() {
        GlassProfile.set(activity, GlassProfile.ALFIE);
        JarvisBackdrop.skipCodec = false;
        JarvisBackdrop.processCold = false;
        JarvisBackdrop j = new JarvisBackdrop(root);
        j.playCutToLoopForTest();
        assertFalse("MStar setLooping swallows onCompletion; city must seek like cats",
                j.lastSetLooping);
        assertEquals(R.raw.city_bg_loop_tv, j.playingRaw);
        assertEquals(0f, j.lastVolume, 0.01f);
        assertEquals("none", j.lastFocusResult);
        j.close();
    }

    @Test
    public void alfieStartupVolumeIsAudible() {
        GlassProfile.set(activity, GlassProfile.ALFIE);
        JarvisBackdrop.skipCodec = false;
        JarvisBackdrop.processCold = true;
        JarvisBackdrop j = new JarvisBackdrop(root);
        j.setSurfaceReadyForTest(true);
        j.onStart();
        assertEquals(R.raw.city_startup_tv, j.playingRaw);
        assertEquals(1f, j.lastVolume, 0.01f);
        assertEquals(1f, j.lastStartupVolume, 0.01f);
        assertFalse("alfie startup must request AUDIOFOCUS_GAIN on STREAM_MUSIC",
                "none".equals(j.lastFocusResult));
        j.close();
    }
}
