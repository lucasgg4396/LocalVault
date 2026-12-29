package com.localvault.settings;

import org.json.JSONException;
import org.json.JSONObject;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 导出时的字段级加密策略。仅影响导出文件，不影响本地数据库（本地始终整条加密）。
 */
public final class FieldPolicy {

    public static final String F_TOPIC = "topic";
    public static final String F_APP = "app";
    public static final String F_WEBSITE = "website";
    public static final String F_LOGIN_NAME = "loginName";
    public static final String F_PASSWORD = "password";
    public static final String F_SECRET = "secret";
    public static final String F_PHONE = "phone";
    public static final String F_EMAIL = "email";
    public static final String F_RECOVERY_EMAIL = "recoveryEmail";
    public static final String F_RECOVERY_PHONE = "recoveryPhone";
    public static final String F_SECURITY_QUESTION = "securityQuestion";
    public static final String F_SECURITY_ANSWER = "securityAnswer";
    public static final String F_TWO_FACTOR = "twoFactor";
    public static final String F_TWO_FACTOR_SECRET = "twoFactorSecret";
    public static final String F_TWO_FACTOR_RECOVERY = "twoFactorRecovery";
    public static final String F_STATUS = "status";
    public static final String F_REGISTERED_AT = "registeredAt";
    public static final String F_NOTES = "notes";
    public static final String F_TAGS = "tags";

    /** 展示顺序。 */
    public static final String[] ALL_FIELDS = {
            F_TOPIC, F_APP, F_WEBSITE, F_LOGIN_NAME, F_PASSWORD, F_SECRET, F_PHONE, F_EMAIL,
            F_RECOVERY_EMAIL, F_RECOVERY_PHONE, F_SECURITY_QUESTION, F_SECURITY_ANSWER,
            F_TWO_FACTOR, F_TWO_FACTOR_SECRET, F_TWO_FACTOR_RECOVERY, F_STATUS,
            F_REGISTERED_AT, F_NOTES, F_TAGS
    };

    private final Map<String, Boolean> encrypted = new LinkedHashMap<>();

    public static FieldPolicy defaults() {
        FieldPolicy p = new FieldPolicy();
        p.setEncrypted(F_TOPIC, false);
        p.setEncrypted(F_APP, false);
        p.setEncrypted(F_WEBSITE, false);
        p.setEncrypted(F_LOGIN_NAME, false);
        p.setEncrypted(F_PASSWORD, true);
        p.setEncrypted(F_SECRET, true);
        p.setEncrypted(F_PHONE, true);
        p.setEncrypted(F_EMAIL, true);
        p.setEncrypted(F_RECOVERY_EMAIL, true);
        p.setEncrypted(F_RECOVERY_PHONE, true);
        p.setEncrypted(F_SECURITY_QUESTION, true);
        p.setEncrypted(F_SECURITY_ANSWER, true);
        p.setEncrypted(F_TWO_FACTOR, true);
        p.setEncrypted(F_TWO_FACTOR_SECRET, true);
        p.setEncrypted(F_TWO_FACTOR_RECOVERY, true);
        p.setEncrypted(F_STATUS, false);
        p.setEncrypted(F_REGISTERED_AT, false);
        p.setEncrypted(F_NOTES, true);
        p.setEncrypted(F_TAGS, false);
        return p;
    }

    public static FieldPolicy allPlaintext() {
        FieldPolicy p = new FieldPolicy();
        for (String f : ALL_FIELDS) {
            p.setEncrypted(f, false);
        }
        return p;
    }

    public static FieldPolicy allSensitiveEncrypted() {
        return defaults();
    }

    public boolean isEncrypted(String field) {
        Boolean v = encrypted.get(field);
        return v != null && v;
    }

    public void setEncrypted(String field, boolean value) {
        encrypted.put(field, value);
    }

    public boolean anyEncrypted() {
        for (Boolean v : encrypted.values()) {
            if (v != null && v) {
                return true;
            }
        }
        return false;
    }

    public String toJson() {
        JSONObject o = new JSONObject();
        try {
            for (Map.Entry<String, Boolean> e : encrypted.entrySet()) {
                o.put(e.getKey(), e.getValue() != null && e.getValue());
            }
        } catch (JSONException ignored) {
            // keys 均为常量，不会发生
        }
        return o.toString();
    }

    public static FieldPolicy fromJson(String json) {
        FieldPolicy p = defaults();
        if (json == null || json.isEmpty()) {
            return p;
        }
        try {
            JSONObject o = new JSONObject(json);
            for (String f : ALL_FIELDS) {
                if (o.has(f)) {
                    p.setEncrypted(f, o.optBoolean(f, p.isEncrypted(f)));
                }
            }
        } catch (JSONException ignored) {
            // 配置损坏时回退到默认安全策略
        }
        return p;
    }

    public FieldPolicy copy() {
        FieldPolicy p = new FieldPolicy();
        p.encrypted.putAll(encrypted);
        return p;
    }
}
