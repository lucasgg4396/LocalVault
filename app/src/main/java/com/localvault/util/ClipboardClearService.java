package com.localvault.util;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;

import com.localvault.R;

/**
 * 剪贴板清理倒计时期间的临时前台服务。
 * 应用退到后台后进程会被系统冻结，主线程倒计时不可靠；前台服务可保持进程可运行，
 * 到点由 {@link ClipboardHelper} 完成清理后立即停止本服务。
 */
public class ClipboardClearService extends Service {

    private static final String EXTRA_SECONDS = "extra_seconds";
    private static final String CHANNEL_ID = "clipboard_clear_v2";
    /** 旧的低优先级渠道：MIUI 会把 LOW 渠道的通知当作静默通知批量延迟显示，改用新渠道。 */
    private static final String OLD_CHANNEL_ID = "clipboard_clear";
    private static final int NOTIFY_ID = 2001;
    /** 清理执行后的兜底自停时间，避免异常情况下通知常驻。 */
    private static final long STOP_GRACE_MS = 3000;

    private final Handler handler = new Handler(Looper.getMainLooper());
    /** 剩余秒数。通知使用系统倒计时计时器渲染，无需每秒 notify。 */
    private int remainSeconds;
    private boolean foregroundShown;

    private final Runnable stopTask = new Runnable() {
        @Override
        public void run() {
            stopSelf();
        }
    };

    public static void start(Context context, int seconds) {
        Intent intent = new Intent(context, ClipboardClearService.class);
        intent.putExtra(EXTRA_SECONDS, seconds);
        if (Build.VERSION.SDK_INT >= 26) {
            context.startForegroundService(intent);
        } else {
            context.startService(intent);
        }
    }

    public static void stop(Context context) {
        context.stopService(new Intent(context, ClipboardClearService.class));
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        int seconds = intent == null ? 0 : intent.getIntExtra(EXTRA_SECONDS, 0);
        remainSeconds = seconds;
        if (foregroundShown) {
            updateNotification();
        } else {
            showNotification();
            foregroundShown = true;
        }
        handler.removeCallbacks(stopTask);
        if (seconds > 0) {
            handler.postDelayed(stopTask, seconds * 1000L + STOP_GRACE_MS);
        }
        return START_NOT_STICKY;
    }

    @Override
    public void onDestroy() {
        handler.removeCallbacks(stopTask);
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    private void showNotification() {
        NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) {
            return;
        }
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel channel = new NotificationChannel(CHANNEL_ID,
                    getString(R.string.clipboard_clear_channel), NotificationManager.IMPORTANCE_DEFAULT);
            channel.setShowBadge(false);
            channel.setSound(null, null);
            channel.enableVibration(false);
            nm.createNotificationChannel(channel);
            nm.deleteNotificationChannel(OLD_CHANNEL_ID);
        }
        Notification notification = buildNotification();
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(NOTIFY_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SHORT_SERVICE);
        } else {
            startForeground(NOTIFY_ID, notification);
        }
    }

    private void updateNotification() {
        NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) {
            return;
        }
        nm.notify(NOTIFY_ID, buildNotification());
    }

    private Notification buildNotification() {
        Notification.Builder builder;
        if (Build.VERSION.SDK_INT >= 26) {
            builder = new Notification.Builder(this, CHANNEL_ID);
        } else {
            builder = new Notification.Builder(this);
        }
        int seconds = Math.max(remainSeconds, 0);
        Notification.Builder b = builder
                .setSmallIcon(R.drawable.ic_lock)
                .setContentTitle(getString(R.string.clipboard_clearing_title))
                .setContentText(getString(R.string.clipboard_clearing_text))
                .setStyle(new Notification.BigTextStyle()
                        .bigText(getString(R.string.clipboard_clearing_big)))
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                // 交给系统渲染倒计时，避免每秒 notify 被系统限流或延迟
                .setWhen(System.currentTimeMillis() + seconds * 1000L);
        if (Build.VERSION.SDK_INT >= 24) {
            b.setUsesChronometer(true).setChronometerCountDown(true);
        }
        return b.build();
    }
}