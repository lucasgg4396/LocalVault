package com.localvault.model;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * 密码记录。所有字段可空（名称在 UI 层要求必填）。
 * phone/email 等字段允许用换行或逗号保存多个值。
 */
public final class VaultRecord {

    public static final String STATUS_NORMAL = "normal";
    public static final String STATUS_DELETED = "deleted";

    public String id;
    public String category;
    public String topic;
    public String app;
    public String website;
    public String loginName;
    public String password;
    public String secret;
    public String phone;
    public String email;
    public String recoveryEmail;
    public String recoveryPhone;
    public String securityQuestion;
    public String securityAnswer;
    public String twoFactor;
    public String twoFactorSecret;
    public String twoFactorRecovery;
    public String status;
    public String registeredAt;
    public String notes;
    public List<String> tags;
    public List<CustomField> customFields;
    public long createdAt;
    public long updatedAt;

    public VaultRecord() {
        long now = System.currentTimeMillis();
        this.id = UUID.randomUUID().toString();
        this.category = "";
        this.topic = "";
        this.app = "";
        this.website = "";
        this.loginName = "";
        this.password = "";
        this.secret = "";
        this.phone = "";
        this.email = "";
        this.recoveryEmail = "";
        this.recoveryPhone = "";
        this.securityQuestion = "";
        this.securityAnswer = "";
        this.twoFactor = "";
        this.twoFactorSecret = "";
        this.twoFactorRecovery = "";
        this.status = STATUS_NORMAL;
        this.registeredAt = "";
        this.notes = "";
        this.tags = new ArrayList<>();
        this.customFields = new ArrayList<>();
        this.createdAt = now;
        this.updatedAt = now;
    }

    public String displayName() {
        if (topic != null && !topic.trim().isEmpty()) {
            return topic.trim();
        }
        if (website != null && !website.trim().isEmpty()) {
            return website.trim();
        }
        if (loginName != null && !loginName.trim().isEmpty()) {
            return loginName.trim();
        }
        return "未命名主题";
    }

    /** 列表第二行：App / 网站。 */
    public String subtitle() {
        if (app != null && !app.trim().isEmpty() && website != null && !website.trim().isEmpty()) {
            return app.trim() + " · " + website.trim();
        }
        if (website != null && !website.trim().isEmpty()) {
            return website.trim();
        }
        if (app != null && !app.trim().isEmpty()) {
            return app.trim();
        }
        return "";
    }

    /** 列表第三行：用户名 / 邮箱。 */
    public String accountLine() {
        if (loginName != null && !loginName.trim().isEmpty()) {
            return loginName.trim();
        }
        if (email != null && !email.trim().isEmpty()) {
            return email.trim();
        }
        if (phone != null && !phone.trim().isEmpty()) {
            return phone.trim();
        }
        return "";
    }

    public String tagsJoined() {
        if (tags == null || tags.isEmpty()) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        for (String tag : tags) {
            if (tag == null || tag.trim().isEmpty()) {
                continue;
            }
            if (sb.length() > 0) {
                sb.append(", ");
            }
            sb.append(tag.trim());
        }
        return sb.toString();
    }

    public VaultRecord shallowCopyWithNewId() {
        VaultRecord r = new VaultRecord();
        r.category = category;
        r.topic = topic;
        r.app = app;
        r.website = website;
        r.loginName = loginName;
        r.password = password;
        r.secret = secret;
        r.phone = phone;
        r.email = email;
        r.recoveryEmail = recoveryEmail;
        r.recoveryPhone = recoveryPhone;
        r.securityQuestion = securityQuestion;
        r.securityAnswer = securityAnswer;
        r.twoFactor = twoFactor;
        r.twoFactorSecret = twoFactorSecret;
        r.twoFactorRecovery = twoFactorRecovery;
        r.status = status;
        r.registeredAt = registeredAt;
        r.notes = notes;
        r.tags = new ArrayList<>(tags);
        r.customFields = new ArrayList<>();
        for (CustomField f : customFields) {
            r.customFields.add(f.copy());
        }
        return r;
    }

    public void touch() {
        this.updatedAt = System.currentTimeMillis();
    }
}
