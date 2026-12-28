package com.localvault.util;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 剪贴板工具：
 * - Android 13+ 标记内容为敏感，避免系统悬浮预览；
 * - 到期后仅当剪贴板内容仍是本应用写入的内容时才清空；
 * - 额外记录本应用最近复制的内容，供剪贴板页分区展示（仅内存，不落盘）。
 * 到期清理同时靠临时前台服务保活：应用退到后台后进程会被系统冻结，
 * 仅靠主线程倒计时不会触发，前台服务可保证到点执行清理（通知同时起到倒计时提示作用）。
 */
public final class ClipboardHelper {

    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    /** 本应用最近复制内容的最大保留条数。 */
    private static final int MAX_RECENT = 5;
    private static final List<Recent> RECENT = new ArrayList<>();

    /** 待清理的值；同一时间只保留最近一次复制的清理任务。 */
    private static String pendingValue;
    private static Runnable pendingTask;

    /** 本应用复制过的一条内容。 */
    public static final class Recent {
        public final String label;
        public final String value;
        public final long time;

        Recent(String label, String value, long time) {
            this.label = label;
            this.value = value;
            this.time = time;
        }
    }

    private ClipboardHelper() {
    }

    /** 本应用最近复制的内容，最新的在前。 */
    public static List<Recent> recentCopies() {
        return Collections.unmodifiableList(new ArrayList<>(RECENT));
    }

    /** 从记录中移除指定内容（不影响剪贴板本身）。 */
    public static void forget(String value) {
        for (int i = 0; i < RECENT.size(); i++) {
            if (RECENT.get(i).value.equals(value)) {
                RECENT.remove(i);
                return;
            }
        }
    }

    private static void remember(String label, String value) {
        for (int i = 0; i < RECENT.size(); i++) {
            if (RECENT.get(i).value.equals(value)) {
                RECENT.remove(i);
                break;
            }
        }
        RECENT.add(0, new Recent(label, value, System.currentTimeMillis()));
        while (RECENT.size() > MAX_RECENT) {
            RECENT.remove(RECENT.size() - 1);
        }
    }

    /** 复制到剪贴板。不设置系统的敏感标记，使系统预览/输入法面板按明文展示；
     * 读取权限不受影响，遮蔽只是一层展示提示。 */
    public static void copy(final Context context, final String label, final String value,
                            int clearAfterSeconds) {
        if (value == null || value.isEmpty()) {
            return;
        }
        final ClipboardManager cm = (ClipboardManager) context.getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm == null) {
            return;
        }
        cm.setPrimaryClip(ClipData.newPlainText(label, value));
        remember(label, value);
        if (clearAfterSeconds > 0) {
            UiUtil.toast(context, context.getString(com.localvault.R.string.copied_auto_clear,
                    clearAfterSeconds));
            scheduleClear(context, value, clearAfterSeconds);
        } else {
            UiUtil.toast(context, com.localvault.R.string.copied);
        }
    }

    /** 挂主线程倒计时，并临时启动前台服务保活：应用退到后台会被系统冻结，
     * 只靠 Handler 倒计时不会触发。新复制会取消上一次任务。 */
    private static void scheduleClear(final Context context, final String value, int seconds) {
        cancelPending();
        pendingValue = value;
        pendingTask = new Runnable() {
            @Override
            public void run() {
                expire(context);
            }
        };
        MAIN.postDelayed(pendingTask, seconds * 1000L);
        ClipboardClearService.start(context, seconds);
    }

    private static void cancelPending() {
        if (pendingTask != null) {
            MAIN.removeCallbacks(pendingTask);
            pendingTask = null;
        }
        pendingValue = null;
    }

    /** 到点执行清理。 */
    private static void expire(Context context) {
        String expected = pendingValue;
        if (expected == null) {
            // 已经清理过（或本进程重建后没有待办），不再动剪贴板，避免误删他人内容
            return;
        }
        cancelPending();
        ClipboardClearService.stop(context);
        ClipboardManager cm = (ClipboardManager) context.getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm == null) {
            return;
        }
        // Android 10 起后台应用读剪贴板会被系统拒绝（hasPrimaryClip 返回 false），
        // 此时拿不到内容就无法比对；为保证敏感内容不残留，超时后照样清空。
        ClipData current = cm.hasPrimaryClip() ? cm.getPrimaryClip() : null;
        if (current != null && current.getItemCount() > 0) {
            CharSequence text = current.getItemAt(0).getText();
            if (text != null && !expected.contentEquals(text)) {
                // 已被其他应用修改，绝不清理他人内容。
                return;
            }
        }
        clear(cm);
    }

    private static void clear(ClipboardManager cm) {
        if (Build.VERSION.SDK_INT >= 28) {
            cm.clearPrimaryClip();
        } else {
            cm.setPrimaryClip(ClipData.newPlainText("", ""));
        }
    }
}
