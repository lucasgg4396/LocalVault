package com.localvault.importexport;

import com.localvault.model.CustomField;
import com.localvault.model.VaultRecord;
import com.localvault.settings.FieldPolicy;
import com.localvault.util.Bytes;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.io.Writer;
import java.security.GeneralSecurityException;
import java.util.List;
import java.util.UUID;

/**
 * TXT(JSONL) 与 JSON 导出。
 *
 * <p>TXT：第一行为元数据，其后每行一条记录。JSON：单个对象包含 records 数组。
 * 两种格式共享相同的字段表示与加密信封。</p>
 */
public final class VaultExporter {

    public static final int FORMAT_VERSION = 1;

    public enum FieldMode {
        PLAINTEXT,
        POLICY,
        SENSITIVE
    }

    private static final String[] STRING_FIELDS = {
            "topic", "category", "app", "website", "loginName", "password", "secret", "phone",
            "email", "recoveryEmail", "recoveryPhone", "securityQuestion", "securityAnswer",
            "twoFactor", "twoFactorSecret", "twoFactorRecovery", "status", "registeredAt", "notes"
    };

    private VaultExporter() {
    }

    /** 导出文件名：vault-enc- / vault-plain- 前缀，便于一眼分辨文件是否加密。 */
    public static String exportFileName(boolean json, boolean encrypted, String stamp) {
        return "vault-" + (encrypted ? "enc" : "plain") + "-" + stamp + (json ? ".json" : ".txt");
    }

    public static boolean requiresEncryption(FieldMode mode, FieldPolicy policy, List<VaultRecord> records) {
        if (mode == FieldMode.PLAINTEXT) {
            return false;
        }
        if (mode == FieldMode.SENSITIVE) {
            return true;
        }
        if (policy != null && policy.anyEncrypted()) {
            return true;
        }
        for (VaultRecord r : records) {
            if (r.customFields == null) {
                continue;
            }
            for (CustomField f : r.customFields) {
                if (f.encryptOnExport && f.value != null && !f.value.isEmpty()) {
                    return true;
                }
            }
        }
        return false;
    }

    public static void exportTxt(Writer out, List<VaultRecord> records, FieldMode mode,
                                 FieldPolicy policy, char[] backupPassword)
            throws IOException, GeneralSecurityException, JSONException {
        ExportCrypto crypto = createCryptoIfNeeded(records, mode, policy, backupPassword);
        long now = System.currentTimeMillis();

        JSONObject meta = new JSONObject();
        meta.put("__vault_meta", true);
        meta.put("format", "vault-txt");
        meta.put("version", FORMAT_VERSION);
        meta.put("createdAt", now);
        if (crypto != null) {
            meta.put("encryption", crypto.getEncryptionMeta());
        }
        out.write(toReadableJson(meta));
        out.write("\n");

        for (VaultRecord record : records) {
            out.write(toReadableJson(buildRecord(record, mode, policy, crypto)));
            out.write("\n");
        }
        out.flush();
    }

    public static void exportJson(Writer out, List<VaultRecord> records, FieldMode mode,
                                  FieldPolicy policy, char[] backupPassword)
            throws IOException, GeneralSecurityException, JSONException {
        ExportCrypto crypto = createCryptoIfNeeded(records, mode, policy, backupPassword);
        JSONObject root = new JSONObject();
        root.put("format", "vault");
        root.put("version", FORMAT_VERSION);
        root.put("createdAt", System.currentTimeMillis());
        if (crypto != null) {
            root.put("encryption", crypto.getEncryptionMeta());
        }
        JSONArray array = new JSONArray();
        for (VaultRecord record : records) {
            array.put(buildRecord(record, mode, policy, crypto));
        }
        root.put("records", array);
        out.write(toReadableJson(root));
        out.write("\n");
        out.flush();
    }

    /**
     * Android 的 JSONObject 会把字符串里的斜杠转义成 \/，导出文件里看着像乱码。
     * \/ 在 JSON 中只有「转义斜杠」一种含义，反斜杠本身会被编码成 \\，
     * 因此整体替换成 / 不会破坏任何原有内容。
     */
    private static String toReadableJson(JSONObject json) {
        return json.toString().replace("\\/", "/");
    }

    private static ExportCrypto createCryptoIfNeeded(List<VaultRecord> records, FieldMode mode,
                                                     FieldPolicy policy, char[] backupPassword)
            throws GeneralSecurityException, JSONException {
        if (!requiresEncryption(mode, policy, records)) {
            return null;
        }
        if (backupPassword == null || backupPassword.length == 0) {
            throw new GeneralSecurityException("Backup password required for encrypted export");
        }
        return ExportCrypto.create(backupPassword);
    }

    private static JSONObject buildRecord(VaultRecord record, FieldMode mode, FieldPolicy policy,
                                          ExportCrypto crypto)
            throws GeneralSecurityException, JSONException {
        String id = record.id;
        if (id == null || id.trim().isEmpty()) {
            id = UUID.randomUUID().toString();
        }
        JSONObject o = new JSONObject();
        o.put("id", id);

        for (String field : STRING_FIELDS) {
            String value = getField(record, field);
            if (value == null || value.isEmpty()) {
                continue;
            }
            o.put(field, encryptOrPlain(crypto, mode, policy, id, field, value));
        }

        if (record.tags != null && !record.tags.isEmpty()) {
            JSONArray tags = new JSONArray();
            for (String tag : record.tags) {
                if (tag != null && !tag.trim().isEmpty()) {
                    tags.put(tag.trim());
                }
            }
            if (tags.length() > 0) {
                if (ExportCrypto.shouldEncryptField(mode, policy, FieldPolicy.F_TAGS) && crypto != null) {
                    o.put("tags", crypto.encryptField(id, "tags", tags.toString()));
                } else {
                    o.put("tags", tags);
                }
            }
        }

        if (record.customFields != null && !record.customFields.isEmpty()) {
            JSONArray fields = new JSONArray();
            for (CustomField f : record.customFields) {
                if (f == null || (isEmpty(f.name) && isEmpty(f.value))) {
                    continue;
                }
                String cfId = isEmpty(f.id) ? UUID.randomUUID().toString() : f.id;
                JSONObject fo = new JSONObject();
                fo.put("id", cfId);
                fo.put("name", f.name == null ? "" : f.name);
                fo.put("type", f.type == null ? CustomField.TYPE_TEXT : f.type);
                String value = f.value == null ? "" : f.value;
                if (!value.isEmpty()
                        && ExportCrypto.shouldEncryptCustom(mode, f)
                        && crypto != null) {
                    fo.put("value", crypto.encryptField(id, "cf." + cfId, value));
                } else {
                    fo.put("value", value);
                }
                fields.put(fo);
            }
            o.put("customFields", fields);
        }

        o.put("createdAt", record.createdAt);
        o.put("updatedAt", record.updatedAt);
        return o;
    }

    private static Object encryptOrPlain(ExportCrypto crypto, FieldMode mode, FieldPolicy policy,
                                         String id, String field, String value)
            throws GeneralSecurityException, JSONException {
        if (crypto != null && ExportCrypto.shouldEncryptField(mode, policy, field)) {
            return crypto.encryptField(id, field, value);
        }
        return value;
    }

    private static String getField(VaultRecord r, String field) {
        switch (field) {
            case "topic":
                return r.topic;
            case "category":
                return r.category;
            case "app":
                return r.app;
            case "website":
                return r.website;
            case "loginName":
                return r.loginName;
            case "password":
                return r.password;
            case "secret":
                return r.secret;
            case "phone":
                return r.phone;
            case "email":
                return r.email;
            case "recoveryEmail":
                return r.recoveryEmail;
            case "recoveryPhone":
                return r.recoveryPhone;
            case "securityQuestion":
                return r.securityQuestion;
            case "securityAnswer":
                return r.securityAnswer;
            case "twoFactor":
                return r.twoFactor;
            case "twoFactorSecret":
                return r.twoFactorSecret;
            case "twoFactorRecovery":
                return r.twoFactorRecovery;
            case "status":
                return r.status;
            case "registeredAt":
                return r.registeredAt;
            case "notes":
                return r.notes;
            default:
                return "";
        }
    }

    private static boolean isEmpty(String s) {
        return s == null || s.isEmpty();
    }
}
