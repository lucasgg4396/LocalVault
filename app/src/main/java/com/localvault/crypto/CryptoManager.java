package com.localvault.crypto;

import java.security.GeneralSecurityException;

/**
 * AES-256-GCM 封装。
 *
 * <p>13.2 规则：12 字节随机 nonce、128 位认证标签、支持 AAD；
 * 解密失败时由 JCE 抛出异常，绝不返回部分明文。</p>
 */
public final class CryptoManager {

    public static final int NONCE_LENGTH = 12;
    public static final int TAG_BITS = 128;

    private static final java.security.SecureRandom RANDOM = new java.security.SecureRandom();

    private CryptoManager() {
    }

    public static final class Sealed {
        public final byte[] ciphertext;
        public final byte[] nonce;

        public Sealed(byte[] ciphertext, byte[] nonce) {
            this.ciphertext = ciphertext;
            this.nonce = nonce;
        }
    }

    public static byte[] randomBytes(int length) {
        byte[] b = new byte[length];
        RANDOM.nextBytes(b);
        return b;
    }

    public static Sealed encrypt(byte[] key, byte[] plaintext, byte[] aad) throws VaultCryptoException {
        byte[] nonce = randomBytes(NONCE_LENGTH);
        try {
            javax.crypto.Cipher cipher = javax.crypto.Cipher.getInstance("AES/GCM/NoPadding");
            javax.crypto.spec.SecretKeySpec keySpec = new javax.crypto.spec.SecretKeySpec(key, "AES");
            cipher.init(javax.crypto.Cipher.ENCRYPT_MODE, keySpec,
                    new javax.crypto.spec.GCMParameterSpec(TAG_BITS, nonce));
            if (aad != null && aad.length > 0) {
                cipher.updateAAD(aad);
            }
            return new Sealed(cipher.doFinal(plaintext), nonce);
        } catch (GeneralSecurityException e) {
            throw new VaultCryptoException("Encryption failed", e);
        }
    }

    public static byte[] decrypt(byte[] key, byte[] ciphertext, byte[] nonce, byte[] aad)
            throws VaultCryptoException {
        if (nonce == null || nonce.length != NONCE_LENGTH) {
            throw new VaultCryptoException("Invalid nonce");
        }
        if (ciphertext == null || ciphertext.length < TAG_BITS / 8) {
            throw new VaultCryptoException("Invalid ciphertext");
        }
        try {
            javax.crypto.Cipher cipher = javax.crypto.Cipher.getInstance("AES/GCM/NoPadding");
            javax.crypto.spec.SecretKeySpec keySpec = new javax.crypto.spec.SecretKeySpec(key, "AES");
            cipher.init(javax.crypto.Cipher.DECRYPT_MODE, keySpec,
                    new javax.crypto.spec.GCMParameterSpec(TAG_BITS, nonce));
            if (aad != null && aad.length > 0) {
                cipher.updateAAD(aad);
            }
            return cipher.doFinal(ciphertext);
        } catch (javax.crypto.AEADBadTagException e) {
            throw new VaultCryptoException("Authentication failed", e);
        } catch (GeneralSecurityException e) {
            throw new VaultCryptoException("Decryption failed", e);
        }
    }
}
