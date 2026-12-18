package com.gathin.tvhome;

import android.net.NetworkCapabilities;

/**
 * Control Center Wi-Fi line: the SSID when the system gives one, otherwise
 * "Connected" while the active network is Wi-Fi (Android hides the name without
 * location). JVM-safe so tests never need a radio.
 */
final class WifiStatus {

    private WifiStatus() {
    }

    /** True when the active network is Wi-Fi. */
    static boolean onWifi(NetworkCapabilities caps) {
        return caps != null && caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI);
    }

    /**
     * Printable SSID, or null when missing / {@code <unknown ssid>} / empty / {@code 0x}.
     */
    static String namedSsid(String raw) {
        if (raw == null) return null;
        String ssid = raw.replace("\"", "").trim();
        if (ssid.isEmpty() || ssid.equals("0x")) return null;
        String lower = ssid.toLowerCase();
        if (lower.contains("unknown")) return null;
        return ssid;
    }

    /**
     * Caption under the Wi-Fi tile once the radio is on and Ethernet is not in use.
     * {@code connected} / {@code notConnected} are the string resources' values.
     */
    static String caption(boolean transportWifi, String rawSsid, String connected, String notConnected) {
        String ssid = namedSsid(rawSsid);
        if (ssid != null) return ssid;
        if (transportWifi) return connected;
        return notConnected;
    }
}
