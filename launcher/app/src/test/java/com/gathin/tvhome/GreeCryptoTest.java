package com.gathin.tvhome;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;

/**
 * v1 AES-ECB and v2 AES-GCM pack round-trips against vectors from the published Gree keys / IV / AAD.
 */
public class GreeCryptoTest {

    static final String PLAIN =
            "{\"t\":\"dev\",\"cid\":\"aabbccddeeff\",\"mac\":\"aabbccddeeff\",\"name\":\"Living\",\"ver\":\"V1.45\"}";
    /** PKCS7-padded AES-128-ECB of PLAIN with a3K8Bx%2r8Y7#xDh. */
    static final String V1_PACK =
            "LP24Ek0OaYogxs3iQLjL4FsSESg8wFcI8lSYoyaCphxAcZvPcPQhXyGl4LkANHq+"
                    + "JkTN7PbxSnF/WyiXnsIjCiBKvWDL4sCk+RhP9Dynh9S1NNdfbkN+6qZT9+Rfj7OV";
    /** AES-128-GCM ciphertext (no tag) of PLAIN with {yxAHAY_Lm6pbC/<, published IV and AAD. */
    static final String V2_PACK =
            "JtoKliwtrZWlpNCVOSARFZVj6YJAgESlZAAxWLyNhOTTe2wMz1t8K4n3te/HDoHbhvn2EIqtYrcbp5jQ"
                    + "YoKdwOiRyk72fxguYtNuH9j9Os8TuLs=";
    static final String V2_TAG = "kkOHQi076Hh7VGmYYIPe/A==";

    @Test
    public void v1EncryptMatchesVectorAndDecrypts() {
        assertEquals(V1_PACK, GreeCrypto.encryptV1(PLAIN, GreeCrypto.V1_KEY));
        assertEquals(PLAIN, GreeCrypto.decryptV1(V1_PACK, GreeCrypto.V1_KEY));
        String again = GreeCrypto.encryptV1(PLAIN, GreeCrypto.V1_KEY);
        assertEquals(PLAIN, GreeCrypto.decryptV1(again, GreeCrypto.V1_KEY));
    }

    @Test
    public void v2EncryptMatchesVectorAndDecrypts() {
        GreeCrypto.Pack p = GreeCrypto.encryptV2(PLAIN, GreeCrypto.V2_KEY);
        assertNotNull(p);
        assertEquals(V2_PACK, p.pack);
        assertEquals(V2_TAG, p.tag);
        assertEquals(PLAIN, GreeCrypto.decryptV2(V2_PACK, V2_TAG, GreeCrypto.V2_KEY));
        assertEquals(PLAIN, GreeCrypto.decryptV2(p.pack, p.tag, GreeCrypto.V2_KEY));
    }

    @Test
    public void wrongKeyOrTagReturnsNull() {
        assertNull(GreeCrypto.decryptV1(V1_PACK, GreeCrypto.V2_KEY));
        assertNull(GreeCrypto.decryptV2(V2_PACK, V2_TAG, GreeCrypto.V1_KEY));
        assertNull(GreeCrypto.decryptV2(V2_PACK, "AAAA", GreeCrypto.V2_KEY));
        assertNull(GreeCrypto.decryptV2(V2_PACK, null, GreeCrypto.V2_KEY));
        assertNull(GreeCrypto.decryptV1(null, GreeCrypto.V1_KEY));
    }
}
