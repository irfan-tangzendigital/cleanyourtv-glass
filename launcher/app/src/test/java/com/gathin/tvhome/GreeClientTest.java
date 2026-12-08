package com.gathin.tvhome;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;

/** Scan-reply parsing (v1 and v2 packs) and the 16–30 °C clamp. */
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
    public void parseScanReplyRejectsGarbage() {
        assertNull(GreeClient.parseScanReply(null, "1.1.1.1"));
        assertNull(GreeClient.parseScanReply("{}", "1.1.1.1"));
        assertNull(GreeClient.parseScanReply("{\"pack\":\"AAAA\"}", "1.1.1.1"));
    }

    @Test
    public void encLabelUnknownWhenUnset() {
        assertEquals("unknown", GreeClient.encLabel(0));
        assertEquals("unknown", GreeClient.encLabel(9));
    }
}
