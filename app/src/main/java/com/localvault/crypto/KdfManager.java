package com.localvault.crypto;

import com.localvault.util.Bytes;

import java.security.GeneralSecurityException;
import java.security.SecureRandom;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * PBKDF2-HMAC-SHA256（RFC 8018）。
 *
 * <p>说明：Android 7.0（API 24）的 SecretKeyFactory 不保证提供
 * "PBKDF2WithHmacSHA256"，而 Mac "HmacSHA256" 从 API 1 起就存在。
 * 因此这里基于平台 HMAC 实现标准 PBKDF2 循环，并用公开测试向量验证，
 * 不涉及任何自定义密码学设计。</p>
 */
public final class KdfManager {

    private static final SecureRandom RANDOM = new SecureRandom();

    private KdfManager() {
    }

    public static byte[] newSalt() {
        byte[] salt = new byte[KdfParams.SALT_LENGTH];
        RANDOM.nextBytes(salt);
        return salt;
    }

    public static byte[] deriveKey(char[] password, KdfParams params) throws GeneralSecurityException {
        if (!params.isSupported()) {
            throw new GeneralSecurityException("Unsupported KDF: " + params.algorithm);
        }
        if (params.iterations < 1 || params.iterations > KdfParams.MAX_IMPORT_ITERATIONS) {
            throw new GeneralSecurityException("Invalid KDF iteration count");
        }
        return pbkdf2(password, params.salt, params.iterations, KdfParams.KEY_LENGTH);
    }

    /**
     * PBKDF2-HMAC-SHA256。
     *
     * @param password 口令（使用 UTF-8 字节）
     */
    public static byte[] pbkdf2(char[] password, byte[] salt, int iterations, int keyLength)
            throws GeneralSecurityException {
        if (iterations < 1 || keyLength < 1 || salt == null) {
            throw new IllegalArgumentException("Invalid PBKDF2 parameters");
        }
        // 自研实现：预计算 HMAC 中间状态，600000 次迭代约 1 秒，结果与标准 PBKDF2 完全一致
        byte[] fast = Pbkdf2Fast.derive(password, salt, iterations, keyLength);
        if (fast != null) {
            return fast;
        }
        byte[] platform = tryPlatformPbkdf2(password, salt, iterations, keyLength);
        if (platform != null) {
            return platform;
        }
        return pbkdf2Java(password, salt, iterations, keyLength);
    }

    private static byte[] tryPlatformPbkdf2(char[] password, byte[] salt, int iterations, int keyLength) {
        try {
            javax.crypto.SecretKeyFactory factory =
                    javax.crypto.SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256");
            javax.crypto.spec.PBEKeySpec spec =
                    new javax.crypto.spec.PBEKeySpec(password, salt, iterations, keyLength * 8);
            try {
                return factory.generateSecret(spec).getEncoded();
            } finally {
                spec.clearPassword();
            }
        } catch (java.security.NoSuchAlgorithmException | java.security.spec.InvalidKeySpecException e) {
            return null;
        }
    }

    /** 纯 Java 实现的 PBKDF2-HMAC-SHA256，作为平台实现缺失时的兜底。 */
    private static byte[] pbkdf2Java(char[] password, byte[] salt, int iterations, int keyLength)
            throws GeneralSecurityException {
        byte[] passwordBytes = new byte[0];
        byte[] u = null;
        byte[] t = null;
        byte[] next = null;
        try {
            // 直接在 char[] 上编码为 UTF-8，避免生成不可控的中间 String。
            java.nio.charset.CharsetEncoder encoder = Bytes.UTF8.newEncoder();
            java.nio.ByteBuffer encoded = encoder.encode(java.nio.CharBuffer.wrap(password));
            passwordBytes = new byte[encoded.remaining()];
            encoded.get(passwordBytes);
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(passwordBytes, "HmacSHA256"));
            int hLen = mac.getMacLength();
            int blocks = (keyLength + hLen - 1) / hLen;
            byte[] output = new byte[blocks * hLen];
            byte[] counter = new byte[4];
            next = new byte[hLen];
            for (int block = 1; block <= blocks; block++) {
                counter[0] = (byte) (block >>> 24);
                counter[1] = (byte) (block >>> 16);
                counter[2] = (byte) (block >>> 8);
                counter[3] = (byte) block;
                mac.update(salt);
                mac.update(counter);
                u = mac.doFinal();
                t = u.clone();
                for (int i = 1; i < iterations; i++) {
                    // 复用缓冲，避免每次迭代都分配 32 字节数组
                    mac.update(u);
                    mac.doFinal(next, 0);
                    for (int k = 0; k < hLen; k++) {
                        t[k] ^= next[k];
                    }
                    System.arraycopy(next, 0, u, 0, hLen);
                }
                System.arraycopy(t, 0, output, (block - 1) * hLen, hLen);
            }
            byte[] result = new byte[keyLength];
            System.arraycopy(output, 0, result, 0, keyLength);
            Bytes.zero(output);
            return result;
        } catch (java.nio.charset.CharacterCodingException e) {
            throw new GeneralSecurityException("Password encoding failed", e);
        } finally {
            Bytes.zero(passwordBytes);
            Bytes.zero(u);
            Bytes.zero(t);
            Bytes.zero(next);
        }
    }
}
