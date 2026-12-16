package com.gathin.tvhome;

import android.app.Activity;
import android.content.Intent;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;

import java.util.Arrays;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/** All Apps options overlay must dismiss on Back; OK launches; Uninstall is ACTION_DELETE. */
@RunWith(org.robolectric.RobolectricTestRunner.class)
@Config(sdk = 30)
public class AlfieAppsMenuTest {

    @Before
    public void setUp() {
        Activity seed = Robolectric.buildActivity(Activity.class).create().get();
        GlassProfile.set(seed, GlassProfile.ALFIE);
        JarvisBackdrop.skipCodec = true;
    }

    @After
    public void tearDown() {
        Activity seed = Robolectric.buildActivity(Activity.class).create().get();
        GlassProfile.set(seed, GlassProfile.DEFAULT);
        JarvisBackdrop.skipCodec = false;
    }

    @Test
    public void backDismissesOptionsAndDoesNotLeaveAGhost() {
        ActivityController<AlfieAppsActivity> c = Robolectric.buildActivity(AlfieAppsActivity.class);
        AlfieAppsActivity a = c.create().get();
        List<String> apps = Arrays.asList("com.netflix.ninja", "com.google.android.youtube.tv");
        List<String> pins = Arrays.asList("com.netflix.ninja", AlfieHome.APPS_KEY);
        AlfieAppsActivity.bind(a, apps, pins);
        ViewGroup grid = a.findViewById(R.id.alfieAppsGrid);
        assertNotNull(grid);
        ViewGroup row = (ViewGroup) grid.getChildAt(0);
        View tile = row.getChildAt(0);
        View root = a.findViewById(R.id.alfieAppsRoot);
        assertFalse(AlfieHome.menuOpen(root));
        AlfieAppsActivity.showPinMenu(grid, tile, "com.netflix.ninja", true);
        assertTrue(AlfieHome.menuOpen(root));
        assertTrue(AlfieHome.onMenuKey(new KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_BACK)));
        assertFalse("options must be gone after Back", AlfieHome.menuOpen(root));
        assertFalse("a second Back must not be swallowed as a ghost overlay",
                AlfieHome.onMenuKey(new KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_BACK)));
        c.destroy();
    }

    @Test
    public void uninstallIntentUsesActionDeletePackageUri() {
        Intent i = AlfieHome.uninstallIntent("com.netflix.ninja");
        assertNotNull(i);
        assertEquals(Intent.ACTION_DELETE, i.getAction());
        assertEquals("package:com.netflix.ninja", i.getDataString());
        assertNull(AlfieHome.uninstallIntent(AlfieHome.APPS_KEY));
        assertNull(AlfieHome.uninstallIntent(null));
    }
}
