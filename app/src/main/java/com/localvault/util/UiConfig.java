package com.localvault.util;

import android.content.Context;
import android.content.res.Configuration;
import android.content.res.Resources;
import android.os.LocaleList;

import com.localvault.settings.Settings;

import java.util.Locale;

/**
 * 全局外观（深浅色）与语言配置的应用入口。
 *
 * <p>不依赖 AppCompat / androidx，仅通过 {@link Context#createConfigurationContext}
 * 在每个 Activity 挂载前覆盖 {@link Configuration} 的 uiMode（深浅色）与 locale（语言），
 * 从而让 values / values-night 与 values / values-en 资源按用户选择全局生效。
 * 系统默认（跟随系统）时不覆盖，交由系统配置决定。
 */
public final class UiConfig {

    private UiConfig() {
    }

    /** 按当前设置包裹上下文：覆盖深浅色与语言。跟随系统时保持系统原值。 */
    public static Context wrap(Context base) {
        Settings settings = new Settings(base);
        Configuration config = new Configuration(base.getResources().getConfiguration());

        // 深浅色
        int night = config.uiMode & Configuration.UI_MODE_NIGHT_MASK;
        switch (settings.getThemeMode()) {
            case Settings.THEME_LIGHT:
                night = Configuration.UI_MODE_NIGHT_NO;
                break;
            case Settings.THEME_DARK:
                night = Configuration.UI_MODE_NIGHT_YES;
                break;
            default:
                // THEME_SYSTEM：保持系统当前的 night 配置，不修改
                break;
        }
        config.uiMode = (config.uiMode & ~Configuration.UI_MODE_NIGHT_MASK) | night;

        // 语言
        Locale locale = null;
        String language = settings.getLanguage();
        if (Settings.LANG_ZH.equals(language)) {
            locale = Locale.SIMPLIFIED_CHINESE;
        } else if (Settings.LANG_EN.equals(language)) {
            locale = Locale.ENGLISH;
        }
        if (locale != null) {
            config.setLocale(locale);
            Locale.setDefault(locale);
        } else {
            // 跟随系统：把进程默认 Locale 恢复为系统 Locale，避免上一次选择残留
            Locale system = systemLocale();
            if (system != null) {
                Locale.setDefault(system);
            }
        }

        return base.createConfigurationContext(config);
    }

    private static Locale systemLocale() {
        LocaleList locales = Resources.getSystem().getConfiguration().getLocales();
        return (locales == null || locales.isEmpty()) ? null : locales.get(0);
    }
}
