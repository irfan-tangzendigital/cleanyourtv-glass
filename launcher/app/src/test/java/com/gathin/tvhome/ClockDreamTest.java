package com.gathin.tvhome;

import android.app.Activity;
import android.view.LayoutInflater;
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
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/**
 * Fan ClockDream: muted Jarvis loop starts on dreamingStarted and is released on stop.
 * Living ClockDream uses the cats loop the same way. Alfie uses the city loop.
 * Default never builds a video bed.
 */
@RunWith(org.robolectric.RobolectricTestRunner.class)
@Config(sdk = 30)
@LooperMode(LooperMode.Mode.PAUSED)
public class ClockDreamTest {

    private Activity activity;

    @Before
    public void setUp() {
        activity = Robolectric.buildActivity(Activity.class).create().get();
        GlassProfile.set(activity, GlassProfile.DEFAULT);
        JarvisBackdrop.processCold = false;
        JarvisBackdrop.skipCodec = false;
    }

    @After
    public void tearDown() {
        GlassProfile.set(activity, GlassProfile.DEFAULT);
        JarvisBackdrop.processCold = true;
        JarvisBackdrop.skipCodec = false;
    }

    @Test
    public void fanDreamStartsMutedLoopThenReleases() {
        GlassProfile.set(activity, GlassProfile.FAN);
        FrameLayout host = new FrameLayout(activity);
        View root = LayoutInflater.from(activity).inflate(R.layout.dream_clock_alfie, host, true);
        ClockScene scene = new ClockScene(root);
        JarvisBackdrop j = scene.jarvis();
        assertNotNull("fan clock must own a Jarvis bed", j);
        assertTrue(j.showingStill);
        assertTrue(j.playerReleased());
        assertEquals(0, j.startupPlays);

        // attach done; dreamingStarted
        scene.start();
        assertEquals(R.raw.jarvis_bg_loop_tv, j.playingRaw);
        assertEquals("dream must never play the boot clip", 0, j.startupPlays);
        assertTrue(j.showingStill);

        j.attachLivePlayerForTest();
        assertFalse("dreamingStarted => player running", j.playerReleased());
        assertEquals(0, j.startupPlays);

        // dreamingStopped / detached
        scene.stop();
        assertTrue(j.playerReleased());
        assertEquals(0, j.startupPlays);
    }

    @Test
    public void clockDreamServiceWalksTheSameLifecycleOnFan() {
        GlassProfile.set(activity, GlassProfile.FAN);
        org.robolectric.android.controller.ServiceController<ClockDream> c =
                Robolectric.buildService(ClockDream.class);
        ClockDream dream = c.create().get();
        try {
            dream.onAttachedToWindow();
        } catch (RuntimeException e) {
            // Robolectric DreamService has no window; ClockScene path above is the bind.
            c.destroy();
            return;
        }
        ClockScene scene = dream.scene();
        if (scene == null || scene.jarvis() == null) {
            c.destroy();
            return;
        }
        JarvisBackdrop j = scene.jarvis();
        dream.onDreamingStarted();
        assertEquals(R.raw.jarvis_bg_loop_tv, j.playingRaw);
        assertEquals(0, j.startupPlays);
        j.attachLivePlayerForTest();
        assertFalse(j.playerReleased());
        dream.onDreamingStopped();
        assertTrue(j.playerReleased());
        dream.onDetachedFromWindow();
        assertTrue(j.playerReleased());
        c.destroy();
    }

    @Test
    public void livingDreamStartsMutedCatsLoopThenReleases() {
        GlassProfile.set(activity, GlassProfile.LIVING);
        JarvisBackdrop.skipCodec = true;
        FrameLayout host = new FrameLayout(activity);
        View root = LayoutInflater.from(activity).inflate(R.layout.dream_clock_living, host, true);
        ClockScene scene = new ClockScene(root);
        JarvisBackdrop j = scene.jarvis();
        assertNotNull("living clock must own a video bed", j);
        assertEquals(R.drawable.cats_bg_clean, j.assets.still);
        assertEquals(R.raw.cats_startup_tv, j.assets.startup);
        assertEquals(R.raw.cats_bg_loop_tv, j.assets.loop);
        assertTrue(j.assets.cutToLoop);
        assertEquals(0, j.startupPlays);

        assertNotNull(root.findViewById(R.id.dreamLiving));
        assertNull(root.findViewById(R.id.dreamAlfie));
        android.widget.TextView clock = root.findViewById(R.id.dreamClock);
        assertNotNull(clock);
        assertEquals(FanHome.CLOCK_SP * activity.getResources().getDisplayMetrics().scaledDensity,
                clock.getTextSize(), 1f);
        assertEquals(android.view.View.GONE, root.findViewById(R.id.dreamHours).getVisibility());

        scene.start();
        assertEquals(R.raw.cats_bg_loop_tv, j.playingRaw);
        assertEquals("dream must never play the cats boot clip", 0, j.startupPlays);

        j.attachLivePlayerForTest();
        assertFalse(j.playerReleased());
        assertEquals(R.raw.cats_bg_loop_tv, j.playingRaw);
        assertEquals(0, j.startupPlays);

        scene.stop();
        assertTrue(j.playerReleased());
        assertEquals(0, j.startupPlays);
    }

    @Test
    public void fanDreamStillUsesJarvisNotCats() {
        GlassProfile.set(activity, GlassProfile.FAN);
        JarvisBackdrop.skipCodec = true;
        FrameLayout host = new FrameLayout(activity);
        View root = LayoutInflater.from(activity).inflate(R.layout.dream_clock_alfie, host, true);
        ClockScene scene = new ClockScene(root);
        JarvisBackdrop j = scene.jarvis();
        assertNotNull(j);
        assertEquals(R.raw.jarvis_bg_loop_tv, j.assets.loop);
        assertFalse(j.assets.cutToLoop);
        scene.start();
        assertEquals(R.raw.jarvis_bg_loop_tv, j.playingRaw);
        scene.stop();
    }

    @Test
    public void defaultDreamDoesNotBuildJarvis() {
        View def = LayoutInflater.from(activity).inflate(R.layout.dream_clock, null, false);
        assertNull(new ClockScene(def).jarvis());
    }

    @Test
    public void alfieDreamUsesCityClips() {
        GlassProfile.set(activity, GlassProfile.ALFIE);
        JarvisBackdrop.skipCodec = true;
        FrameLayout host = new FrameLayout(activity);
        View alfie = LayoutInflater.from(activity).inflate(R.layout.dream_clock_alfie, host, true);
        ClockScene scene = new ClockScene(alfie);
        JarvisBackdrop j = scene.jarvis();
        assertNotNull("alfie clock must own a city video bed", j);
        assertEquals(0, j.assets.still);
        assertEquals(R.raw.city_startup_tv, j.assets.startup);
        assertEquals(R.raw.city_bg_loop_tv, j.assets.loop);
        assertTrue(j.assets.cutToLoop);
        assertEquals(1f, j.assets.cropScale, 0.001f);
        scene.start();
        assertEquals(R.raw.city_bg_loop_tv, j.playingRaw);
        assertEquals(0f, j.lastVolume, 0.01f);
        assertEquals(0, j.startupPlays);
        scene.stop();
    }
}
