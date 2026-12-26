package com.localvault.ui;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.FrameLayout;

import com.localvault.R;
import com.localvault.VaultApp;
import com.localvault.settings.Settings;
import com.localvault.ui.unlock.UnlockActivity;
import com.localvault.util.UiConfig;

import java.util.Objects;

/**
 * 所有业务页面的基类：
 * 1. 在挂载前按设置应用外观（深浅色）与语言；
 * 2. 根据设置启用 FLAG_SECURE 防截屏；
 * 3. 标题栏底部叠加 1dp 分隔线（标题栏与页面同色，靠这条线区分层次）；
 * 4. 页面恢复时若外观/语言设置已变化，则重建页面使新配置全局生效；
 * 5. 页面恢复时若密码库已锁定，则跳转解锁页。
 */
public abstract class BaseActivity extends Activity {

    private static final String TAG_ACTION_BAR_DIVIDER = "action_bar_divider";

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
        if (getActionBar() != null) {
            addActionBarDivider();
        }
    }

    /** 标题栏底部画 1dp 分隔线：标题栏与页面同色，靠这条线区分层次。 */
    private void addActionBarDivider() {
        ViewGroup container = findActionBarContainer(getWindow().getDecorView());
        if (container == null || container.findViewWithTag(TAG_ACTION_BAR_DIVIDER) != null) {
            return;
        }
        View divider = new View(this);
        divider.setTag(TAG_ACTION_BAR_DIVIDER);
        divider.setBackgroundColor(getColor(R.color.divider_strong));
        int height = Math.max(1, Math.round(getResources().getDisplayMetrics().density * 0.5f));
        FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, height);
        params.gravity = Gravity.BOTTOM;
        container.addView(divider, params);
    }

    private static ViewGroup findActionBarContainer(View view) {
        if (!(view instanceof ViewGroup)) {
            return null;
        }
        ViewGroup group = (ViewGroup) view;
        if (group.getClass().getName().endsWith("ActionBarContainer")) {
            return group;
        }
        for (int i = 0; i < group.getChildCount(); i++) {
            ViewGroup result = findActionBarContainer(group.getChildAt(i));
            if (result != null) {
                return result;
            }
        }
        return null;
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
            // 锁定时直接重置任务栈到解锁页：避免把已锁定的旧页面留在返回栈里，
            // 否则从解锁页按返回会又回到旧页面，旧页面再跳解锁页形成来回循环。
            Intent intent = new Intent(this, UnlockActivity.class);
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
            startActivity(intent);
            finish();
        }
    }
}
