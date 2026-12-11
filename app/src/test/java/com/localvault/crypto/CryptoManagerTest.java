package com.localvault.crypto;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.fail;

import com.localvault.util.Bytes;

import org.junit.Test;

import java.util.HashSet;
import java.util.Set;

public class CryptoManagerTest {

    private static final byte[] KEY = new byte[32];
    private static final byte[] AAD = Bytes.utf8("aad-context");

    @Test
    public void roundTrip_withAad() throws Exception {
        byte[] plaintext = Bytes.utf8("中文与 emoji 🔐 混合内容");
        CryptoManager.Sealed sealed = CryptoManager.encrypt(KEY, plaintext, AAD);

        assertEquals(CryptoManager.NONCE_LENGTH, sealed.nonce.length);
        assertEquals(plaintext.length + 16, sealed.ciphertext.length);
        assertArrayEquals(plaintext, CryptoManager.decrypt(KEY, sealed.ciphertext, sealed.nonce, AAD));
    }

    @Test
    public void tamperedCiphertext_isRejected() throws Exception {
        CryptoManager.Sealed sealed = CryptoManager.encrypt(KEY, Bytes.utf8("secret"), AAD);
        sealed.ciphertext[0] ^= 0x01;
        try {
            CryptoManager.decrypt(KEY, sealed.ciphertext, sealed.nonce, AAD);
            fail("tampering must be detected");
        } catch (VaultCryptoException expected) {
            // ok
        }
    }

    @Test
    public void wrongAad_isRejected() throws Exception {
        CryptoManager.Sealed sealed = CryptoManager.encrypt(KEY, Bytes.utf8("secret"), AAD);
        try {
            CryptoManager.decrypt(KEY, sealed.ciphertext, sealed.nonce, Bytes.utf8("other"));
            fail("AAD mismatch must be detected");
        } catch (VaultCryptoException expected) {
            // ok
        }
    }

    @Test
    public void nonceIsUnique() throws Exception {
        Set<String> seen = new HashSet<>();
        for (int i = 0; i < 512; i++) {
            CryptoManager.Sealed sealed = CryptoManager.encrypt(KEY, Bytes.utf8("v"), null);
            String n = Bytes.hex(sealed.nonce);
            assertFalse("nonce repeated", seen.contains(n));
            seen.add(n);
        }
    }

    @Test
    public void invalidNonceLength_isRejected() {
        try {
            CryptoManager.decrypt(KEY, new byte[32], new byte[8], AAD);
            fail("short nonce must be rejected");
        } catch (VaultCryptoException expected) {
            // ok
        }
    }
}
