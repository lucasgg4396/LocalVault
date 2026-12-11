package com.localvault.model;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * 密码记录。所有字段可空（名称在 UI 层要求必填）。
 * phone/email 等字段允许用换行或逗号保存多个值。
 */
public final class VaultRecord {

    public String id;
    public String category;
    public String name;
    public String app;
    public String website;
    public String username;
    public String password;
    public String phone;
    public String email;
    public String recoveryEmail;
    public String recoveryPhone;
    public String securityQuestion;
    public String securityAnswer;
    public String notes;
    public List<String> tags;
    public List<CustomField> customFields;
    public long createdAt;
    public long updatedAt;

    public VaultRecord() {
        long now = System.currentTimeMillis();
        this.id = UUID.randomUUID().toString();
        this.category = "";
        this.name = "";
        this.app = "";
        this.website = "";
        this.username = "";
        this.password = "";
        this.phone = "";
        this.email = "";
        this.recoveryEmail = "";
        this.recoveryPhone = "";
        this.securityQuestion = "";
        this.securityAnswer = "";
        this.notes = "";
        this.tags = new ArrayList<>();
        this.customFields = new ArrayList<>();
        this.createdAt = now;
        this.updatedAt = now;
    }

    public String displayName() {
        if (name != null && !name.trim().isEmpty()) {
            return name.trim();
        }
        if (website != null && !website.trim().isEmpty()) {
            return website.trim();
        }
        if (username != null && !username.trim().isEmpty()) {
            return username.trim();
        }
        return "未命名记录";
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
        if (username != null && !username.trim().isEmpty()) {
            return username.trim();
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
        r.name = name;
        r.app = app;
        r.website = website;
        r.username = username;
        r.password = password;
        r.phone = phone;
        r.email = email;
        r.recoveryEmail = recoveryEmail;
        r.recoveryPhone = recoveryPhone;
        r.securityQuestion = securityQuestion;
        r.securityAnswer = securityAnswer;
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
