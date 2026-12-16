package com.gathin.tvhome;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.view.KeyEvent;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowPackageManager;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

/**
 * Alfie skips the PRISM / tvlauncher right-side Inputs bar and takes the in-app
 * picker. Fan keeps the current chain, including that panel when it resolves.
 */
@RunWith(org.robolectric.RobolectricTestRunner.class)
@Config(sdk = 30)
public class InputsLaunchProfileTest {

    @Before
    public void setUp() {
        Activity seed = Robolectric.buildActivity(Activity.class).create().get();
        GlassProfile.set(seed, GlassProfile.DEFAULT);
        JarvisBackdrop.skipCodec = true;
        installPanel(seed.getPackageManager());
    }

    @After
    public void tearDown() {
        Activity seed = Robolectric.buildActivity(Activity.class).create().get();
        GlassProfile.set(seed, GlassProfile.DEFAULT);
        JarvisBackdrop.skipCodec = false;
        InputsLaunch.lastFired = "";
        InputsLaunch.lastLog = "";
    }

    @Test
    public void fanOpenStillTakesViewInputsPanel() {
        Intent i = new Intent().putExtra(GlassProfile.EXTRA, GlassProfile.FAN);
        ActivityController<MainActivity> c = Robolectric.buildActivity(MainActivity.class, i);
        MainActivity a = c.create().start().resume().get();
        InputsLaunch.lastFired = "";
        InputsLaunch.lastLog = "";
        assertTrue(InputsLaunch.open(a));
        assertTrue("fan must still take VIEW_INPUTS / panel, got " + InputsLaunch.lastFired,
                InputsLaunch.lastFired.contains(InputsLaunch.VIEW_INPUTS)
                        || InputsLaunch.lastFired.contains(InputsLaunch.TVLAUNCHER_PANEL));
        assertFalse(InputsLaunch.lastFired.contains(InputsLaunch.PICKER));
        assertEquals("", InputsLaunch.lastLog);
        assertFalse(InputsLaunch.TAG.equals(InputsLaunch.ALFIE_TAG));
        c.destroy();
    }

    @Test
    public void alfieOpenSkipsSidebarAndTakesPicker() {
        Intent i = new Intent().putExtra(GlassProfile.EXTRA, GlassProfile.ALFIE);
        ActivityController<MainActivity> c = Robolectric.buildActivity(MainActivity.class, i);
        MainActivity a = c.create().start().resume().get();
        InputsLaunch.lastFired = "";
        InputsLaunch.lastLog = "";
        assertTrue(InputsLaunch.open(a));
        assertTrue("alfie must skip the side bar and take the picker, got " + InputsLaunch.lastFired,
                InputsLaunch.lastFired.contains(InputsLaunch.PICKER));
        assertTrue(InputsLaunch.lastLog, InputsLaunch.lastLog.contains("skip sidebar"));
        assertTrue(InputsLaunch.lastLog, InputsLaunch.lastLog.contains("chosen"));
        assertTrue(InputsLaunch.lastLog, InputsLaunch.lastLog.contains(InputsLaunch.PICKER));
        assertEquals("GlassInputs", InputsLaunch.ALFIE_TAG);
        c.destroy();
    }

    @Test
    public void keycodeTvInputIsNotInTheLaunchChain() {
        for (InputsLaunch.Spec spec : InputsLaunch.specs()) {
            assertFalse(String.valueOf(spec.action),
                    String.valueOf(spec.action).contains("TV_INPUT"));
            assertFalse(String.valueOf(spec.cls),
                    String.valueOf(spec.cls).contains("TV_INPUT"));
        }
        assertEquals(KeyEvent.KEYCODE_TV_INPUT, 178);
    }

    private static void installPanel(PackageManager pm) {
        ShadowPackageManager spm = shadowOf(pm);
        ResolveInfo ri = new ResolveInfo();
        ri.activityInfo = new ActivityInfo();
        ri.activityInfo.packageName = InputsLaunch.TVLAUNCHER;
        ri.activityInfo.name = InputsLaunch.TVLAUNCHER_PANEL;
        ri.activityInfo.exported = true;
        Intent view = new Intent(InputsLaunch.VIEW_INPUTS);
        spm.addResolveInfoForIntent(view, ri);
        Intent pkg = new Intent(InputsLaunch.VIEW_INPUTS);
        pkg.setPackage(InputsLaunch.TVLAUNCHER);
        spm.addResolveInfoForIntent(pkg, ri);
        Intent main = new Intent(InputsLaunch.MAIN);
        main.setClassName(InputsLaunch.TVLAUNCHER, InputsLaunch.TVLAUNCHER_PANEL);
        spm.addResolveInfoForIntent(main, ri);
    }
}
