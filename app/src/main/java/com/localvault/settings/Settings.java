package com.localvault.settings;

import android.content.Context;
import android.content.SharedPreferences;

/** 应用设置（仅非敏感配置）。 */
public final class Settings {

    private static final String PREF = "vault_settings";

    public static final String KEY_AUTO_LOCK_SECONDS = "auto_lock_seconds";
    public static final String KEY_CLIPBOARD_SECONDS = "clipboard_seconds";
    public static final String KEY_SCREENSHOT_PROTECTION = "screenshot_protection";
    public static final String KEY_BIOMETRIC_ENABLED = "biometric_enabled";
    public static final String KEY_FIELD_POLICY = "field_policy";
    public static final String KEY_GENERATOR_LENGTH = "generator_length";

    /** 立即锁定（切到后台即锁）。 */
    public static final int AUTO_LOCK_IMMEDIATE = 0;
    /** 不自动锁定（仍可手动锁定）。 */
    public static final int AUTO_LOCK_NEVER = -1;

    private static final int DEFAULT_AUTO_LOCK = 60;
    private static final int DEFAULT_CLIPBOARD = 30;
    private static final int DEFAULT_GENERATOR_LENGTH = 20;

    private final SharedPreferences prefs;

    public Settings(Context context) {
        this.prefs = context.getApplicationContext().getSharedPreferences(PREF, Context.MODE_PRIVATE);
    }

    public int getAutoLockSeconds() {
        return prefs.getInt(KEY_AUTO_LOCK_SECONDS, DEFAULT_AUTO_LOCK);
    }

    public void setAutoLockSeconds(int seconds) {
        prefs.edit().putInt(KEY_AUTO_LOCK_SECONDS, seconds).apply();
    }

    public int getClipboardSeconds() {
        return prefs.getInt(KEY_CLIPBOARD_SECONDS, DEFAULT_CLIPBOARD);
    }

    public void setClipboardSeconds(int seconds) {
        prefs.edit().putInt(KEY_CLIPBOARD_SECONDS, seconds).apply();
    }

    public boolean isScreenshotProtectionEnabled() {
        return prefs.getBoolean(KEY_SCREENSHOT_PROTECTION, true);
    }

    public void setScreenshotProtectionEnabled(boolean enabled) {
        prefs.edit().putBoolean(KEY_SCREENSHOT_PROTECTION, enabled).apply();
    }

    public boolean isBiometricEnabled() {
        return prefs.getBoolean(KEY_BIOMETRIC_ENABLED, false);
    }

    public void setBiometricEnabled(boolean enabled) {
        prefs.edit().putBoolean(KEY_BIOMETRIC_ENABLED, enabled).apply();
    }

    public FieldPolicy getFieldPolicy() {
        return FieldPolicy.fromJson(prefs.getString(KEY_FIELD_POLICY, null));
    }

    public void setFieldPolicy(FieldPolicy policy) {
        prefs.edit().putString(KEY_FIELD_POLICY, policy.toJson()).apply();
    }

    /** 密码生成器上次使用的长度。 */
    public int getGeneratorLength() {
        return prefs.getInt(KEY_GENERATOR_LENGTH, DEFAULT_GENERATOR_LENGTH);
    }

    public void setGeneratorLength(int length) {
        prefs.edit().putInt(KEY_GENERATOR_LENGTH, length).apply();
    }
}
