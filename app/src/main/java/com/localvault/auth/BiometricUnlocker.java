package com.localvault.auth;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.hardware.biometrics.BiometricPrompt;
import android.hardware.fingerprint.FingerprintManager;
import android.os.Build;
import android.os.CancellationSignal;
import android.os.Handler;
import android.os.Looper;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.TextView;

import com.localvault.R;

import javax.crypto.Cipher;

/**
 * 生物识别兼容层：
 * API 28+ 使用系统 BiometricPrompt，API 24-27 使用 FingerprintManager。
 * 不引入 AndroidX，保持 APK 体积。
 */
public final class BiometricUnlocker {

    public interface Callback {
        void onSuccess(Cipher cipher);

        /** 认证被取消或不可用。 */
        void onCancel(String message);

        /** 认证失败（可重试）。 */
        void onFailed();
    }

    private final Activity activity;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private CancellationSignal cancellationSignal;
    private AlertDialog legacyDialog;
    private boolean legacyFinished;
    private Callback legacyPendingCallback;

    public BiometricUnlocker(Activity activity) {
        this.activity = activity;
    }

    public void cancel() {
        // legacy 分支必须回调取消，否则页面会停留在 loading 状态
        if (legacyPendingCallback != null) {
            finishLegacyCancel("", legacyPendingCallback);
            return;
        }
        dismissLegacyDialog();
        if (cancellationSignal != null) {
            cancellationSignal.cancel();
            cancellationSignal = null;
        }
    }

    public void authenticate(final Cipher cipher, String title, String subtitle, final Callback callback) {
        if (Build.VERSION.SDK_INT >= 28) {
            authenticateModern(cipher, title, subtitle, callback);
        } else {
            authenticateLegacy(cipher, title, subtitle, callback);
        }
    }

    @android.annotation.TargetApi(28)
    private void authenticateModern(final Cipher cipher, String title, String subtitle,
                                    final Callback callback) {
        BiometricPrompt prompt = new BiometricPrompt.Builder(activity)
                .setTitle(title)
                .setSubtitle(subtitle)
                .setNegativeButton(activity.getString(android.R.string.cancel),
                        activity.getMainExecutor(),
                        new DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(DialogInterface dialog, int which) {
                                callback.onCancel("");
                            }
                        })
                .build();
        BiometricPrompt.AuthenticationCallback authCallback =
                new BiometricPrompt.AuthenticationCallback() {
                    @Override
                    public void onAuthenticationError(int errorCode, CharSequence errString) {
                        callback.onCancel(errString == null ? "" : errString.toString());
                    }

                    @Override
                    public void onAuthenticationFailed() {
                        callback.onFailed();
                    }

                    @Override
                    public void onAuthenticationSucceeded(BiometricPrompt.AuthenticationResult result) {
                        if (result != null && result.getCryptoObject() != null) {
                            callback.onSuccess(result.getCryptoObject().getCipher());
                        } else {
                            callback.onCancel("No crypto object");
                        }
                    }
                };
        cancellationSignal = new CancellationSignal();
        prompt.authenticate(new BiometricPrompt.CryptoObject(cipher), cancellationSignal,
                activity.getMainExecutor(), authCallback);
    }

    @SuppressWarnings("deprecation")
    private void authenticateLegacy(final Cipher cipher, String title, String subtitle,
                                    final Callback callback) {
        FingerprintManager fm = (FingerprintManager) activity.getSystemService(Activity.FINGERPRINT_SERVICE);
        if (fm == null || !fm.isHardwareDetected() || !fm.hasEnrolledFingerprints()
                || activity.isFinishing()) {
            callback.onCancel("");
            return;
        }
        // Android 7/8 的 FingerprintManager 没有系统界面，必须由应用自绘提示框，
        // 并保证用户可取消、回调只触发一次。
        legacyFinished = false;
        legacyPendingCallback = callback;
        View content = LayoutInflater.from(activity).inflate(R.layout.dialog_fingerprint, null);
        ((TextView) content.findViewById(R.id.fingerprint_message)).setText(subtitle);
        legacyDialog = new AlertDialog.Builder(activity)
                .setTitle(title)
                .setView(content)
                .setNegativeButton(android.R.string.cancel, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        finishLegacyCancel("", callback);
                    }
                })
                .create();
        legacyDialog.setOnCancelListener(new DialogInterface.OnCancelListener() {
            @Override
            public void onCancel(DialogInterface dialog) {
                finishLegacyCancel("", callback);
            }
        });
        legacyDialog.show();
        cancellationSignal = new CancellationSignal();
        FingerprintManager.AuthenticationCallback authCallback =
                new FingerprintManager.AuthenticationCallback() {
                    @Override
                    public void onAuthenticationSucceeded(FingerprintManager.AuthenticationResult result) {
                        if (legacyFinished) {
                            return;
                        }
                        legacyFinished = true;
                        legacyPendingCallback = null;
                        dismissLegacyDialog();
                        if (result != null && result.getCryptoObject() != null
                                && result.getCryptoObject().getCipher() != null) {
                            callback.onSuccess(result.getCryptoObject().getCipher());
                        } else {
                            callback.onCancel("No crypto object");
                        }
                    }

                    @Override
                    public void onAuthenticationFailed() {
                        if (legacyFinished) {
                            return;
                        }
                        callback.onFailed();
                    }

                    @Override
                    public void onAuthenticationError(int errorCode, CharSequence errString) {
                        if (legacyFinished) {
                            return;
                        }
                        finishLegacyCancel(errString == null ? "" : errString.toString(), callback);
                    }
                };
        try {
            fm.authenticate(new FingerprintManager.CryptoObject(cipher), cancellationSignal, 0,
                    authCallback, mainHandler);
        } catch (RuntimeException e) {
            finishLegacyCancel("", callback);
        }
    }

    /** 结束 legacy 认证并清理弹窗/信号，保证取消回调只触发一次。 */
    private void finishLegacyCancel(String message, Callback callback) {
        if (legacyFinished) {
            return;
        }
        legacyFinished = true;
        legacyPendingCallback = null;
        dismissLegacyDialog();
        if (cancellationSignal != null) {
            cancellationSignal.cancel();
            cancellationSignal = null;
        }
        callback.onCancel(message);
    }

    private void dismissLegacyDialog() {
        if (legacyDialog != null) {
            try {
                legacyDialog.dismiss();
            } catch (RuntimeException ignored) {
                // 页面已销毁时可能抛出，忽略即可
            }
            legacyDialog = null;
        }
    }
}
