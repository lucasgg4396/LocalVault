package com.localvault.model;

import com.localvault.crypto.KdfParams;

/** 密码库元数据（非敏感管理信息 + 加密后的 DEK）。 */
public final class VaultMeta {

    public static final int CURRENT_FORMAT_VERSION = 1;

    public int formatVersion = CURRENT_FORMAT_VERSION;
    public String vaultUuid;
    public KdfParams kdf;
    public byte[] encryptedDek;
    public byte[] dekNonce;
    /** 用 DEK 加密的固定校验值，用于验证指纹路径解出的 DEK 是否正确。 */
    public byte[] dekCheckCipher;
    public byte[] dekCheckNonce;
    public long createdAt;
}
