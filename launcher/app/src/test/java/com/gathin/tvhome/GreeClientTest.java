package com.gathin.tvhome;

import org.junit.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/** Scan-reply parsing (v1 and v2 packs), /24 sweep targets, and the 16–30 °C clamp. */
public class GreeClientTest {

    @Test
    public void clampTempIsSixteenToThirty() {
        assertEquals(16, GreeClient.clampTemp(0));
        assertEquals(16, GreeClient.clampTemp(15));
        assertEquals(16, GreeClient.clampTemp(16));
        assertEquals(24, GreeClient.clampTemp(24));
        assertEquals(30, GreeClient.clampTemp(30));
        assertEquals(30, GreeClient.clampTemp(31));
        assertEquals(30, GreeClient.clampTemp(99));
    }

    @Test
    public void parseScanReplyV1ReadsNameMacIpAndEnc() {
        String pack = GreeCrypto.encryptV1(GreeCryptoTest.PLAIN, GreeCrypto.V1_KEY);
        String json = "{\"t\":\"pack\",\"i\":1,\"uid\":0,\"cid\":\"aabbccddeeff\",\"tcid\":\"\","
                + "\"pack\":\"" + pack + "\"}";
        GreeClient.Device d = GreeClient.parseScanReply(json, "192.168.4.21");
        assertNotNull(d);
        assertEquals("192.168.4.21", d.ip);
        assertEquals("aabbccddeeff", d.mac);
        assertEquals("Living", d.name);
        assertEquals("V1.45", d.ver);
        assertEquals(1, d.enc);
        assertEquals("v1", GreeClient.encLabel(d.enc));
    }

    @Test
    public void parseScanReplyV2ReadsTagAndEnc() {
        GreeCrypto.Pack p = GreeCrypto.encryptV2(GreeCryptoTest.PLAIN, GreeCrypto.V2_KEY);
        assertNotNull(p);
        String json = GreeClient.envelope("aabbccddeeff", 1, "", p.pack, p.tag);
        GreeClient.Device d = GreeClient.parseScanReply(json, "192.168.4.22");
        assertNotNull(d);
        assertEquals("192.168.4.22", d.ip);
        assertEquals("aabbccddeeff", d.mac);
        assertEquals("Living", d.name);
        assertEquals(2, d.enc);
        assertEquals("v2", GreeClient.encLabel(d.enc));
    }

    @Test
    public void jsonStringSkipsPackValueOnTypeField() {
        assertEquals("pack", GreeJson.string("{\"t\":\"pack\"}", "t"));
        assertEquals("cipher", GreeJson.string("{\"t\":\"pack\",\"pack\":\"cipher\"}", "pack"));
    }

    @Test
    public void parseScanReplyRejectsGarbageWithoutCid() {
        assertNull(GreeClient.parseScanReply(null, "1.1.1.1"));
        assertNull(GreeClient.parseScanReply("{}", "1.1.1.1"));
        assertNull(GreeClient.parseScanReply("{\"pack\":\"AAAA\"}", "1.1.1.1"));
    }

    @Test
    public void undecodableReplyWithCidIsUnknown() {
        String json = "{\"t\":\"pack\",\"cid\":\"9424b8b2575b\",\"pack\":\"AAAA\"}";
        GreeClient.Device d = GreeClient.parseScanReply(json, "192.168.4.20");
        assertNotNull(d);
        assertEquals("192.168.4.20", d.ip);
        assertEquals("9424b8b2575b", d.mac);
        assertEquals("9424b8b2575b", d.cid);
        assertEquals(0, d.enc);
        assertEquals("unknown", GreeClient.encLabel(d.enc));
    }

    @Test
    public void sweepTargetsExcludesSelfNetworkAndBroadcast() {
        List<String> t = GreeClient.sweepTargets("192.168.4.161");
        assertEquals(253, t.size());
        assertFalse(t.contains("192.168.4.161"));
        assertFalse(t.contains("192.168.4.0"));
        assertFalse(t.contains("192.168.4.255"));
        assertTrue(t.contains("192.168.4.1"));
        assertTrue(t.contains("192.168.4.160"));
        assertTrue(t.contains("192.168.4.254"));
        assertTrue(GreeClient.sweepTargets(null).isEmpty());
        assertTrue(GreeClient.sweepTargets("not-an-ip").isEmpty());
    }

    @Test
    public void throwingParseDoesNotStopLaterReplies() {
        Map<String, GreeClient.Device> byMac = new LinkedHashMap<>();
        String pack = GreeCrypto.encryptV1(GreeCryptoTest.PLAIN, GreeCrypto.V1_KEY);
        String good = "{\"t\":\"pack\",\"i\":1,\"uid\":0,\"cid\":\"aabbccddeeff\",\"tcid\":\"\","
                + "\"pack\":\"" + pack + "\"}";
        GreeClient.ScanParse parse = (json, ip) -> {
            if ("boom".equals(json)) throw new IllegalStateException("boom");
            return GreeClient.parseScanReply(json, ip);
        };
        GreeClient.foldReplies(byMac,
                new String[] {"boom", good, "{\"pack\":\"AAAA\"}"},
                new String[] {"192.168.4.10", "192.168.4.160", "192.168.4.11"},
                parse);
        assertEquals(1, byMac.size());
        GreeClient.Device d = byMac.get("aabbccddeeff");
        assertNotNull(d);
        assertEquals("192.168.4.160", d.ip);
        assertEquals(1, d.enc);
    }

    @Test
    public void encLabelUnknownWhenUnset() {
        assertEquals("unknown", GreeClient.encLabel(0));
        assertEquals("unknown", GreeClient.encLabel(9));
    }
}
