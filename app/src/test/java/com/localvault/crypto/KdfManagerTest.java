package com.localvault.crypto;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.fail;

import com.localvault.util.Bytes;

import org.junit.Test;

public class KdfManagerTest {

    private static byte[] hex(String s) {
        byte[] out = new byte[s.length() / 2];
        for (int i = 0; i < out.length; i++) {
            out[i] = (byte) Integer.parseInt(s.substring(i * 2, i * 2 + 2), 16);
        }
        return out;
    }

    @Test
    public void pbkdf2_matchesPublishedVectors() throws Exception {
        // 向量由 Python hashlib.pbkdf2_hmac('sha256', ...) 生成（与 RFC 8018 一致）
        assertArrayEquals(hex("120fb6cffcf8b32c43e7225256c4f837a86548c92ccc35480805987cb70be17b"),
                KdfManager.pbkdf2("password".toCharArray(), Bytes.utf8("salt"), 1, 32));
        assertArrayEquals(hex("c5e478d59288c841aa530db6845c4c8d962893a001ce4e11a4963873aa98134a"),
                KdfManager.pbkdf2("password".toCharArray(), Bytes.utf8("salt"), 4096, 32));
        assertArrayEquals(hex("0f624177185c08c675c24224bae05b0d902daf7c99d18ae719174038a02e92a8"),
                KdfManager.pbkdf2("pässwörd".toCharArray(), Bytes.utf8("NaCl"), 1000, 32));
    }

    @Test
    public void pbkdf2_isDeterministicAndSaltSensitive() throws Exception {
        byte[] a = KdfManager.pbkdf2("pass".toCharArray(), Bytes.utf8("saltA"), 1000, 32);
        byte[] b = KdfManager.pbkdf2("pass".toCharArray(), Bytes.utf8("saltA"), 1000, 32);
        byte[] c = KdfManager.pbkdf2("pass".toCharArray(), Bytes.utf8("saltB"), 1000, 32);
        assertArrayEquals(a, b);
        assertFalse(Bytes.constantTimeEquals(a, c));
        assertEquals(32, a.length);
    }

    @Test
    public void deriveKey_rejectsUnsupportedAlgorithm() {
        try {
            KdfManager.deriveKey("x".toCharArray(), new KdfParams("scrypt", 1000, new byte[16]));
            fail("expected exception");
        } catch (Exception expected) {
            // ok
        }
    }
}
