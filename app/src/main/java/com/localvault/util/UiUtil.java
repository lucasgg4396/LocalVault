package com.localvault.util;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.graphics.Color;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import com.localvault.R;
import com.localvault.VaultApp;
import com.localvault.settings.Settings;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public final class UiUtil {

    private UiUtil() {
    }

    public static void toast(Context context, int resId) {
        toast(context, context.getString(resId));
    }

    public static void toast(Context context, String text) {
        // 部分机型会把系统 Toast 固定显示在底部，容易被手掌遮挡，
        // 因此前台页面统一改成页面顶部的悬浮提示条。
        if (context instanceof Activity) {
            Activity activity = (Activity) context;
            if (!activity.isFinishing() && !activity.isDestroyed()) {
                showTopBanner(activity, text);
                return;
            }
        }
        Toast.makeText(context.getApplicationContext(), text, Toast.LENGTH_SHORT).show();
    }

    private static final String TAG_TOAST_BANNER = "localvault_toast_banner";
    private static final Handler MAIN_HANDLER = new Handler(Looper.getMainLooper());

    private static void showTopBanner(final Activity activity, String text) {
        View decorView = activity.getWindow().getDecorView();
        if (!(decorView instanceof ViewGroup)) {
            Toast.makeText(activity.getApplicationContext(), text, Toast.LENGTH_SHORT).show();
            return;
        }
        final ViewGroup decor = (ViewGroup) decorView;
        View previous = decor.findViewWithTag(TAG_TOAST_BANNER);
        if (previous != null) {
            decor.removeView(previous);
        }

        final TextView banner = new TextView(activity);
        banner.setText(text);
        banner.setTextColor(Color.WHITE);
        banner.setTextSize(13f);
        banner.setGravity(Gravity.CENTER);
        banner.setMaxLines(3);
        banner.setEllipsize(TextUtils.TruncateAt.END);
        banner.setBackgroundResource(R.drawable.bg_toast_banner);
        banner.setPadding(dp(activity, 16), dp(activity, 10), dp(activity, 16), dp(activity, 10));
        banner.setTag(TAG_TOAST_BANNER);
        banner.setAlpha(0f);
        int maxWidth = Math.round(activity.getResources().getDisplayMetrics().widthPixels * 0.88f);
        banner.setMaxWidth(maxWidth);

        FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT);
        params.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
        params.topMargin = dp(activity, 100);
        decor.addView(banner, params);
        banner.animate().alpha(1f).setDuration(150).start();
        MAIN_HANDLER.postDelayed(new Runnable() {
            @Override
            public void run() {
                if (banner.getParent() != decor) {
                    return;
                }
                banner.animate().alpha(0f).setDuration(200).withEndAction(new Runnable() {
                    @Override
                    public void run() {
                        if (banner.getParent() == decor) {
                            decor.removeView(banner);
                        }
                    }
                }).start();
            }
        }, 1800);
    }

    public static int dp(Context context, int value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }

    public static String formatTime(long millis) {
        if (millis <= 0) {
            return "";
        }
        SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault());
        return sdf.format(new Date(millis));
    }

    public static void confirm(Activity activity, int titleRes, int messageRes,
                              DialogInterface.OnClickListener onConfirm) {
        new AlertDialog.Builder(activity)
                .setTitle(titleRes)
                .setMessage(messageRes)
                .setPositiveButton(android.R.string.ok, onConfirm)
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    public static String mask(String value) {
        if (value == null || value.isEmpty()) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < Math.min(value.length(), 12); i++) {
            sb.append('•');
        }
        return sb.toString();
    }

    /** 密码允许的字符：a-z A-Z 0-9 与 !@#$%^&*()_+={}[];:,?. */
    private static final String PASSWORD_SYMBOLS = "!@#$%^&*()_+={}[];:,?.";

    public static boolean isAllowedPasswordChar(char c) {
        if ((c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z') || (c >= '0' && c <= '9')) {
            return true;
        }
        return PASSWORD_SYMBOLS.indexOf(c) >= 0;
    }

    /** 返回 0 表示合法；否则返回错误文案资源。minLength 为 0 时只校验字符集。 */
    public static int passwordFormatError(String password, int minLength) {
        if (password.length() < minLength) {
            return R.string.password_too_short;
        }
        for (int i = 0; i < password.length(); i++) {
            if (!isAllowedPasswordChar(password.charAt(i))) {
                return R.string.password_invalid_chars;
            }
        }
        return 0;
    }

    /** 通用密码生成对话框：生成结果写入 target。 */
    public static void showPasswordGenerator(final Activity activity, final EditText target) {
        final Settings settings = VaultApp.get().settings();
        View view = LayoutInflater.from(activity).inflate(R.layout.dialog_password_generator, null);
        final EditText preview = view.findViewById(R.id.generated_password);
        final SeekBar seek = view.findViewById(R.id.length_seek);
        final TextView lengthLabel = view.findViewById(R.id.length_label);
        final CheckBox upper = view.findViewById(R.id.option_upper);
        final CheckBox lower = view.findViewById(R.id.option_lower);
        final CheckBox digits = view.findViewById(R.id.option_digits);
        final CheckBox symbols = view.findViewById(R.id.option_symbols);
        seek.setMax(60);
        seek.setProgress(Math.min(Math.max(settings.getGeneratorLength(), 6), 60));

        final Runnable regenerate = new Runnable() {
            @Override
            public void run() {
                int length = Math.max(seek.getProgress(), 6);
                lengthLabel.setText(activity.getString(R.string.length) + ": " + length);
                preview.setText(PasswordGenerator.generate(length, upper.isChecked(),
                        lower.isChecked(), digits.isChecked(), symbols.isChecked()));
                preview.setSelection(preview.getText().length());
            }
        };
        regenerate.run();

        seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (fromUser) {
                    lengthLabel.setText(activity.getString(R.string.length)
                            + ": " + Math.max(progress, 6));
                }
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
                regenerate.run();
                settings.setGeneratorLength(Math.max(seek.getProgress(), 6));
            }
        });
        View.OnClickListener options = new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                regenerate.run();
            }
        };
        upper.setOnClickListener(options);
        lower.setOnClickListener(options);
        digits.setOnClickListener(options);
        symbols.setOnClickListener(options);
        view.findViewById(R.id.regenerate).setOnClickListener(options);
        view.findViewById(R.id.recommend_length).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                seek.setProgress(20);
                regenerate.run();
                settings.setGeneratorLength(20);
            }
        });

        new AlertDialog.Builder(activity)
                .setTitle(R.string.generated_password)
                .setView(view)
                .setPositiveButton(R.string.use_password, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        target.setText(preview.getText().toString());
                        settings.setGeneratorLength(Math.max(seek.getProgress(), 6));
                    }
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }
}
