package com.localvault.ui;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.view.WindowManager;

import com.localvault.VaultApp;
import com.localvault.settings.Settings;
import com.localvault.ui.unlock.UnlockActivity;
import com.localvault.util.UiConfig;

import java.util.Objects;

/**
 * 所有业务页面的基类：
 * 1. 在挂载前按设置应用外观（深浅色）与语言；
 * 2. 根据设置启用 FLAG_SECURE 防截屏；
 * 3. 页面恢复时若外观/语言设置已变化，则重建页面使新配置全局生效；
 * 4. 页面恢复时若密码库已锁定，则跳转解锁页。
 */
public abstract class BaseActivity extends Activity {

    private int createdTheme = Settings.THEME_SYSTEM;
    private String createdLanguage = Settings.LANG_SYSTEM;

    @Override
    protected void attachBaseContext(Context newBase) {
        super.attachBaseContext(UiConfig.wrap(newBase));
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        Settings settings = VaultApp.get().settings();
        createdTheme = settings.getThemeMode();
        createdLanguage = settings.getLanguage();
        super.onCreate(savedInstanceState);
        applyScreenshotProtection();
    }

    protected void applyScreenshotProtection() {
        boolean enabled = VaultApp.get().settings().isScreenshotProtectionEnabled();
        if (enabled) {
            getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        } else {
            getWindow().clearFlags(WindowManager.LayoutParams.FLAG_SECURE);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        applyScreenshotProtection();
        Settings settings = VaultApp.get().settings();
        // 外观/语言在设置页被修改后，已在栈中的页面回到前台时按新配置重建，保证全局生效
        if (settings.getThemeMode() != createdTheme
                || !Objects.equals(settings.getLanguage(), createdLanguage)) {
            recreate();
            return;
        }
        if (!(this instanceof UnlockActivity) && !VaultApp.get().repository().isUnlocked()) {
            Intent intent = new Intent(this, UnlockActivity.class);
            intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            startActivity(intent);
            finish();
        }
    }
}
