package com.gathin.tvhome;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.util.Arrays;
import java.util.Base64;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * Gree local-protocol pack crypto. v1 is AES-128-ECB PKCS7 with the generic key; v2 is AES-128-GCM
 * with a second generic key, the published 12-byte IV and AAD {@code qualcomm-test}. Device keys
 * from bind replace the generic key for later status/cmd packs. Implemented from the published
 * protocol notes (not copied from GPL Home Assistant code).
 */
final class GreeCrypto {

    static final String V1_KEY = "a3K8Bx%2r8Y7#xDh";
    static final String V2_KEY = "{yxAHAY_Lm6pbC/<";
    /** 54 40 78 44 49 67 5a 51 6c 5e 63 13 */
    static final byte[] GCM_IV = new byte[] {
            0x54, 0x40, 0x78, 0x44, 0x49, 0x67, 0x5a, 0x51, 0x6c, 0x5e, 0x63, 0x13
    };
    static final byte[] GCM_AAD = "qualcomm-test".getBytes(StandardCharsets.UTF_8);

    static final class Pack {
        final String pack;
        final String tag;

        Pack(String pack, String tag) {
            this.pack = pack;
            this.tag = tag;
        }
    }

    private GreeCrypto() { }

    static String encryptV1(String plain, String key) {
        try {
            Cipher c = Cipher.getInstance("AES/ECB/PKCS5Padding");
            c.init(Cipher.ENCRYPT_MODE, aesKey(key));
            return b64(c.doFinal(bytes(plain)));
        } catch (GeneralSecurityException | RuntimeException e) {
            return null;
        }
    }

    static String decryptV1(String pack, String key) {
        if (pack == null || pack.isEmpty()) return null;
        try {
            Cipher c = Cipher.getInstance("AES/ECB/PKCS5Padding");
            c.init(Cipher.DECRYPT_MODE, aesKey(key));
            return new String(c.doFinal(unb64(pack)), StandardCharsets.UTF_8);
        } catch (GeneralSecurityException | RuntimeException e) {
            return null;
        }
    }

    static Pack encryptV2(String plain, String key) {
        try {
            Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
            c.init(Cipher.ENCRYPT_MODE, aesKey(key), new GCMParameterSpec(128, GCM_IV));
            c.updateAAD(GCM_AAD);
            byte[] all = c.doFinal(bytes(plain));
            if (all.length < 16) return null;
            byte[] ct = Arrays.copyOf(all, all.length - 16);
            byte[] tag = Arrays.copyOfRange(all, all.length - 16, all.length);
            return new Pack(b64(ct), b64(tag));
        } catch (GeneralSecurityException | RuntimeException e) {
            return null;
        }
    }

    static String decryptV2(String pack, String tag, String key) {
        if (pack == null || pack.isEmpty() || tag == null || tag.isEmpty()) return null;
        try {
            byte[] ct = unb64(pack);
            byte[] tagBytes = unb64(tag);
            byte[] all = Arrays.copyOf(ct, ct.length + tagBytes.length);
            System.arraycopy(tagBytes, 0, all, ct.length, tagBytes.length);
            Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
            c.init(Cipher.DECRYPT_MODE, aesKey(key), new GCMParameterSpec(128, GCM_IV));
            c.updateAAD(GCM_AAD);
            return new String(c.doFinal(all), StandardCharsets.UTF_8);
        } catch (GeneralSecurityException | RuntimeException e) {
            return null;
        }
    }

    private static SecretKeySpec aesKey(String key) {
        return new SecretKeySpec(bytes(key), "AES");
    }

    private static byte[] bytes(String s) {
        return s.getBytes(StandardCharsets.UTF_8);
    }

    private static String b64(byte[] raw) {
        return Base64.getEncoder().encodeToString(raw);
    }

    private static byte[] unb64(String s) {
        return Base64.getDecoder().decode(s);
    }
}
