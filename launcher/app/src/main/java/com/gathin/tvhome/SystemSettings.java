package com.gathin.tvhome;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.net.Uri;
import android.provider.Settings;

/** The standard settings intent, or, when nothing usable answers it, the first vendor settings entry
 *  from settings_fallback_components that is installed (Xiaomi China, TCL / FFALCON, Fire OS). */
final class SystemSettings {
    private SystemSettings() {}

    static Intent intent(Context context, String action) {
        Intent standard = new Intent(action);
        if (usable(context, standard)) return standard;
        Intent vendor = vendorIntent(context);
        return vendor != null ? vendor : standard;
    }

    /**
     * Display &amp; Sound circle. ACTION_SOUND_SETTINGS on a phone-settings stub shows
     * "not available on this system", so that handler is skipped and the TV's
     * main Settings page is opened instead. The Audio tile never uses this:
     * PRISM+ Sound is Surround Sound, not the output list.
     */
    static Intent soundIntent(Context context) {
        return pickSound(usable(context, new Intent(Settings.ACTION_SOUND_SETTINGS)), context);
    }

    /** Test seam: sound settings when {@code soundUsable}, else ACTION_SETTINGS (or vendor). */
    static Intent pickSound(boolean soundUsable, Context context) {
        if (soundUsable) return new Intent(Settings.ACTION_SOUND_SETTINGS);
        if (context == null) return new Intent(Settings.ACTION_SETTINGS);
        return intent(context, Settings.ACTION_SETTINGS);
    }

    /**
     * Output-list fallback: Bluetooth / Remotes &amp; Accessories when that page is
     * real, else the TV's main Settings. Never ACTION_SOUND_SETTINGS.
     */
    static Intent outputFallback(Context context) {
        return pickOutputFallback(
                usable(context, new Intent(Settings.ACTION_BLUETOOTH_SETTINGS)), context);
    }

    /** Test seam: Bluetooth settings when {@code bluetoothUsable}, else ACTION_SETTINGS. */
    static Intent pickOutputFallback(boolean bluetoothUsable, Context context) {
        if (bluetoothUsable) return new Intent(Settings.ACTION_BLUETOOTH_SETTINGS);
        if (context == null) return new Intent(Settings.ACTION_SETTINGS);
        return intent(context, Settings.ACTION_SETTINGS);
    }

    static boolean usable(Context context, Intent target) {
        if (context == null || target == null) return false;
        ResolveInfo resolved = context.getPackageManager()
                .resolveActivity(target, PackageManager.MATCH_DEFAULT_ONLY);
        return usableHandler(resolved);
    }

    static boolean usableHandler(ResolveInfo resolved) {
        if (resolved == null || resolved.activityInfo == null) return false;
        return usableHandler(resolved.activityInfo.packageName, resolved.activityInfo.name);
    }

    /**
     * Fire OS CTS stubs, phone Sound / Bluetooth pages, and Surround Sound are not
     * usable. Those activities show "not available on this system" or the wrong page.
     */
    static boolean usableHandler(String pkg, String className) {
        if (className == null || className.isEmpty()) return false;
        if (className.contains("CTSDummy") || className.contains("DummyActivity")) return false;
        String lower = className.toLowerCase();
        if (lower.contains("surround") || lower.contains("advancedsound")) return false;
        if ("com.android.settings".equals(pkg)
                && (className.contains("SoundSettings") || className.contains("$Sound")
                || className.contains("BluetoothSettings"))) {
            return false;
        }
        return true;
    }

    /** The first vendor settings entry from settings_fallback_components that is installed, or null
     *  when none is. China-market firmware keeps pages the AOSP TV settings has no row for -
     *  Xiaomi's Account & Security, where the ADB switch lives - in the vendor's own settings app;
     *  MainActivity's Settings menu offers it as "Native settings" while one is installed. */
    static Intent vendorIntent(Context context) {
        PackageManager pm = context.getPackageManager();
        for (String value : context.getResources().getStringArray(R.array.settings_fallback_components)) {
            ComponentName component = ComponentName.unflattenFromString(value);
            if (component == null) continue;
            // Explicit resolveActivity() always succeeds, so check the package exists instead.
            try {
                pm.getPackageInfo(component.getPackageName(), 0);
            } catch (PackageManager.NameNotFoundException e) {
                continue;
            }
            return new Intent().setComponent(component);
        }
        return null;
    }

    /** The TV's App info page for pkg, or null where the firmware has none (CVTE's settings app, #1202). */
    static Intent appInfo(Context context, String pkg) {
        Intent info = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + pkg));
        return context.getPackageManager().resolveActivity(info, PackageManager.MATCH_DEFAULT_ONLY) != null ? info : null;
    }
}
