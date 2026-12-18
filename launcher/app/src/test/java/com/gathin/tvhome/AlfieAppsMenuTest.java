package com.gathin.tvhome;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.ComponentName;
import android.content.Context;
import android.content.ContextWrapper;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Looper;
import android.provider.Settings;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.LooperMode;
import org.robolectric.shadows.ShadowPackageManager;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

/**
 * All Apps: Back dismisses the options overlay; a LEANBACK_LAUNCHER-only package must
 * launch from click and from menu Open; Uninstall is ACTION_DELETE with NEW_TASK.
 */
@RunWith(org.robolectric.RobolectricTestRunner.class)
@Config(sdk = 30)
@LooperMode(LooperMode.Mode.PAUSED)
public class AlfieAppsMenuTest {

    static final String TV_ONLY = "tv.only.leanback";

    @Before
    public void setUp() {
        Activity seed = Robolectric.buildActivity(Activity.class).create().get();
        GlassProfile.set(seed, GlassProfile.FAN);
        JarvisBackdrop.skipCodec = true;
        FanHome.resetLaunchPulse(null);
        installLeanbackOnly(TV_ONLY);
    }

    @After
    public void tearDown() {
        FanHome.resetLaunchPulse(null);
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
        assertTrue((i.getFlags() & Intent.FLAG_ACTIVITY_NEW_TASK) != 0);
        assertNull(AlfieHome.uninstallIntent(AlfieHome.APPS_KEY));
        assertNull(AlfieHome.uninstallIntent(null));
    }

    @Test
    public void leanbackOnlyPackageLaunchIntentPrefersLeanback() {
        Context ctx = RuntimeEnvironment.getApplication();
        Intent i = AlfieHome.launchIntent(ctx, TV_ONLY);
        assertNotNull("LEANBACK_LAUNCHER-only apps must resolve", i);
        assertEquals("leanback", AlfieHome.lastAppsVia);
        assertEquals(TV_ONLY, i.getComponent().getPackageName());
        assertTrue((i.getFlags() & Intent.FLAG_ACTIVITY_NEW_TASK) != 0);
        assertNull("must not be a phone LAUNCHER activity",
                ctx.getPackageManager().getLaunchIntentForPackage(TV_ONLY));
        assertNotNull(WatchNext.packageLaunchIntent(ctx, TV_ONLY));
    }

    @Test
    public void startPkgStartsLeanbackOnlyActivity() {
        ActivityController<AlfieAppsActivity> c = Robolectric.buildActivity(AlfieAppsActivity.class);
        AlfieAppsActivity a = c.create().start().resume().get();
        shadowOf(a).clearNextStartedActivities();
        assertTrue(AlfieHome.startPkg(a, TV_ONLY));
        Intent started = shadowOf(a).getNextStartedActivity();
        assertNotNull("startPkg must start the leanback activity", started);
        assertEquals(TV_ONLY, started.getComponent().getPackageName());
        assertEquals("leanback", AlfieHome.lastAppsVia);
        assertEquals(AlfieHome.APPS_LOG, "GlassApps");
        c.destroy();
    }

    @Test
    public void clickLaunchesAfterHomePulseLeftLaunchingTrue() {
        ActivityController<AlfieAppsActivity> c = Robolectric.buildActivity(AlfieAppsActivity.class);
        FanHome.launching = true;
        AlfieAppsActivity a = c.create().start().resume().get();
        assertFalse("All Apps onResume must clear the Home pulse guard", FanHome.launching);
        List<String> apps = Arrays.asList(TV_ONLY);
        AlfieAppsActivity.bind(a, apps, new ArrayList<>());
        ViewGroup grid = a.findViewById(R.id.alfieAppsGrid);
        View tile = ((ViewGroup) grid.getChildAt(0)).getChildAt(0);
        shadowOf(a).clearNextStartedActivities();
        tile.performClick();
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(FanHome.LAUNCH_MS + 50));
        Intent started = shadowOf(a).getNextStartedActivity();
        assertNotNull("OK/click must reach startPkg after the Home pulse", started);
        assertEquals(TV_ONLY, started.getComponent().getPackageName());
        assertEquals("leanback", AlfieHome.lastAppsVia);
        c.destroy();
    }

    @Test
    public void menuOpenStartsLeanbackActivity() {
        ActivityController<AlfieAppsActivity> c = Robolectric.buildActivity(AlfieAppsActivity.class);
        AlfieAppsActivity a = c.create().start().resume().get();
        List<String> apps = Arrays.asList(TV_ONLY);
        AlfieAppsActivity.bind(a, apps, new ArrayList<>());
        ViewGroup grid = a.findViewById(R.id.alfieAppsGrid);
        View tile = ((ViewGroup) grid.getChildAt(0)).getChildAt(0);
        View root = a.findViewById(R.id.alfieAppsRoot);
        AlfieAppsActivity.showPinMenu(grid, tile, TV_ONLY, false);
        assertTrue(AlfieHome.menuOpen(root));
        View open = menuRow(root, a.getString(R.string.library_open));
        assertNotNull(open);
        shadowOf(a).clearNextStartedActivities();
        open.performClick();
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(FanHome.LAUNCH_MS + 50));
        Intent started = shadowOf(a).getNextStartedActivity();
        assertNotNull("menu Open must start the leanback activity", started);
        assertEquals(TV_ONLY, started.getComponent().getPackageName());
        assertFalse("Open must dismiss the overlay so it does not swallow the next OK",
                AlfieHome.menuOpen(root));
        c.destroy();
    }

    @Test
    public void menuOpenOkKeyStartsLeanbackActivity() {
        ActivityController<AlfieAppsActivity> c = Robolectric.buildActivity(AlfieAppsActivity.class);
        AlfieAppsActivity a = c.create().start().resume().get();
        List<String> apps = Arrays.asList(TV_ONLY);
        AlfieAppsActivity.bind(a, apps, new ArrayList<>());
        ViewGroup grid = a.findViewById(R.id.alfieAppsGrid);
        View tile = ((ViewGroup) grid.getChildAt(0)).getChildAt(0);
        View root = a.findViewById(R.id.alfieAppsRoot);
        AlfieAppsActivity.showPinMenu(grid, tile, TV_ONLY, false);
        layoutScreen(a);
        View open = menuRow(root, a.getString(R.string.library_open));
        assertNotNull(open);
        assertTrue("Open must be focusable so the remote OK reaches it", open.requestFocus());
        shadowOf(a).clearNextStartedActivities();
        assertTrue("OK DOWN must hit the Open row key handler",
                open.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_CENTER)));
        open.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_DPAD_CENTER));
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(FanHome.LAUNCH_MS + 50));
        Intent started = shadowOf(a).getNextStartedActivity();
        assertNotNull("OK on Open must start the activity", started);
        assertEquals(TV_ONLY, started.getComponent().getPackageName());
        c.destroy();
    }

    @Test
    public void uninstallFallsBackToAppDetailsWhenDeleteMissing() {
        RecordingContext ctx = new RecordingContext(RuntimeEnvironment.getApplication(), 1);
        assertTrue(AlfieHome.uninstallPkg(ctx, TV_ONLY));
        assertEquals(2, ctx.started.size());
        assertEquals(Intent.ACTION_DELETE, ctx.started.get(0).getAction());
        assertEquals("package:" + TV_ONLY, ctx.started.get(0).getDataString());
        assertTrue((ctx.started.get(0).getFlags() & Intent.FLAG_ACTIVITY_NEW_TASK) != 0);
        assertEquals(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, ctx.started.get(1).getAction());
        assertEquals("package:" + TV_ONLY, ctx.started.get(1).getDataString());
        assertEquals("details", AlfieHome.lastAppsVia);
    }

    private static void layoutScreen(Activity a) {
        View content = a.findViewById(android.R.id.content);
        if (content == null) content = a.findViewById(R.id.alfieAppsRoot);
        content.measure(
                View.MeasureSpec.makeMeasureSpec(1920, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY));
        content.layout(0, 0, 1920, 1080);
    }

    private static View menuRow(View root, String title) {
        View panel = root.findViewWithTag(AlfieHome.MENU_TAG);
        if (!(panel instanceof ViewGroup)) return null;
        LinearLayout rows = panel.findViewById(R.id.rows);
        if (rows == null) return null;
        for (int i = 0; i < rows.getChildCount(); i++) {
            View row = rows.getChildAt(i);
            TextView tv = row.findViewById(R.id.title);
            if (tv != null && title.equals(String.valueOf(tv.getText()))) return row;
        }
        return null;
    }

    private static void installLeanbackOnly(String pkg) {
        ShadowPackageManager spm = shadowOf(RuntimeEnvironment.getApplication().getPackageManager());
        ComponentName cn = new ComponentName(pkg, pkg + ".TvActivity");
        spm.addActivityIfNotPresent(cn);
        IntentFilter filter = new IntentFilter(Intent.ACTION_MAIN);
        filter.addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER);
        spm.addIntentFilterForActivity(cn, filter);
    }

    private static final class RecordingContext extends ContextWrapper {
        final List<Intent> started = new ArrayList<>();
        final int failFirst;

        RecordingContext(Context base, int failFirst) {
            super(base);
            this.failFirst = failFirst;
        }

        @Override
        public void startActivity(Intent intent) {
            started.add(new Intent(intent));
            if (started.size() <= failFirst) {
                throw new ActivityNotFoundException("fail " + started.size());
            }
        }
    }
}
