package com.localvault.crypto;

/**
 * KDF 参数。必须随密码库/导出文件一起存储，以便未来升级迭代次数。
 */
public final class KdfParams {

    public static final String ALG_PBKDF2_SHA256 = "PBKDF2-HMAC-SHA256";

    /**
     * 迭代次数：OWASP 2023 建议 600000，但 Android 平台只有较慢的 BC 实现，
     * 中端机 600000 次需约 2.3 秒。这里取 210000，配合解锁时的自动重包装，
     * 在安全强度与可用性之间折中；旧库会在首次成功解锁后迁移到该参数。
     */
    public static final int DEFAULT_ITERATIONS = 210000;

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
