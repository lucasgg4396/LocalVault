package com.localvault.crypto;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import com.localvault.model.VaultMeta;

import org.junit.Test;

public class VaultKeyManagerTest {

    @Test
    public void createAndUnlock() throws Exception {
        VaultKeyManager.CreatedVault created = VaultKeyManager.createVault("correct horse".toCharArray());
        byte[] dek = VaultKeyManager.unlock(created.meta, "correct horse".toCharArray());
        assertArrayEquals(created.dek, dek);
        assertTrue(VaultKeyManager.verifyDek(dek, created.meta));
        assertNotEquals(0, created.meta.encryptedDek.length);
        assertFalse(new String(created.meta.encryptedDek).contains("correct horse"));
    }

    @Test
    public void wrongPasswordFails() throws Exception {
        VaultKeyManager.CreatedVault created = VaultKeyManager.createVault("right".toCharArray());
        try {
            VaultKeyManager.unlock(created.meta, "wrong".toCharArray());
            fail("wrong password must fail");
        } catch (VaultCryptoException expected) {
            // ok
        }
    }

    @Test
    public void tamperedWrappedDekFails() throws Exception {
        VaultKeyManager.CreatedVault created = VaultKeyManager.createVault("pw".toCharArray());
        created.meta.encryptedDek[0] ^= 0x1;
        try {
            VaultKeyManager.unlock(created.meta, "pw".toCharArray());
            fail("tampering must fail");
        } catch (VaultCryptoException expected) {
            // ok
        }
    }

    @Test
    public void changeMasterPasswordKeepsDek() throws Exception {
        VaultKeyManager.CreatedVault created = VaultKeyManager.createVault("old-pass".toCharArray());
        byte[] originalDek = created.dek.clone();
        byte[] saltBefore = created.meta.kdf.salt.clone();

        VaultKeyManager.changeMasterPassword(created.meta, originalDek, "new-pass".toCharArray());

        assertFalse(java.util.Arrays.equals(saltBefore, created.meta.kdf.salt));
        try {
            VaultKeyManager.unlock(created.meta, "old-pass".toCharArray());
            fail("old password must no longer work");
        } catch (VaultCryptoException expected) {
            // ok
        }
        assertArrayEquals(originalDek, VaultKeyManager.unlock(created.meta, "new-pass".toCharArray()));
    }

    @Test
    public void dekCheckRejectsWrongDek() throws Exception {
        VaultKeyManager.CreatedVault created = VaultKeyManager.createVault("pw".toCharArray());
        assertFalse(VaultKeyManager.verifyDek(new byte[32], created.meta));
    }
}
