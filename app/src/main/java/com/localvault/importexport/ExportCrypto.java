package com.localvault.importexport;

import com.localvault.crypto.CryptoManager;
import com.localvault.crypto.KdfManager;
import com.localvault.crypto.KdfParams;
import com.localvault.crypto.VaultCryptoException;
import com.localvault.settings.FieldPolicy;
import com.localvault.util.Bytes;

import org.json.JSONException;
import org.json.JSONObject;

import java.security.GeneralSecurityException;

/**
 * 导出文件使用的独立加密层（与密码库 DEK 无关）。
 * 备份密码通过 PBKDF2-HMAC-SHA256 派生独立 AES-256-GCM 密钥。
 */
public final class ExportCrypto {

    public static final String ALG_AES_GCM = "AES-256-GCM";
    public static final int VERSION = 1;

    private static final byte[] CHECK_PLAINTEXT = Bytes.utf8("vault-export-check-v1");
    private static final String AAD_CHECK = "vault-export-check-v1";
    private static final String AAD_FIELD_PREFIX = "vault-export-v1|";

    private final byte[] key;
    private final JSONObject encryptionMeta;

    private ExportCrypto(byte[] key, JSONObject encryptionMeta) {
        this.key = key;
        this.encryptionMeta = encryptionMeta;
    }

    public static ExportCrypto create(char[] backupPassword) throws GeneralSecurityException, JSONException {
        if (backupPassword == null || backupPassword.length == 0) {
            throw new GeneralSecurityException("Backup password required");
        }
        KdfParams kdf = new KdfParams(KdfParams.ALG_PBKDF2_SHA256,
                KdfParams.DEFAULT_ITERATIONS, KdfManager.newSalt());
        byte[] key = KdfManager.deriveKey(backupPassword, kdf);
        JSONObject meta = new JSONObject();
        meta.put("alg", ALG_AES_GCM);
        meta.put("v", VERSION);
        JSONObject kdfJson = new JSONObject();
        kdfJson.put("alg", kdf.algorithm);
        kdfJson.put("i", kdf.iterations);
        kdfJson.put("s", Bytes.base64(kdf.salt));
        meta.put("kdf", kdfJson);
        CryptoManager.Sealed check = CryptoManager.encrypt(key, CHECK_PLAINTEXT, Bytes.utf8(AAD_CHECK));
        JSONObject checkJson = new JSONObject();
        checkJson.put("n", Bytes.base64(check.nonce));
        checkJson.put("c", Bytes.base64(check.ciphertext));
        meta.put("check", checkJson);
        return new ExportCrypto(key, meta);
    }

    public JSONObject getEncryptionMeta() {
        return encryptionMeta;
    }

    /** 生成加密字段信封：{"enc":true,"v":1,"alg":...,"n":...,"c":...}。 */
    public JSONObject encryptField(String recordId, String fieldKey, String plaintext)
            throws GeneralSecurityException, JSONException {
        CryptoManager.Sealed sealed = CryptoManager.encrypt(key, Bytes.utf8(plaintext),
                Bytes.utf8(AAD_FIELD_PREFIX + recordId + "|" + fieldKey));
        JSONObject o = new JSONObject();
        o.put("enc", true);
        o.put("v", VERSION);
        o.put("alg", ALG_AES_GCM);
        o.put("n", Bytes.base64(sealed.nonce));
        o.put("c", Bytes.base64(sealed.ciphertext));
        return o;
    }

    public static JSONObject encryptWithKey(byte[] key, String recordId, String fieldKey, String plaintext)
            throws GeneralSecurityException, JSONException {
        CryptoManager.Sealed sealed = CryptoManager.encrypt(key, Bytes.utf8(plaintext),
                Bytes.utf8(AAD_FIELD_PREFIX + recordId + "|" + fieldKey));
        JSONObject o = new JSONObject();
        o.put("enc", true);
        o.put("v", VERSION);
        o.put("alg", ALG_AES_GCM);
        o.put("n", Bytes.base64(sealed.nonce));
        o.put("c", Bytes.base64(sealed.ciphertext));
        return o;
    }

    public static String decryptField(byte[] key, String recordId, String fieldKey, JSONObject envelope)
            throws GeneralSecurityException, JSONException {
        if (!envelope.optBoolean("enc", false)) {
            return envelope.optString("value", "");
        }
        if (!ALG_AES_GCM.equals(envelope.optString("alg", "")) || envelope.optInt("v", 0) > VERSION) {
            throw new VaultCryptoException("Unsupported export encryption");
        }
        String n = envelope.optString("n", "");
        String c = envelope.optString("c", "");
        if (n.isEmpty() || c.isEmpty()) {
            throw new VaultCryptoException("Malformed encrypted field");
        }
        byte[] plain = CryptoManager.decrypt(key, decode(c), decode(n),
                Bytes.utf8(AAD_FIELD_PREFIX + recordId + "|" + fieldKey));
        try {
            return new String(plain, Bytes.UTF8);
        } finally {
            Bytes.zero(plain);
        }
    }

    public static boolean isEnvelope(Object value) {
        return value instanceof JSONObject && ((JSONObject) value).optBoolean("enc", false);
    }

    /** 校验备份密码，失败抛出异常。 */
    public static byte[] deriveAndVerify(JSONObject encryptionMeta, char[] password)
            throws GeneralSecurityException, JSONException {
        if (encryptionMeta == null) {
            throw new GeneralSecurityException("Missing encryption metadata");
        }
        if (!ALG_AES_GCM.equals(encryptionMeta.optString("alg", ""))
                || encryptionMeta.optInt("v", 0) > VERSION) {
            throw new VaultCryptoException("Unsupported export encryption");
        }
        JSONObject kdfJson = encryptionMeta.optJSONObject("kdf");
        if (kdfJson == null) {
            throw new GeneralSecurityException("Missing KDF parameters");
        }
        String alg = kdfJson.optString("alg", "");
        int iterations = kdfJson.optInt("i", 0);
        byte[] salt;
        try {
            salt = Bytes.base64Decode(kdfJson.optString("s", ""));
        } catch (IllegalArgumentException e) {
            throw new GeneralSecurityException("Invalid KDF salt", e);
        }
        if (!KdfParams.ALG_PBKDF2_SHA256.equals(alg)
                || iterations < KdfParams.MIN_IMPORT_ITERATIONS
                || iterations > KdfParams.MAX_IMPORT_ITERATIONS
                || salt == null || salt.length < 8 || salt.length > 64) {
            throw new GeneralSecurityException("Unsafe or unsupported KDF parameters");
        }
        byte[] key = KdfManager.deriveKey(password, new KdfParams(alg, iterations, salt));
        JSONObject check = encryptionMeta.optJSONObject("check");
        if (check != null) {
            try {
                byte[] plain = CryptoManager.decrypt(key, decode(check.optString("c")),
                        decode(check.optString("n")), Bytes.utf8(AAD_CHECK));
                boolean ok = Bytes.constantTimeEquals(plain, CHECK_PLAINTEXT);
                Bytes.zero(plain);
                if (!ok) {
                    Bytes.zero(key);
                    throw new VaultCryptoException("Backup password check failed");
                }
            } catch (GeneralSecurityException e) {
                Bytes.zero(key);
                throw new VaultCryptoException("Backup password check failed", e);
            }
        }
        return key;
    }

    private static byte[] decode(String base64) throws GeneralSecurityException {
        try {
            return Bytes.base64Decode(base64);
        } catch (IllegalArgumentException e) {
            throw new VaultCryptoException("Invalid base64 in export file", e);
        }
    }

    /** 导出字段是否需要加密。 */
    public static boolean shouldEncryptField(VaultExporter.FieldMode mode, FieldPolicy policy, String field) {
        switch (mode) {
            case PLAINTEXT:
                return false;
            case SENSITIVE:
                return FieldPolicy.defaults().isEncrypted(field);
            case POLICY:
            default:
                return policy != null && policy.isEncrypted(field);
        }
    }

    public static boolean shouldEncryptCustom(VaultExporter.FieldMode mode,
                                              com.localvault.model.CustomField field) {
        switch (mode) {
            case PLAINTEXT:
                return false;
            case SENSITIVE:
                return true;
            case POLICY:
            default:
                return field.encryptOnExport;
        }
    }
}
