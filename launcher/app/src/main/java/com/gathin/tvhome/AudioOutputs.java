package com.gathin.tvhome;

import android.content.Context;
import android.content.Intent;
import android.media.AudioDeviceInfo;
import android.media.AudioManager;
import android.media.MediaRouter;
import android.os.Build;
import android.provider.Settings;

/**
 * Control Center Sound: switch the LIVE_AUDIO route in-app when Android TV lets a
 * user app do it ({@link MediaRouter}, {@link AudioManager#setCommunicationDevice}
 * on API 31+). When it does not, open Bluetooth / Remotes &amp; Accessories or the
 * TV's main Settings — never {@link Settings#ACTION_SOUND_SETTINGS}, which on
 * PRISM+ is Surround Sound and on a phone-settings stub shows
 * "not available on this system".
 */
final class AudioOutputs {
    private AudioOutputs() {}

    /** Bluetooth / accessories when that page is real; otherwise TV Settings. */
    static Intent fallback(Context context) {
        return SystemSettings.outputFallback(context);
    }

    /** Test seam: Bluetooth settings when {@code bluetoothUsable}, else ACTION_SETTINGS. */
    static Intent pickFallback(boolean bluetoothUsable, Context context) {
        return SystemSettings.pickOutputFallback(bluetoothUsable, context);
    }

    /**
     * After a tap: stay on the list when the route switched (or the helper did);
     * otherwise open the fallback. Never ACTION_SOUND_SETTINGS.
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
     * Best-effort LIVE_AUDIO default route, then API 31 communication device.
     * {@link MediaRouter#selectRoute} does not report whether the TV actually
     * left Bluetooth, so only a communication-device change counts as switched.
     */
    static boolean switchToSpeakers(Context ctx) {
        selectDefaultRoute(ctx);
        return setCommunication(ctx, true, null, null);
    }

    static boolean switchToBluetooth(Context ctx, String address, String name) {
        return selectNamedRoute(ctx, address, name)
                || setCommunication(ctx, false, address, name);
    }

    static boolean selectDefaultRoute(Context ctx) {
        MediaRouter router = router(ctx);
        if (router == null) return false;
        try {
            MediaRouter.RouteInfo def = router.getDefaultRoute();
            if (def == null) return false;
            router.selectRoute(MediaRouter.ROUTE_TYPE_LIVE_AUDIO, def);
            return true;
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
                CharSequence rn = r.getName(ctx);
                if (!routeMatches(rn, name, address)) continue;
                router.selectRoute(MediaRouter.ROUTE_TYPE_LIVE_AUDIO, r);
                return true;
            }
        } catch (RuntimeException e) {
            return false;
        }
        return false;
    }

    private static MediaRouter router(Context ctx) {
        if (ctx == null) return null;
        try {
            return (MediaRouter) ctx.getSystemService(Context.MEDIA_ROUTER_SERVICE);
        } catch (RuntimeException e) {
            return null;
        }
    }

    /** Voice-comm device on API 31+; ignored where the TV has no matching output. */
    static boolean setCommunication(Context ctx, boolean speakers, String address, String name) {
        if (ctx == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return false;
        AudioManager am;
        try {
            am = (AudioManager) ctx.getSystemService(Context.AUDIO_SERVICE);
        } catch (RuntimeException e) {
            return false;
        }
        if (am == null) return false;
        AudioDeviceInfo pick = matchDevice(am, speakers, address, name);
        if (pick == null) return false;
        try {
            return am.setCommunicationDevice(pick);
        } catch (RuntimeException e) {
            return false;
        }
    }

    static AudioDeviceInfo matchDevice(AudioManager am, boolean speakers,
            String address, String name) {
        if (am == null) return null;
        AudioDeviceInfo[] outs;
        try {
            outs = am.getDevices(AudioManager.GET_DEVICES_OUTPUTS);
        } catch (RuntimeException e) {
            return null;
        }
        if (outs == null) return null;
        for (AudioDeviceInfo d : outs) {
            if (d == null) continue;
            int t = d.getType();
            if (speakers) {
                if (t == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER
                        || t == AudioDeviceInfo.TYPE_HDMI
                        || t == AudioDeviceInfo.TYPE_HDMI_ARC) {
                    return d;
                }
                continue;
            }
            if (t != AudioDeviceInfo.TYPE_BLUETOOTH_A2DP
                    && t != AudioDeviceInfo.TYPE_HEARING_AID) {
                continue;
            }
            String addr = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P ? d.getAddress() : "";
            CharSequence product = d.getProductName();
            String productName = product == null ? "" : product.toString().trim();
            if (address != null && address.equalsIgnoreCase(addr)) return d;
            if (name != null && name.equalsIgnoreCase(productName)) return d;
        }
        return null;
    }
}
