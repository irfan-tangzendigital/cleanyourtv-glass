package com.gathin.tvhome;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

/** Shared Inputs: VIEW_INPUTS (skip Glass/stubs), launcher panels, then in-app TvInputManager picker. */
public class InputsLaunchTest {

    @Test
    public void fallbackOrderIsViewInputsThenPanelsThenInAppPicker() {
        List<String> got = new ArrayList<>();
        for (InputsLaunch.Spec spec : InputsLaunch.specs()) {
            got.add(spec.action + "|" + n(spec.pkg) + "|" + n(spec.cls));
        }
        assertEquals(Arrays.asList(
                InputsLaunch.VIEW_INPUTS + "||",
                InputsLaunch.VIEW_INPUTS + "|" + InputsLaunch.LAUNCHERX + "|",
                InputsLaunch.VIEW_INPUTS + "|" + InputsLaunch.TVLAUNCHER + "|",
                InputsLaunch.MAIN + "|" + InputsLaunch.TVLAUNCHER + "|" + InputsLaunch.TVLAUNCHER_PANEL,
                InputsLaunch.MAIN + "|" + InputsLaunch.TVLAUNCHER + "|" + InputsLaunch.TVLAUNCHER_INPUTS,
                InputsLaunch.MAIN + "|" + InputsLaunch.LAUNCHERX + "|" + InputsLaunch.LAUNCHERX_INPUTS,
                InputsLaunch.MAIN + "|" + InputsLaunch.LAUNCHERX + "|"
                        + InputsLaunch.LAUNCHERX_INPUT_SELECTION,
                InputsLaunch.MAIN + "|" + InputsLaunch.TV_SETTINGS + "|"
                        + InputsLaunch.TV_SETTINGS_SYSTEM_INPUTS,
                InputsLaunch.MAIN + "|" + InputsLaunch.TV_SETTINGS + "|"
                        + InputsLaunch.TV_SETTINGS_INPUTS,
                InputsLaunch.PICKER + "||"), got);
        List<InputsLaunch.Spec> specs = InputsLaunch.specs();
        assertTrue(specs.get(specs.size() - 1).isPicker());
    }

    @Test
    public void skipsGlassHandlerThenTakesTvlauncherPanel() {
        List<InputsLaunch.Spec> candidates = InputsLaunch.specs();
        InputsLaunch.Spec found = InputsLaunch.first(candidates, spec -> {
            if (spec.pkg == null && InputsLaunch.VIEW_INPUTS.equals(spec.action)) {
                return InputsLaunch.usableResolved(InputsLaunch.OWN,
                        InputsLaunch.OWN + ".InputsRequestActivity");
            }
            return InputsLaunch.TVLAUNCHER_PANEL.equals(spec.cls);
        });
        assertEquals(InputsLaunch.TVLAUNCHER, found.pkg);
        assertEquals(InputsLaunch.TVLAUNCHER_PANEL, found.cls);
        assertSame(candidates.get(3), found);
    }

    @Test
    public void inAppPickerIsLastWhenEverySystemPanelFails() {
        List<InputsLaunch.Spec> candidates = InputsLaunch.specs();
        final InputsLaunch.Spec[] started = {null};
        InputsLaunch.lastFired = "";
        assertTrue(InputsLaunch.start(candidates,
                InputsLaunch.Spec::isPicker,
                spec -> started[0] = spec));
        assertTrue(started[0].isPicker());
        assertEquals(InputsLaunch.PICKER + "||", InputsLaunch.lastFired);
        assertSame(candidates.get(candidates.size() - 1), started[0]);
    }

    @Test
    public void toastOnlyWhenEveryIntentFailsIncludingPicker() {
        List<InputsLaunch.Spec> candidates = InputsLaunch.specs();
        assertNull(InputsLaunch.first(candidates, spec -> false));
        assertFalse(InputsLaunch.start(candidates, spec -> false, spec -> {
            throw new AssertionError("must not start");
        }));
    }

    @Test
    public void oursAndStubsAreNotUsable() {
        assertTrue(InputsLaunch.ours(InputsLaunch.OWN));
        assertFalse(InputsLaunch.ours(InputsLaunch.LAUNCHERX));
        assertFalse(InputsLaunch.usableResolved(InputsLaunch.OWN,
                InputsLaunch.OWN + ".InputsRequestActivity"));
        assertFalse(InputsLaunch.usableResolved(InputsLaunch.OWN,
                InputsLaunch.OWN + ".MainActivity"));
        assertFalse(InputsLaunch.usableResolved("com.google.android.tv.frameworkpackagestubs",
                "com.google.android.tv.frameworkpackagestubs.InputStub"));
        assertFalse(InputsLaunch.usableResolved("android", "com.android.internal.app.DummyActivity"));
        assertTrue(InputsLaunch.usableResolved(InputsLaunch.TVLAUNCHER,
                InputsLaunch.TVLAUNCHER_PANEL));
        assertTrue(InputsLaunch.usableResolved(InputsLaunch.LAUNCHERX,
                InputsLaunch.LAUNCHERX_INPUTS));
    }

    @Test
    public void sidebarIsTvlauncherInputsPanel() {
        assertTrue(InputsLaunch.sidebar(InputsLaunch.TVLAUNCHER, InputsLaunch.TVLAUNCHER_PANEL));
        assertTrue(InputsLaunch.sidebar(InputsLaunch.TVLAUNCHER,
                "com.google.android.tvlauncher.inputs.InputsPanelActivity"));
        assertFalse(InputsLaunch.sidebar(InputsLaunch.TVLAUNCHER, InputsLaunch.TVLAUNCHER_INPUTS));
        assertFalse(InputsLaunch.sidebar(InputsLaunch.TV_SETTINGS,
                InputsLaunch.TV_SETTINGS_SYSTEM_INPUTS));
        assertFalse(InputsLaunch.sidebar(null, null));
    }

    @Test
    public void alfieResolverSkipsSidebarThenTakesPicker() {
        InputsLaunch.Spec found = InputsLaunch.first(InputsLaunch.specs(), spec -> {
            if (spec.isPicker()) return true;
            if (InputsLaunch.TVLAUNCHER_PANEL.equals(spec.cls)) {
                return InputsLaunch.usableResolved(spec.pkg, spec.cls)
                        && !InputsLaunch.sidebar(spec.pkg, spec.cls);
            }
            if (spec.pkg == null && InputsLaunch.VIEW_INPUTS.equals(spec.action)) {
                return InputsLaunch.usableResolved(InputsLaunch.TVLAUNCHER,
                        InputsLaunch.TVLAUNCHER_PANEL)
                        && !InputsLaunch.sidebar(InputsLaunch.TVLAUNCHER,
                        InputsLaunch.TVLAUNCHER_PANEL);
            }
            return false;
        });
        assertTrue(found.isPicker());
    }

    @Test
    public void fanResolverStillTakesTvlauncherPanel() {
        List<InputsLaunch.Spec> candidates = InputsLaunch.specs();
        InputsLaunch.Spec found = InputsLaunch.first(candidates, spec -> {
            if (spec.pkg == null && InputsLaunch.VIEW_INPUTS.equals(spec.action)) {
                return InputsLaunch.usableResolved(InputsLaunch.OWN,
                        InputsLaunch.OWN + ".InputsRequestActivity");
            }
            return InputsLaunch.TVLAUNCHER_PANEL.equals(spec.cls);
        });
        assertEquals(InputsLaunch.TVLAUNCHER, found.pkg);
        assertEquals(InputsLaunch.TVLAUNCHER_PANEL, found.cls);
        assertFalse(found.isPicker());
        assertSame(candidates.get(3), found);
    }

    private static String n(String s) {
        return s == null ? "" : s;
    }
}
