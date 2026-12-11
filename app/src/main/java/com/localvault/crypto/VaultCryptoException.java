package com.localvault.crypto;

import java.security.GeneralSecurityException;

/** AES-256-GCM 加解密与会话密钥处理失败。 */
public class VaultCryptoException extends GeneralSecurityException {

    public VaultCryptoException(String message) {
        super(message);
    }

    public VaultCryptoException(String message, Throwable cause) {
        super(message, cause);
    }
}
