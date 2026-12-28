package com.localvault;

import android.app.Activity;
import android.app.Application;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;

import com.localvault.repository.VaultRepository;
import com.localvault.settings.Settings;

import java.util.concurrent.atomic.AtomicInteger;

/**
 * 应用入口：持有会话仓库、设置，并实现后台自动锁定。
 */
public class VaultApp extends Application implements Application.ActivityLifecycleCallbacks {

    private static VaultApp sInstance;

    private VaultRepository repository;
    private Settings settings;

    private final AtomicInteger startedActivities = new AtomicInteger(0);
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable autoLockRunnable = new Runnable() {
        @Override
        public void run() {
            if (startedActivities.get() == 0 && repository != null && repository.isUnlocked()) {
                repository.lock();
            }
        }
    };

    public static VaultApp get() {
        return sInstance;
    }

    public VaultRepository repository() {
        return repository;
    }

    public Settings settings() {
        return settings;
    }

    @Override
    public void onCreate() {
        super.onCreate();
        sInstance = this;
        repository = new VaultRepository(this);
        settings = new Settings(this);
        registerActivityLifecycleCallbacks(this);
    }

    private void scheduleAutoLock() {
        handler.removeCallbacks(autoLockRunnable);
        // 默认密码模式：解锁无需输入，自动锁定只会让每次回到前台都重算一次 KDF，
        // 并把任务栈重置回主页，因此不启用。
        if (settings.isDefaultPasswordMode()) {
            return;
        }
        int seconds = settings.getAutoLockSeconds();
        if (seconds == Settings.AUTO_LOCK_NEVER) {
            return;
        }
        if (seconds == Settings.AUTO_LOCK_IMMEDIATE) {
            handler.post(autoLockRunnable);
        } else {
            handler.postDelayed(autoLockRunnable, seconds * 1000L);
        }
    }

    @Override
    public void onActivityStarted(Activity activity) {
        startedActivities.incrementAndGet();
        handler.removeCallbacks(autoLockRunnable);
    }

    @Override
    public void onActivityStopped(Activity activity) {
        if (startedActivities.decrementAndGet() == 0) {
            scheduleAutoLock();
        }
    }

    @Override
    public void onActivityCreated(Activity activity, Bundle savedInstanceState) {
    }

    @Override
    public void onActivityResumed(Activity activity) {
    }

    @Override
    public void onActivityPaused(Activity activity) {
    }

    @Override
    public void onActivitySaveInstanceState(Activity activity, Bundle outState) {
    }

    @Override
    public void onActivityDestroyed(Activity activity) {
    }
}
