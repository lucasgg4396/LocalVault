package com.localvault.ui;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.view.WindowManager;

import com.localvault.VaultApp;
import com.localvault.ui.unlock.UnlockActivity;

/**
 * 所有业务页面的基类：
 * 1. 根据设置启用 FLAG_SECURE 防截屏；
 * 2. 页面恢复时若密码库已锁定，则跳转解锁页。
 */
public abstract class BaseActivity extends Activity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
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
        if (!(this instanceof UnlockActivity) && !VaultApp.get().repository().isUnlocked()) {
            Intent intent = new Intent(this, UnlockActivity.class);
            intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            startActivity(intent);
            finish();
        }
    }
}
