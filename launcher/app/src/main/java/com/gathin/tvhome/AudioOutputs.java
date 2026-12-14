package com.gathin.tvhome;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.media.AudioDeviceInfo;
import android.media.AudioManager;
import android.media.MediaRouter;
import android.provider.Settings;
import android.util.Log;

/**
 * Control Center Sound. A non-system app cannot hold {@code MODIFY_AUDIO_ROUTING}
 * or {@code BLUETOOTH_PRIVILEGED}, so it cannot switch TV media ({@code USAGE_MEDIA})
 * to speakers / HDMI-ARC / optical / A2DP. {@link MediaRouter#selectRoute} is void and
 * usually a no-op on Android TV. {@link AudioManager#setCommunicationDevice} only
 * routes voice calls, never media. The radio helper is the only in-app A2DP switch
 * (hidden {@code BluetoothA2dp.connect}, target SDK 28). Otherwise open a real TV
 * settings page — never {@link Settings#ACTION_SOUND_SETTINGS} (PRISM+ Surround Sound)
 * and never a phone stub that shows "not available on this system".
 */
final class AudioOutputs {
    static final String TAG = "GlassAudio";
    /** Last GlassAudio line, for tests. */
    static String lastLog = "";

    static final String MEDIA_OUTPUT_DIALOG =
            "com.android.systemui.action.LAUNCH_MEDIA_OUTPUT_DIALOG";

    private AudioOutputs() {}

    static void log(String line) {
        lastLog = line == null ? "" : line;
        Log.i(TAG, lastLog);
    }

    static String describe(Intent intent) {
        if (intent == null) return "none";
        ComponentName cn = intent.getComponent();
        if (cn != null) return cn.flattenToShortString();
        String action = intent.getAction();
        return action == null ? "intent" : action;
    }

    /**
     * {@link AudioManager#setCommunicationDevice} never switches TV media playback.
     * Always false: do not treat a voice-call route change as success.
     */
    static boolean communicationDeviceSwitchesMedia() {
        return false;
    }

    /** A void {@link MediaRouter#selectRoute} is not a verified media-output switch. */
    static boolean voidSelectRouteIsSwitch() {
        return false;
    }

    /**
     * True only when the Bluetooth A2DP output presence actually moved the right way.
     * A MediaRouter selected-route name change with no A2DP change is a no-op.
     */
    static boolean verifiedOutputChange(boolean wantSpeakers, boolean btBefore, boolean btAfter) {
        if (wantSpeakers) return btBefore && !btAfter;
        return !btBefore && btAfter;
    }

    /**
     * After a tap: stay on the list only when the helper (or a verified A2DP change)
     * actually switched. A no-op MediaRouter select falls through to settings.
     */
    static Intent afterSelect(boolean switched, boolean helperOk, Intent fallback) {
        if (switched || helperOk) return null;
        return fallback;
    }

    static boolean routeMatches(CharSequence routeName, String deviceName, String address) {
        if (routeName == null) return false;
        String n = routeName.toString().trim();
        if (n.isEmpty()) return false;
        if (deviceName != null && n.equalsIgnoreCase(deviceName.trim())) return true;
        return address != null && n.equalsIgnoreCase(address);
    }

    /**
     * HDMI / ARC / eARC sink. {@link AudioDeviceInfo#TYPE_HDMI_EARC} is 29 (API 31);
     * the numeric value is used so SDK 26 still compiles.
     */
    static boolean isHdmiSink(int type) {
        return type == AudioDeviceInfo.TYPE_HDMI
                || type == AudioDeviceInfo.TYPE_HDMI_ARC
                || type == 29;
    }

    /**
     * True when {@link AudioManager#GET_DEVICES_OUTPUTS} already lists an HDMI
     * sink the MediaPlayer can use. Inferred at boot: ARC often attaches a few
     * seconds after Glass's process starts.
     */
    static boolean hasHdmiOutput(AudioManager am) {
        if (am == null) return false;
        try {
            AudioDeviceInfo[] outs = am.getDevices(AudioManager.GET_DEVICES_OUTPUTS);
            if (outs == null) return false;
            for (AudioDeviceInfo d : outs) {
                if (d != null && isHdmiSink(d.getType())) return true;
            }
        } catch (RuntimeException ignored) {
        }
        return false;
    }

    static String describeOutputs(AudioManager am) {
        if (am == null) return "none";
        StringBuilder sb = new StringBuilder();
        try {
            AudioDeviceInfo[] outs = am.getDevices(AudioManager.GET_DEVICES_OUTPUTS);
            if (outs == null || outs.length == 0) return "empty";
            for (AudioDeviceInfo d : outs) {
                if (d == null) continue;
                if (sb.length() > 0) sb.append(',');
                sb.append(d.getType());
            }
        } catch (RuntimeException e) {
            return "error";
        }
        return sb.length() == 0 ? "empty" : sb.toString();
    }

    static boolean hasBluetoothA2dp(Context ctx) {
        if (ctx == null) return false;
        AudioManager am;
        try {
            am = (AudioManager) ctx.getSystemService(Context.AUDIO_SERVICE);
        } catch (RuntimeException e) {
            return false;
        }
        if (am == null) return false;
        try {
            AudioDeviceInfo[] outs = am.getDevices(AudioManager.GET_DEVICES_OUTPUTS);
            if (outs == null) return false;
            for (AudioDeviceInfo d : outs) {
                if (d == null) continue;
                int t = d.getType();
                if (t == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP
                        || t == AudioDeviceInfo.TYPE_HEARING_AID) {
                    return true;
                }
            }
        } catch (RuntimeException ignored) {
        }
        return false;
    }

    /**
     * Best-effort MediaRouter select, then verify A2DP presence actually changed.
     * Never counts {@code setCommunicationDevice}. Never counts a void no-op select.
     */
    static boolean tryVerifiedSwitch(Context ctx, boolean speakers, String address, String name) {
        if (ctx == null) return false;
        boolean btBefore = hasBluetoothA2dp(ctx);
        String routeBefore = selectedRouteName(ctx);
        if (speakers) selectDefaultRoute(ctx);
        else selectNamedRoute(ctx, address, name);
        String routeAfter = selectedRouteName(ctx);
        boolean btAfter = hasBluetoothA2dp(ctx);
        boolean ok = verifiedOutputChange(speakers, btBefore, btAfter);
        log("try switch speakers=" + speakers
                + " name=" + name
                + " addr=" + address
                + " route=" + routeBefore + "->" + routeAfter
                + " a2dp=" + btBefore + "->" + btAfter
                + " verified=" + ok);
        return ok;
    }

    static boolean selectDefaultRoute(Context ctx) {
        MediaRouter router = router(ctx);
        if (router == null) return false;
        try {
            MediaRouter.RouteInfo def = router.getDefaultRoute();
            if (def == null) return false;
            router.selectRoute(MediaRouter.ROUTE_TYPE_LIVE_AUDIO, def);
            return false;
        } catch (RuntimeException e) {
            return false;
        }
    }

    static boolean selectNamedRoute(Context ctx, String address, String name) {
        MediaRouter router = router(ctx);
        if (router == null) return false;
        try {
            int n = router.getRouteCount();
            for (int i = 0; i < n; i++) {
                MediaRouter.RouteInfo r = router.getRouteAt(i);
                if (r == null) continue;
                if ((r.getSupportedTypes() & MediaRouter.ROUTE_TYPE_LIVE_AUDIO) == 0) continue;
                if (!routeMatches(r.getName(ctx), name, address)) continue;
                router.selectRoute(MediaRouter.ROUTE_TYPE_LIVE_AUDIO, r);
                return false;
            }
        } catch (RuntimeException e) {
            return false;
        }
        return false;
    }

    static String selectedRouteName(Context ctx) {
        MediaRouter router = router(ctx);
        if (router == null) return null;
        try {
            MediaRouter.RouteInfo sel = router.getSelectedRoute(MediaRouter.ROUTE_TYPE_LIVE_AUDIO);
            if (sel == null) return null;
            CharSequence n = sel.getName(ctx);
            return n == null ? null : n.toString();
        } catch (RuntimeException e) {
            return null;
        }
    }

    private static MediaRouter router(Context ctx) {
        if (ctx == null) return null;
        try {
            return (MediaRouter) ctx.getSystemService(Context.MEDIA_ROUTER_SERVICE);
        } catch (RuntimeException e) {
            return null;
        }
    }

    /** Bluetooth / Remotes &amp; Accessories, never a phone stub or Sound settings. */
    static Intent bluetoothPicker(Context context) {
        Intent picked = firstPresent(context,
                "com.android.tv.settings/com.android.tv.settings.accessories.BluetoothConnectionsManager",
                "com.android.tv.settings/com.android.tv.settings.accessories.AccessoriesActivity");
        if (picked != null) return picked;
        Intent bt = new Intent(Settings.ACTION_BLUETOOTH_SETTINGS);
        if (SystemSettings.usable(context, bt)) {
            return SystemSettings.intent(context, Settings.ACTION_BLUETOOTH_SETTINGS);
        }
        return SystemSettings.intent(context, Settings.ACTION_SETTINGS);
    }

    /**
     * Display &amp; Sound / Audio Output / media-output dialog, never Surround Sound
     * and never {@link Settings#ACTION_SOUND_SETTINGS}.
     */
    static Intent tvAudioPicker(Context context) {
        Intent dialog = new Intent(MEDIA_OUTPUT_DIALOG);
        if (SystemSettings.usable(context, dialog)) return dialog;
        Intent picked = firstPresent(context,
                "com.android.tv.settings/com.android.tv.settings.device.displaysound.AudioOutputActivity",
                "com.android.tv.settings/com.android.tv.settings.device.displaysound.DisplaySoundActivity");
        if (picked != null) return picked;
        Intent vendor = SystemSettings.vendorIntent(context);
        if (vendor != null) return vendor;
        return SystemSettings.intent(context, Settings.ACTION_SETTINGS);
    }

    static Intent fallback(Context context) {
        return bluetoothPicker(context);
    }

    /**
     * Test seam: first candidate whose handler is a real TV page, skipping Surround
     * and phone Sound/Bluetooth stubs. Never ACTION_SOUND_SETTINGS.
     */
    static Intent firstUsable(Candidate... pages) {
        if (pages == null) return new Intent(Settings.ACTION_SETTINGS);
        for (Candidate p : pages) {
            if (p == null || p.intent == null) continue;
            if (Settings.ACTION_SOUND_SETTINGS.equals(p.intent.getAction())) continue;
            if (!SystemSettings.usableHandler(p.pkg, p.className)) continue;
            if (isSurround(p.className)) continue;
            return p.intent;
        }
        return new Intent(Settings.ACTION_SETTINGS);
    }

    static boolean isSurround(String className) {
        if (className == null || className.isEmpty()) return false;
        String n = className.toLowerCase(java.util.Locale.US);
        return n.contains("surround") || n.contains("advancedsound");
    }

    static Intent firstPresent(Context context, String... flattened) {
        if (context == null || flattened == null) return null;
        for (String value : flattened) {
            ComponentName cn = ComponentName.unflattenFromString(value);
            if (cn == null) continue;
            if (!activityPresent(context, cn)) continue;
            if (!SystemSettings.usableHandler(cn.getPackageName(), cn.getClassName())) continue;
            if (isSurround(cn.getClassName())) continue;
            return new Intent().setComponent(cn);
        }
        return null;
    }

    static boolean activityPresent(Context context, ComponentName component) {
        if (context == null || component == null) return false;
        try {
            context.getPackageManager().getActivityInfo(component, 0);
            return true;
        } catch (PackageManager.NameNotFoundException | RuntimeException e) {
            return false;
        }
    }

    /** One resolved settings page, for {@link #firstUsable}. */
    static final class Candidate {
        final Intent intent;
        final String pkg;
        final String className;

        Candidate(Intent intent, String pkg, String className) {
            this.intent = intent;
            this.pkg = pkg;
            this.className = className;
        }
    }
}
