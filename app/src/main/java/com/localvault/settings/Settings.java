package com.localvault.settings;

import android.content.Context;
import android.content.SharedPreferences;

/** 应用设置（仅非敏感配置）。 */
public final class Settings {

    private static final String PREF = "vault_settings";

    public static final String KEY_AUTO_LOCK_SECONDS = "auto_lock_seconds";
    public static final String KEY_CLIPBOARD_SECONDS = "clipboard_seconds";
    public static final String KEY_CLIPBOARD_REVEAL = "clipboard_reveal";
    public static final String KEY_SCREENSHOT_PROTECTION = "screenshot_protection";
    public static final String KEY_BIOMETRIC_ENABLED = "biometric_enabled";
    public static final String KEY_FIELD_POLICY = "field_policy";
    public static final String KEY_GENERATOR_LENGTH = "generator_length";
    public static final String KEY_THEME_MODE = "theme_mode";
    public static final String KEY_LANGUAGE = "language";
    /** 仍在使用内置默认密码（用户尚未设置自己的主密码）。 */
    public static final String KEY_DEFAULT_PASSWORD_MODE = "default_password_mode";
    /** 导出目录（SAF 目录树 URI），为空表示使用默认的 Download/LocalVault。 */
    public static final String KEY_EXPORT_TREE_URI = "export_tree_uri";
    public static final String KEY_EXPORT_DIR_NAME = "export_dir_name";

    /** 立即锁定（切到后台即锁）。 */
    public static final int AUTO_LOCK_IMMEDIATE = 0;
    /** 不自动锁定（仍可手动锁定）。 */
    public static final int AUTO_LOCK_NEVER = -1;

    /** 外观：跟随系统。 */
    public static final int THEME_SYSTEM = 0;
    /** 外观：浅色。 */
    public static final int THEME_LIGHT = 1;
    /** 外观：深色。 */
    public static final int THEME_DARK = 2;

    /** 语言：跟随系统。 */
    public static final String LANG_SYSTEM = "system";
    /** 语言：简体中文。 */
    public static final String LANG_ZH = "zh";
    /** 语言：English。 */
    public static final String LANG_EN = "en";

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

    /** 剪贴板页的显影开关，记住上次状态，避免每次都手动打开。 */
    public boolean isClipboardRevealEnabled() {
        return prefs.getBoolean(KEY_CLIPBOARD_REVEAL, false);
    }

    public void setClipboardRevealEnabled(boolean enabled) {
        prefs.edit().putBoolean(KEY_CLIPBOARD_REVEAL, enabled).apply();
    }

    public boolean isScreenshotProtectionEnabled() {
        // 默认关闭：避免开箱即用的截图/投屏受阻，需要时可在设置页手动开启
        return prefs.getBoolean(KEY_SCREENSHOT_PROTECTION, false);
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

    /** 外观主题：THEME_SYSTEM / THEME_LIGHT / THEME_DARK。 */
    public int getThemeMode() {
        return prefs.getInt(KEY_THEME_MODE, THEME_SYSTEM);
    }

    public void setThemeMode(int mode) {
        prefs.edit().putInt(KEY_THEME_MODE, mode).apply();
    }

    /** 是否仍在使用内置默认密码：为 true 时启动直接进入，不要求输入密码。 */
    public boolean isDefaultPasswordMode() {
        return prefs.getBoolean(KEY_DEFAULT_PASSWORD_MODE, false);
    }

    public void setDefaultPasswordMode(boolean value) {
        prefs.edit().putBoolean(KEY_DEFAULT_PASSWORD_MODE, value).apply();
    }

    /** 自定义导出目录的目录树 URI；返回 null 表示使用默认目录。 */
    public String getExportTreeUri() {
        return prefs.getString(KEY_EXPORT_TREE_URI, null);
    }

    /** 自定义导出目录的展示名；返回 null 表示使用默认目录。 */
    public String getExportDirName() {
        return prefs.getString(KEY_EXPORT_DIR_NAME, null);
    }

    public void setExportTree(String uri, String name) {
        prefs.edit()
                .putString(KEY_EXPORT_TREE_URI, uri)
                .putString(KEY_EXPORT_DIR_NAME, name)
                .apply();
    }

    public void clearExportTree() {
        prefs.edit()
                .remove(KEY_EXPORT_TREE_URI)
                .remove(KEY_EXPORT_DIR_NAME)
                .apply();
    }

    /** 应用语言：LANG_SYSTEM / LANG_ZH / LANG_EN。 */
    public String getLanguage() {
        return prefs.getString(KEY_LANGUAGE, LANG_SYSTEM);
    }

    public void setLanguage(String language) {
        prefs.edit().putString(KEY_LANGUAGE, language).apply();
    }
}
