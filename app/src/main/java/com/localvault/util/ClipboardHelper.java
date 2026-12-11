package com.localvault.util;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipDescription;
import android.content.ClipboardManager;
import android.content.Context;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.PersistableBundle;

/**
 * 剪贴板工具：
 * - Android 13+ 标记内容为敏感，避免系统悬浮预览；
 * - 到期后仅当剪贴板内容仍是本应用写入的内容时才清空。
 */
public final class ClipboardHelper {

    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    private ClipboardHelper() {
    }

    public static void copySensitive(final Context context, final String label, final String value,
                                     int clearAfterSeconds) {
        if (value == null || value.isEmpty()) {
            return;
        }
        final ClipboardManager cm = (ClipboardManager) context.getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm == null) {
            return;
        }
        ClipData clip = ClipData.newPlainText(label, value);
        if (Build.VERSION.SDK_INT >= 33) {
            ClipDescription description = clip.getDescription();
            PersistableBundle extras = new PersistableBundle();
            extras.putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true);
            description.setExtras(extras);
            clip = new ClipData(description, new ClipData.Item(value));
        }
        cm.setPrimaryClip(clip);
        UiUtil.toast(context, com.localvault.R.string.copied);

        if (clearAfterSeconds > 0) {
            MAIN.postDelayed(new Runnable() {
                @Override
                public void run() {
                    clearIfUnchanged(cm, value);
                }
            }, clearAfterSeconds * 1000L);
        }
    }

    private static void clearIfUnchanged(ClipboardManager cm, String expected) {
        if (!cm.hasPrimaryClip()) {
            return;
        }
        ClipData current = cm.getPrimaryClip();
        if (current == null || current.getItemCount() == 0) {
            return;
        }
        CharSequence text = current.getItemAt(0).getText();
        if (text == null || !expected.contentEquals(text)) {
            // 已被其他应用修改，绝不清理他人内容。
            return;
        }
        if (Build.VERSION.SDK_INT >= 28) {
            cm.clearPrimaryClip();
        } else {
            cm.setPrimaryClip(ClipData.newPlainText("", ""));
        }
    }

    /** 供界面在 Activity 销毁时使用（可选）。 */
    public static void copy(Activity activity, String label, String value, int seconds) {
        copySensitive(activity, label, value, seconds);
    }
}
