package com.localvault.util;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import org.junit.Test;

import java.util.Random;

public class BytesTest {

    @Test
    public void base64RoundTrip_allLengths() {
        Random random = new Random(42);
        for (int len = 0; len < 200; len++) {
            byte[] data = new byte[len];
            random.nextBytes(data);
            String encoded = Bytes.base64(data);
            assertArrayEquals("len=" + len, data, Bytes.base64Decode(encoded));
        }
    }

    @Test
    public void base64MatchesJdk() {
        byte[] data = Bytes.utf8("Vault 密码库 🔒 test");
        String expected = java.util.Base64.getEncoder().encodeToString(data);
        assertEquals(expected, Bytes.base64(data));
        assertArrayEquals(data, Bytes.base64Decode(expected));
    }

    @Test
    public void base64RejectsGarbage() {
        try {
            Bytes.base64Decode("@@@@");
            fail("invalid base64 must be rejected");
        } catch (IllegalArgumentException expected) {
            // ok
        }
    }

    @Test
    public void zeroClearsDataAndConstantTimeCompareWorks() {
        byte[] a = {1, 2, 3};
        byte[] b = {1, 2, 3};
        byte[] c = {1, 2, 4};
        assertTrue(Bytes.constantTimeEquals(a, b));
        assertFalse(Bytes.constantTimeEquals(a, c));
        Bytes.zero(a);
        assertArrayEquals(new byte[]{0, 0, 0}, a);
    }
}
