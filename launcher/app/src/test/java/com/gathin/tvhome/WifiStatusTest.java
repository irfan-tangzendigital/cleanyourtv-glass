package com.gathin.tvhome;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;

/** Control Center Wi-Fi: unknown SSID still reads as Connected when TRANSPORT_WIFI is on. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 30)
public class WifiStatusTest {

    @Test
    public void unknownSsidOnWifiShowsConnected() {
        assertEquals("Connected", WifiStatus.caption(true, null, "Connected", "Not connected"));
        assertEquals("Connected", WifiStatus.caption(true, "", "Connected", "Not connected"));
        assertEquals("Connected",
                WifiStatus.caption(true, "<unknown ssid>", "Connected", "Not connected"));
        assertEquals("Connected",
                WifiStatus.caption(true, "\"<unknown ssid>\"", "Connected", "Not connected"));
        assertEquals("Connected", WifiStatus.caption(true, "0x", "Connected", "Not connected"));
    }

    @Test
    public void namedSsidWinsOverConnected() {
        assertEquals("HomeNet", WifiStatus.caption(true, "\"HomeNet\"", "Connected", "Not connected"));
        assertEquals("HomeNet", WifiStatus.caption(false, "HomeNet", "Connected", "Not connected"));
    }

    @Test
    public void wifiEnabledButNotOnWifiIsNotConnected() {
        assertEquals("Not connected", WifiStatus.caption(false, null, "Connected", "Not connected"));
        assertEquals("Not connected",
                WifiStatus.caption(false, "<unknown ssid>", "Connected", "Not connected"));
    }

    @Test
    public void namedSsidStripsQuotesAndUnknown() {
        assertEquals("Cafe", WifiStatus.namedSsid("\"Cafe\""));
        assertNull(WifiStatus.namedSsid(null));
        assertNull(WifiStatus.namedSsid(""));
        assertNull(WifiStatus.namedSsid("<unknown ssid>"));
        assertNull(WifiStatus.namedSsid("0x"));
        assertFalse(WifiStatus.onWifi(null));
    }
}
