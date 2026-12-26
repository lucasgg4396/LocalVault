package com.localvault.crypto;

import com.localvault.model.VaultMeta;
import com.localvault.util.Bytes;

import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.UUID;

/**
 * 主密码 -> KEK -> 包装 DEK 的密钥体系。
 *
 * <ul>
 *   <li>DEK：32 字节随机数据密钥，用于加密所有记录。</li>
 *   <li>KEK：由主密码经 PBKDF2-HMAC-SHA256 派生的 32 字节密钥。</li>
 *   <li>KEK 以 AES-256-GCM 包装 DEK，AAD 绑定库 UUID 与版本。</li>
 * </ul>
 *
 * 主密码本身从不写入磁盘。
 */
public final class VaultKeyManager {

    public static final int DEK_LENGTH = 32;

    private static final byte[] CHECK_PLAINTEXT = Bytes.utf8("vault-dek-check-v1");
    private static final String AAD_DEK_PREFIX = "vault-dek-v1|";
    private static final byte[] AAD_CHECK = Bytes.utf8("vault-dek-check-v1");

    private static final SecureRandom RANDOM = new SecureRandom();

    private VaultKeyManager() {
    }

    public static final class CreatedVault {
        public final VaultMeta meta;
        public final byte[] dek;

        CreatedVault(VaultMeta meta, byte[] dek) {
            this.meta = meta;
            this.dek = dek;
        }
    }

    /** 创建新密码库：生成 DEK、随机盐，派生 KEK 并包装 DEK。 */
    public static CreatedVault createVault(char[] masterPassword) throws GeneralSecurityException {
        byte[] dek = new byte[DEK_LENGTH];
        RANDOM.nextBytes(dek);
        VaultMeta meta = new VaultMeta();
        meta.vaultUuid = UUID.randomUUID().toString();
        meta.createdAt = System.currentTimeMillis();
        meta.formatVersion = VaultMeta.CURRENT_FORMAT_VERSION;
        meta.kdf = new KdfParams(KdfParams.ALG_PBKDF2_SHA256,
                KdfParams.DEFAULT_ITERATIONS, KdfManager.newSalt());
        wrapDek(meta, dek, masterPassword);
        sealCheck(meta, dek);
        return new CreatedVault(meta, dek);
    }

    /**
     * 用主密码解锁，返回 DEK。
     *
     * @throws VaultCryptoException 密码错误或元数据损坏（GCM 认证失败）
     */
    public static byte[] unlock(VaultMeta meta, char[] masterPassword) throws GeneralSecurityException {
        if (meta == null || meta.kdf == null || meta.encryptedDek == null || meta.dekNonce == null) {
            throw new VaultCryptoException("Vault metadata is incomplete");
        }
        if (!meta.kdf.isSupported()) {
            throw new VaultCryptoException("Unsupported KDF: " + meta.kdf.algorithm);
        }
        byte[] kek = null;
        try {
            kek = KdfManager.deriveKey(masterPassword, meta.kdf);
            byte[] dek = CryptoManager.decrypt(kek, meta.encryptedDek, meta.dekNonce, dekAad(meta));
            if (!verifyDek(dek, meta)) {
                Bytes.zero(dek);
                throw new VaultCryptoException("Vault key check failed");
            }
            return dek;
        } catch (VaultCryptoException e) {
            // 认证失败统一视为密码错误，避免区分错误类型。
            throw new VaultCryptoException("Invalid master password or corrupted vault", e);
        } finally {
            Bytes.zero(kek);
        }
    }

    /** 修改主密码：仅用新盐重新包装同一个 DEK，数据无需重新加密。 */
    public static void changeMasterPassword(VaultMeta meta, byte[] dek, char[] newPassword)
            throws GeneralSecurityException {
        meta.kdf = new KdfParams(KdfParams.ALG_PBKDF2_SHA256,
                KdfParams.DEFAULT_ITERATIONS, KdfManager.newSalt());
        wrapDek(meta, dek, newPassword);
        sealCheck(meta, dek);
    }

    /** 校验 DEK 是否与元数据匹配（用于指纹解锁路径）。 */
    public static boolean verifyDek(byte[] dek, VaultMeta meta) {
        if (dek == null || dek.length != DEK_LENGTH
                || meta.dekCheckCipher == null || meta.dekCheckNonce == null) {
            return false;
        }
        try {
            byte[] check = CryptoManager.decrypt(dek, meta.dekCheckCipher, meta.dekCheckNonce, AAD_CHECK);
            boolean ok = Bytes.constantTimeEquals(check, CHECK_PLAINTEXT);
            Bytes.zero(check);
            return ok;
        } catch (GeneralSecurityException e) {
            return false;
        }
    }

    /** 旧库迭代次数高于当前默认值时，需要重包装 DEK（数据本身不需要重新加密）。 */
    public static boolean needsRewrap(VaultMeta meta) {
        return meta != null && meta.kdf != null
                && meta.kdf.iterations > KdfParams.DEFAULT_ITERATIONS;
    }

    /** 用当前默认参数重新包装 DEK，主密码与 DEK 均不变。 */
    public static void rewrap(VaultMeta meta, byte[] dek, char[] masterPassword)
            throws GeneralSecurityException {
        meta.kdf = new KdfParams(KdfParams.ALG_PBKDF2_SHA256,
                KdfParams.DEFAULT_ITERATIONS, KdfManager.newSalt());
        wrapDek(meta, dek, masterPassword);
    }

    private static void wrapDek(VaultMeta meta, byte[] dek, char[] masterPassword)
            throws GeneralSecurityException {
        byte[] kek = null;
        try {
            kek = KdfManager.deriveKey(masterPassword, meta.kdf);
            CryptoManager.Sealed sealed = CryptoManager.encrypt(kek, dek, dekAad(meta));
            meta.encryptedDek = sealed.ciphertext;
            meta.dekNonce = sealed.nonce;
        } finally {
            Bytes.zero(kek);
        }
    }

    private static void sealCheck(VaultMeta meta, byte[] dek) throws GeneralSecurityException {
        CryptoManager.Sealed sealed = CryptoManager.encrypt(dek, CHECK_PLAINTEXT, AAD_CHECK);
        meta.dekCheckCipher = sealed.ciphertext;
        meta.dekCheckNonce = sealed.nonce;
    }

    private static byte[] dekAad(VaultMeta meta) {
        return Bytes.utf8(AAD_DEK_PREFIX + (meta.vaultUuid == null ? "" : meta.vaultUuid));
    }
}
