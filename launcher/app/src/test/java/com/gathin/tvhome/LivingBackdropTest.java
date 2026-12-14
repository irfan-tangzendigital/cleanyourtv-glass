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

/** Living profile: cats assets, unmuted startup, hard-cut into the loop. Fan stays Jarvis. */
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
    }

    @After
    public void tearDown() {
        GlassProfile.set(activity, GlassProfile.DEFAULT);
        JarvisBackdrop.processCold = true;
        JarvisBackdrop.skipCodec = false;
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
        assertEquals(View.VISIBLE, still.getVisibility());
        j.onStart();
        assertEquals(R.raw.cats_bg_loop_tv, j.playingRaw);
        assertEquals(1f, j.lastStartupVolume, 0.01f);
        assertTrue(j.startupPlays >= 1);
        assertEquals(0f, j.lastVolume, 0.01f);
        assertTrue(j.showingStill);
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
    public void defaultProfileResolvesJarvisAssetsWithoutBuildingABed() {
        GlassProfile.set(activity, GlassProfile.DEFAULT);
        JarvisBackdrop.Assets a = JarvisBackdrop.Assets.forProfile(activity);
        assertEquals(R.raw.jarvis_startup_tv, a.startup);
        assertFalse(a.cutToLoop);
        JarvisBackdrop.Assets cats = JarvisBackdrop.Assets.cats();
        assertEquals(R.raw.cats_startup_tv, cats.startup);
        assertTrue(cats.cutToLoop);
    }
}
