package com.localvault.codec;

import com.localvault.model.CustomField;
import com.localvault.model.VaultRecord;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/**
 * 记录 <-> JSON 编解码（明文结构）。
 * 数据库存储时整条 JSON 会被加密；导出层会在本结构之上替换敏感字段。
 */
public final class RecordCodec {

    public static final String K_ID = "id";
    public static final String K_CATEGORY = "category";
    public static final String K_TOPIC = "topic";
    public static final String K_APP = "app";
    public static final String K_WEBSITE = "website";
    public static final String K_LOGIN_NAME = "loginName";
    public static final String K_PASSWORD = "password";
    public static final String K_SECRET = "secret";
    public static final String K_PHONE = "phone";
    public static final String K_EMAIL = "email";
    public static final String K_RECOVERY_EMAIL = "recoveryEmail";
    public static final String K_RECOVERY_PHONE = "recoveryPhone";
    public static final String K_SECURITY_QUESTION = "securityQuestion";
    public static final String K_SECURITY_ANSWER = "securityAnswer";
    public static final String K_TWO_FACTOR = "twoFactor";
    public static final String K_TWO_FACTOR_SECRET = "twoFactorSecret";
    public static final String K_TWO_FACTOR_RECOVERY = "twoFactorRecovery";
    public static final String K_STATUS = "status";
    public static final String K_REGISTERED_AT = "registeredAt";
    public static final String K_NOTES = "notes";
    public static final String K_TAGS = "tags";
    public static final String K_CUSTOM_FIELDS = "customFields";
    public static final String K_CREATED_AT = "createdAt";
    public static final String K_UPDATED_AT = "updatedAt";

    private RecordCodec() {
    }

    public static String toJsonString(VaultRecord r) throws JSONException {
        return toJson(r).toString();
    }

    public static JSONObject toJson(VaultRecord r) throws JSONException {
        JSONObject o = new JSONObject();
        o.put(K_ID, r.id);
        putIfNotEmpty(o, K_TOPIC, r.topic);
        putIfNotEmpty(o, K_CATEGORY, r.category);
        putIfNotEmpty(o, K_APP, r.app);
        putIfNotEmpty(o, K_WEBSITE, r.website);
        putIfNotEmpty(o, K_LOGIN_NAME, r.loginName);
        putIfNotEmpty(o, K_PASSWORD, r.password);
        putIfNotEmpty(o, K_SECRET, r.secret);
        putIfNotEmpty(o, K_PHONE, r.phone);
        putIfNotEmpty(o, K_EMAIL, r.email);
        putIfNotEmpty(o, K_RECOVERY_EMAIL, r.recoveryEmail);
        putIfNotEmpty(o, K_RECOVERY_PHONE, r.recoveryPhone);
        putIfNotEmpty(o, K_SECURITY_QUESTION, r.securityQuestion);
        putIfNotEmpty(o, K_SECURITY_ANSWER, r.securityAnswer);
        putIfNotEmpty(o, K_TWO_FACTOR, r.twoFactor);
        putIfNotEmpty(o, K_TWO_FACTOR_SECRET, r.twoFactorSecret);
        putIfNotEmpty(o, K_TWO_FACTOR_RECOVERY, r.twoFactorRecovery);
        if (r.status != null && !r.status.isEmpty() && !VaultRecord.STATUS_NORMAL.equals(r.status)) {
            o.put(K_STATUS, r.status);
        }
        putIfNotEmpty(o, K_REGISTERED_AT, r.registeredAt);
        putIfNotEmpty(o, K_NOTES, r.notes);
        if (r.tags != null && !r.tags.isEmpty()) {
            JSONArray tags = new JSONArray();
            for (String tag : r.tags) {
                if (tag != null && !tag.trim().isEmpty()) {
                    tags.put(tag.trim());
                }
            }
            if (tags.length() > 0) {
                o.put(K_TAGS, tags);
            }
        }
        if (r.customFields != null && !r.customFields.isEmpty()) {
            JSONArray fields = new JSONArray();
            for (CustomField f : r.customFields) {
                JSONObject fo = new JSONObject();
                fo.put("id", f.id);
                fo.put("name", f.name == null ? "" : f.name);
                fo.put("value", f.value == null ? "" : f.value);
                fo.put("type", f.type == null ? CustomField.TYPE_TEXT : f.type);
                if (!f.encryptOnExport) {
                    fo.put("enc", false);
                }
                fields.put(fo);
            }
            o.put(K_CUSTOM_FIELDS, fields);
        }
        o.put(K_CREATED_AT, r.createdAt);
        o.put(K_UPDATED_AT, r.updatedAt);
        return o;
    }

    public static VaultRecord fromJson(JSONObject o) throws JSONException {
        VaultRecord r = new VaultRecord();
        String id = o.optString(K_ID, "");
        if (!id.isEmpty()) {
            r.id = id;
        }
        r.topic = o.optString(K_TOPIC, "");
        r.category = o.optString(K_CATEGORY, "");
        r.app = o.optString(K_APP, "");
        r.website = o.optString(K_WEBSITE, "");
        r.loginName = o.optString(K_LOGIN_NAME, "");
        r.password = o.optString(K_PASSWORD, "");
        r.secret = o.optString(K_SECRET, "");
        r.phone = o.optString(K_PHONE, "");
        r.email = o.optString(K_EMAIL, "");
        r.recoveryEmail = o.optString(K_RECOVERY_EMAIL, "");
        r.recoveryPhone = o.optString(K_RECOVERY_PHONE, "");
        r.securityQuestion = o.optString(K_SECURITY_QUESTION, "");
        r.securityAnswer = o.optString(K_SECURITY_ANSWER, "");
        r.twoFactor = o.optString(K_TWO_FACTOR, "");
        r.twoFactorSecret = o.optString(K_TWO_FACTOR_SECRET, "");
        r.twoFactorRecovery = o.optString(K_TWO_FACTOR_RECOVERY, "");
        String status = o.optString(K_STATUS, VaultRecord.STATUS_NORMAL);
        r.status = VaultRecord.STATUS_DELETED.equals(status)
                ? VaultRecord.STATUS_DELETED : VaultRecord.STATUS_NORMAL;
        r.registeredAt = o.optString(K_REGISTERED_AT, "");
        r.notes = o.optString(K_NOTES, "");
        r.tags = parseTags(o.opt(K_TAGS));
        r.customFields = parseCustomFields(o.optJSONArray(K_CUSTOM_FIELDS));
        long now = System.currentTimeMillis();
        r.createdAt = o.optLong(K_CREATED_AT, now);
        r.updatedAt = o.optLong(K_UPDATED_AT, r.createdAt);
        return r;
    }

    private static void putIfNotEmpty(JSONObject o, String key, String value) throws JSONException {
        if (value != null && !value.isEmpty()) {
            o.put(key, value);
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
            for (String t : ((String) raw).split("[,，]")) {
                if (!t.trim().isEmpty()) {
                    tags.add(t.trim());
                }
            }
        }
        return tags;
    }

    private static List<CustomField> parseCustomFields(JSONArray arr) {
        List<CustomField> fields = new ArrayList<>();
        if (arr == null) {
            return fields;
        }
        for (int i = 0; i < arr.length(); i++) {
            JSONObject fo = arr.optJSONObject(i);
            if (fo == null) {
                continue;
            }
            CustomField f = new CustomField();
            String id = fo.optString("id", "");
            if (!id.isEmpty()) {
                f.id = id;
            }
            f.name = fo.optString("name", "");
            f.value = fo.optString("value", "");
            f.type = fo.optString("type", CustomField.TYPE_TEXT);
            f.encryptOnExport = fo.optBoolean("enc", true);
            if (f.name.isEmpty() && f.value.isEmpty()) {
                continue;
            }
            fields.add(f);
        }
        return fields;
    }
}
