package com.gathin.tvhome;

import android.app.Activity;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.util.Log;
import android.widget.Toast;

import java.util.Arrays;
import java.util.List;

/**
 * Shared Inputs action (fan rail, default/alfie pill, Input key helper, remote {@code inputs}).
 *
 * Root cause of the old no-op: {@link InputKeyService} started {@code VIEW_INPUTS} and swallowed
 * {@code ActivityNotFoundException}. On Google TV, launcherx does not ship tvlauncher's
 * {@code InputsPanelActivity}, and {@code handle_view_inputs} is false, so nothing answers the
 * action. The on-screen pill called {@code showInputs()} even when {@code btnInputs} was GONE
 * (fan HUD), so the popup had no attached anchor.
 *
 * Chain: system {@code VIEW_INPUTS} (skip Glass and CTS/framework stubs), then the known
 * launcherx / tvlauncher / TV Settings components, then the in-app {@link TvInputManager}
 * picker ({@link MainActivity#showInputs()}). {@code KEYCODE_TV_INPUT} is not injected:
 * a normal app lacks {@code INJECT_EVENTS}, and InputKeyService already maps that key to this
 * same chain. Logs the spec that fired.
 */
final class InputsLaunch {

    static final String TAG = "InputsLaunch";
    static final String VIEW_INPUTS = MainActivity.ACTION_VIEW_INPUTS;
    static final String MAIN = Intent.ACTION_MAIN;
    static final String PICKER = "in-app:picker";
    static final String OWN = "com.gathin.tvhome";
    static final String LAUNCHERX = "com.google.android.apps.tv.launcherx";
    static final String TVLAUNCHER = "com.google.android.tvlauncher";
    static final String TV_SETTINGS = "com.android.tv.settings";
    /** Measured: AOSP tvlauncher handler for VIEW_INPUTS (Android TV, Alfie .27). */
    static final String TVLAUNCHER_PANEL = "com.google.android.tvlauncher.inputs.InputsPanelActivity";
    static final String TVLAUNCHER_INPUTS = "com.google.android.tvlauncher.inputs.InputsActivity";
    /** Inferred: Google TV launcherx may expose an inputs activity; skipped if it does not resolve. */
    static final String LAUNCHERX_INPUTS = "com.google.android.apps.tv.launcherx.inputs.InputsActivity";
    static final String LAUNCHERX_INPUT_SELECTION =
            "com.google.android.apps.tv.launcherx.inputs.InputSelectionActivity";
    static final String TV_SETTINGS_SYSTEM_INPUTS =
            "com.android.tv.settings.device.displaysound.SystemInputsActivity";
    static final String TV_SETTINGS_INPUTS = "com.android.tv.settings.device.inputs.InputsActivity";

    static String lastFired = "";

    static final class Spec {
        final String action;
        final String pkg;
        final String cls;

        Spec(String action, String pkg) {
            this(action, pkg, null);
        }

        Spec(String action, String pkg, String cls) {
            this.action = action;
            this.pkg = pkg;
            this.cls = cls;
        }

        boolean isPicker() {
            return PICKER.equals(action);
        }
    }

    interface Resolver {
        boolean canStart(Spec spec);
    }

    interface Starter {
        void start(Spec spec) throws Exception;
    }

    private InputsLaunch() {
    }

    static List<Spec> specs() {
        return Arrays.asList(
                new Spec(VIEW_INPUTS, null),
                new Spec(VIEW_INPUTS, LAUNCHERX),
                new Spec(VIEW_INPUTS, TVLAUNCHER),
                new Spec(MAIN, TVLAUNCHER, TVLAUNCHER_PANEL),
                new Spec(MAIN, TVLAUNCHER, TVLAUNCHER_INPUTS),
                new Spec(MAIN, LAUNCHERX, LAUNCHERX_INPUTS),
                new Spec(MAIN, LAUNCHERX, LAUNCHERX_INPUT_SELECTION),
                new Spec(MAIN, TV_SETTINGS, TV_SETTINGS_SYSTEM_INPUTS),
                new Spec(MAIN, TV_SETTINGS, TV_SETTINGS_INPUTS),
                new Spec(PICKER, null));
    }

    static Spec first(List<Spec> candidates, Resolver resolver) {
        if (candidates == null) return null;
        for (Spec spec : candidates) {
            try {
                if (resolver.canStart(spec)) return spec;
            } catch (RuntimeException ignored) {
            }
        }
        return null;
    }

    static boolean start(List<Spec> candidates, Resolver resolver, Starter starter) {
        if (candidates == null) return false;
        for (Spec spec : candidates) {
            try {
                if (!resolver.canStart(spec)) continue;
                starter.start(spec);
                logFired(spec);
                return true;
            } catch (Exception ignored) {
            }
        }
        return false;
    }

    static boolean ours(String pkg) {
        return pkg != null && pkg.equals(OWN);
    }

    static boolean stub(String pkg, String className) {
        if (pkg != null) {
            String p = pkg.toLowerCase();
            if (p.contains("frameworkpackagestubs") || p.contains("partnersupport")) return true;
        }
        return className != null && (className.contains("CTSDummy")
                || className.contains("DummyActivity")
                || className.contains("InputStub"));
    }

    /** False for Glass, CTS/framework stubs, or a missing class. */
    static boolean usableResolved(String pkg, String className) {
        if (ours(pkg) || stub(pkg, className)) return false;
        return SystemSettings.usableHandler(pkg, className);
    }

    static Intent intent(Spec spec) {
        if (spec == null || spec.isPicker()) return null;
        Intent i = new Intent(spec.action);
        if (spec.cls != null && spec.pkg != null) {
            i.setComponent(new ComponentName(spec.pkg, spec.cls));
        } else if (spec.pkg != null) {
            i.setPackage(spec.pkg);
        }
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        return i;
    }

    static Intent pickerIntent(Context ctx) {
        return new Intent(ctx, MainActivity.class)
                .setAction(VIEW_INPUTS)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
    }

    static boolean resolvable(PackageManager pm, Spec spec) {
        if (spec != null && spec.isPicker()) return true;
        if (pm == null || spec == null) return false;
        try {
            Intent i = intent(spec);
            if (i == null) return false;
            ResolveInfo ri = pm.resolveActivity(i, PackageManager.MATCH_DEFAULT_ONLY);
            if (ri == null || ri.activityInfo == null) {
                ri = pm.resolveActivity(i, 0);
            }
            if (ri == null || ri.activityInfo == null) return false;
            return usableResolved(ri.activityInfo.packageName, ri.activityInfo.name);
        } catch (RuntimeException e) {
            return false;
        }
    }

    static void logFired(Spec spec) {
        lastFired = spec == null ? ""
                : spec.action + "|" + n(spec.pkg) + "|" + n(spec.cls);
        try {
            Log.i(TAG, lastFired);
        } catch (RuntimeException ignored) {
        }
    }

    /**
     * First resolvable system panel, else the in-app HDMI picker. Toast only if every
     * candidate threw. Works from an Activity or from {@link InputKeyService}.
     */
    static boolean open(Context ctx) {
        if (ctx == null) return false;
        lastFired = "";
        PackageManager pm = ctx.getPackageManager();
        boolean started = start(specs(),
                spec -> spec.isPicker() || resolvable(pm, spec),
                spec -> fire(ctx, spec));
        if (!started) {
            try {
                Toast.makeText(ctx, R.string.not_available, Toast.LENGTH_SHORT).show();
            } catch (RuntimeException ignored) {
            }
        }
        return started;
    }

    static void fire(Context ctx, Spec spec) throws Exception {
        if (spec.isPicker()) {
            startPicker(ctx);
            return;
        }
        ctx.startActivity(intent(spec));
    }

    static void startPicker(Context ctx) {
        if (ctx instanceof MainActivity) {
            ((MainActivity) ctx).showInputs();
            return;
        }
        ctx.startActivity(pickerIntent(ctx));
    }

    private static String n(String s) {
        return s == null ? "" : s;
    }
}
