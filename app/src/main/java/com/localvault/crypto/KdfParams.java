package com.localvault.crypto;

/**
 * KDF 参数。必须随密码库/导出文件一起存储，以便未来升级迭代次数。
 */
public final class KdfParams {

    public static final String ALG_PBKDF2_SHA256 = "PBKDF2-HMAC-SHA256";

    /** OWASP 2023 对 PBKDF2-HMAC-SHA256 的推荐值。 */
    public static final int DEFAULT_ITERATIONS = 600000;

    /** 导入文件时允许的最小迭代次数，防止使用过弱参数。 */
    public static final int MIN_IMPORT_ITERATIONS = 100000;

    /** 导入文件时允许的最大迭代次数，防止参数被篡改为资源耗尽攻击。 */
    public static final int MAX_IMPORT_ITERATIONS = 5000000;

    public static final int SALT_LENGTH = 16;
    public static final int KEY_LENGTH = 32;

    public final String algorithm;
    public final int iterations;
    public final byte[] salt;

    public KdfParams(String algorithm, int iterations, byte[] salt) {
        this.algorithm = algorithm;
        this.iterations = iterations;
        this.salt = salt;
    }

    public boolean isSupported() {
        return ALG_PBKDF2_SHA256.equals(algorithm);
    }
}
