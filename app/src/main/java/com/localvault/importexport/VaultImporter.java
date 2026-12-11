package com.localvault.importexport;

import com.localvault.model.CustomField;
import com.localvault.model.VaultRecord;
import com.localvault.util.Bytes;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.security.GeneralSecurityException;
import java.util.ArrayList;
import java.util.List;

/**
 * TXT(JSONL) 与 JSON 导入。
 * 解析与解密分为两步：先解析原始 JSON（识别格式与加密元数据），
 * 再由调用方输入备份密码执行解密。
 */
public final class VaultImporter {

    public static final int MAX_SUPPORTED_VERSION = VaultExporter.FORMAT_VERSION;

    private static final String[] STRING_FIELDS = {
            "name", "category", "app", "website", "username", "password", "secret", "phone",
            "email", "recoveryEmail", "recoveryPhone", "securityQuestion", "securityAnswer",
            "twoFactor", "twoFactorSecret", "twoFactorRecovery", "status", "registeredAt", "notes"
    };

    public static final class UnsupportedFormatException extends Exception {
        public UnsupportedFormatException(String message) {
            super(message);
        }
    }

    public static final class WrongBackupPasswordException extends Exception {
        public WrongBackupPasswordException() {
            super("Wrong backup password");
        }
    }

    public static final class ParseResult {
        public String format;
        public int version = 1;
        public JSONObject encryptionMeta;
        public final List<JSONObject> rawRecords = new ArrayList<>();
        public final List<String> errors = new ArrayList<>();
        public final List<VaultRecord> records = new ArrayList<>();

        public boolean requiresPassword() {
            return encryptionMeta != null;
        }

        public int total() {
            return rawRecords.size();
        }

        /** 解密（无加密字段时传 null），成功后填充 records。 */
        public void decrypt(char[] password) throws GeneralSecurityException {
            records.clear();
            byte[] key = null;
            try {
                if (encryptionMeta != null) {
                    if (password == null || password.length == 0) {
                        throw new WrongBackupPasswordException();
                    }
                    key = ExportCrypto.deriveAndVerify(encryptionMeta, password);
                }
                for (int i = 0; i < rawRecords.size(); i++) {
                    try {
                        records.add(buildRecord(rawRecords.get(i), key, i + 1));
                    } catch (WrongBackupPasswordException e) {
                        throw e;
                    } catch (Exception e) {
                        errors.add("第 " + (i + 1) + " 条记录解密/解析失败");
                    }
                }
            } catch (WrongBackupPasswordException e) {
                throw new GeneralSecurityException("Wrong backup password", e);
            } catch (JSONException e) {
                throw new GeneralSecurityException("Malformed encryption metadata", e);
            } finally {
                Bytes.zero(key);
            }
        }
    }

    private VaultImporter() {
    }

    public static ParseResult parse(String content) throws UnsupportedFormatException {
        if (content == null) {
            throw new UnsupportedFormatException("Empty file");
        }
        String text = content;
        if (!text.isEmpty() && text.charAt(0) == '\uFEFF') {
            text = text.substring(1);
        }
        ParseResult result = new ParseResult();
        String trimmed = text.trim();
        if (trimmed.isEmpty()) {
            throw new UnsupportedFormatException("Empty file");
        }

        JSONObject root = null;
        if (trimmed.charAt(0) == '{') {
            try {
                root = new JSONObject(trimmed);
            } catch (JSONException ignored) {
                root = null;
            }
        }
        if (root != null && root.optJSONArray("records") != null) {
            parseJson(root, result);
        } else if (looksLikeMultilineJson(trimmed)) {
            // 美化排版的多行 JSON：整份解析失败时不能退回逐行解析，
            // 否则会把每一行都误报为“非法 JSON”。
            result.format = "json";
            result.errors.add("文件不是可导入的密码库 JSON（缺少 records 数组）");
        } else {
            parseTxt(text, result);
        }
        return result;
    }

    /** 首行只有 "{" 或 "[" 时，说明是多行 JSON 文档而非 TXT(JSONL) 记录行。 */
    private static boolean looksLikeMultilineJson(String trimmed) {
        int lineEnd = trimmed.indexOf('\n');
        String firstLine = (lineEnd < 0 ? trimmed : trimmed.substring(0, lineEnd)).trim();
        return "{".equals(firstLine) || "[".equals(firstLine);
    }

    private static void parseJson(JSONObject root, ParseResult result) throws UnsupportedFormatException {
        result.format = "json";
        result.version = root.optInt("version", 1);
        checkVersion(result.version);
        result.encryptionMeta = root.optJSONObject("encryption");
        JSONArray array = root.optJSONArray("records");
        for (int i = 0; i < array.length(); i++) {
            JSONObject o = array.optJSONObject(i);
            if (o == null) {
                result.errors.add("第 " + (i + 1) + " 条记录不是对象");
            } else {
                result.rawRecords.add(o);
            }
        }
    }

    private static void parseTxt(String text, ParseResult result) throws UnsupportedFormatException {
        result.format = "txt";
        String[] lines = text.split("\n", -1);
        boolean metaFound = false;
        for (int i = 0; i < lines.length; i++) {
            String line = lines[i].trim();
            if (line.isEmpty()) {
                continue;
            }
            JSONObject o;
            try {
                o = new JSONObject(line);
            } catch (JSONException e) {
                result.errors.add("第 " + (i + 1) + " 行: 非法 JSON");
                continue;
            }
            if (!metaFound && (o.optBoolean("__vault_meta", false)
                    || "vault-txt".equals(o.optString("format", "")))) {
                metaFound = true;
                result.version = o.optInt("version", 1);
                checkVersion(result.version);
                result.encryptionMeta = o.optJSONObject("encryption");
                continue;
            }
            result.rawRecords.add(o);
        }
    }

    private static void checkVersion(int version) throws UnsupportedFormatException {
        if (version > MAX_SUPPORTED_VERSION) {
            throw new UnsupportedFormatException("Unsupported format version " + version);
        }
    }

    private static VaultRecord buildRecord(JSONObject o, byte[] key, int index)
            throws GeneralSecurityException, JSONException, WrongBackupPasswordException {
        VaultRecord record = new VaultRecord();
        String id = o.optString("id", "");
        if (id.isEmpty() || id.length() > 128) {
            id = java.util.UUID.randomUUID().toString();
        }
        record.id = id;

        for (String field : STRING_FIELDS) {
            String value = readStringField(o, field, id, key);
            setField(record, field, value);
        }

        Object tags = o.opt("tags");
        if (ExportCrypto.isEnvelope(tags)) {
            String decrypted = decryptEnvelope((JSONObject) tags, key, id, "tags");
            record.tags = parseTags(decrypted);
        } else {
            record.tags = parseTags(tags);
        }

        JSONArray custom = o.optJSONArray("customFields");
        if (custom != null) {
            for (int i = 0; i < custom.length(); i++) {
                JSONObject fo = custom.optJSONObject(i);
                if (fo == null) {
                    continue;
                }
                CustomField f = new CustomField();
                String cfId = fo.optString("id", "");
                if (cfId.isEmpty()) {
                    cfId = java.util.UUID.randomUUID().toString();
                }
                f.id = cfId;
                f.name = fo.optString("name", "");
                f.type = fo.optString("type", CustomField.TYPE_TEXT);
                Object value = fo.opt("value");
                if (ExportCrypto.isEnvelope(value)) {
                    f.value = decryptEnvelope((JSONObject) value, key, id, "cf." + cfId);
                    f.encryptOnExport = true;
                } else {
                    f.value = value == null || value == JSONObject.NULL ? "" : String.valueOf(value);
                }
                if (!f.name.isEmpty() || !f.value.isEmpty()) {
                    record.customFields.add(f);
                }
            }
        }

        long now = System.currentTimeMillis();
        record.createdAt = o.optLong("createdAt", now);
        record.updatedAt = o.optLong("updatedAt", record.createdAt);
        return record;
    }

    private static String readStringField(JSONObject o, String field, String id, byte[] key)
            throws GeneralSecurityException, JSONException, WrongBackupPasswordException {
        Object value = o.opt(field);
        if (value == null || value == JSONObject.NULL) {
            return "";
        }
        if (ExportCrypto.isEnvelope(value)) {
            return decryptEnvelope((JSONObject) value, key, id, field);
        }
        return String.valueOf(value);
    }

    private static String decryptEnvelope(JSONObject envelope, byte[] key, String id, String field)
            throws GeneralSecurityException, WrongBackupPasswordException {
        if (key == null) {
            throw new WrongBackupPasswordException();
        }
        try {
            return ExportCrypto.decryptField(key, id, field, envelope);
        } catch (JSONException e) {
            throw new GeneralSecurityException("Malformed encrypted field", e);
        }
    }

    private static List<String> parseTags(Object raw) {
        List<String> tags = new ArrayList<>();
        if (raw instanceof JSONArray) {
            JSONArray arr = (JSONArray) raw;
            for (int i = 0; i < arr.length(); i++) {
                String t = arr.optString(i, "").trim();
                if (!t.isEmpty()) {
                    tags.add(t);
                }
            }
        } else if (raw instanceof String) {
            for (String t : ((String) raw).split("[,，\\n]")) {
                if (!t.trim().isEmpty()) {
                    tags.add(t.trim());
                }
            }
        }
        return tags;
    }

    private static void setField(VaultRecord r, String field, String value) {
        switch (field) {
            case "name":
                r.name = value;
                break;
            case "category":
                r.category = value;
                break;
            case "app":
                r.app = value;
                break;
            case "website":
                r.website = value;
                break;
            case "username":
                r.username = value;
                break;
            case "password":
                r.password = value;
                break;
            case "secret":
                r.secret = value;
                break;
            case "phone":
                r.phone = value;
                break;
            case "email":
                r.email = value;
                break;
            case "recoveryEmail":
                r.recoveryEmail = value;
                break;
            case "recoveryPhone":
                r.recoveryPhone = value;
                break;
            case "securityQuestion":
                r.securityQuestion = value;
                break;
            case "securityAnswer":
                r.securityAnswer = value;
                break;
            case "twoFactor":
                r.twoFactor = value;
                break;
            case "twoFactorSecret":
                r.twoFactorSecret = value;
                break;
            case "twoFactorRecovery":
                r.twoFactorRecovery = value;
                break;
            case "status":
                r.status = VaultRecord.STATUS_DELETED.equals(value)
                        ? VaultRecord.STATUS_DELETED : VaultRecord.STATUS_NORMAL;
                break;
            case "registeredAt":
                r.registeredAt = value;
                break;
            case "notes":
                r.notes = value;
                break;
            default:
                break;
        }
    }
}
