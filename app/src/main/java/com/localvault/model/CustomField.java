package com.localvault.model;

import java.util.UUID;

/** 自定义字段：名称、值、类型，可单独设置导出时是否加密。 */
public final class CustomField {

    public static final String TYPE_TEXT = "text";
    public static final String TYPE_PASSWORD = "password";
    public static final String TYPE_URL = "url";
    public static final String TYPE_EMAIL = "email";
    public static final String TYPE_PHONE = "phone";
    public static final String TYPE_MULTILINE = "multiline";

    public String id;
    public String name;
    public String value;
    public String type;
    public boolean encryptOnExport = true;

    public CustomField() {
        this.id = UUID.randomUUID().toString();
        this.name = "";
        this.value = "";
        this.type = TYPE_TEXT;
    }

    public CustomField(String name, String value, String type) {
        this.id = UUID.randomUUID().toString();
        this.name = name == null ? "" : name;
        this.value = value == null ? "" : value;
        this.type = type == null ? TYPE_TEXT : type;
    }

    public boolean isPassword() {
        return TYPE_PASSWORD.equals(type);
    }

    public CustomField copy() {
        CustomField c = new CustomField();
        c.id = id;
        c.name = name;
        c.value = value;
        c.type = type;
        c.encryptOnExport = encryptOnExport;
        return c;
    }
}
