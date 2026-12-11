package com.localvault.auth;

import android.app.Activity;
import android.content.DialogInterface;
import android.hardware.biometrics.BiometricPrompt;
import android.hardware.fingerprint.FingerprintManager;
import android.os.Build;
import android.os.CancellationSignal;
import android.os.Handler;
import android.os.Looper;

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

    public BiometricUnlocker(Activity activity) {
        this.activity = activity;
    }

    public void cancel() {
        if (cancellationSignal != null) {
            cancellationSignal.cancel();
            cancellationSignal = null;
        }
    }

    public void authenticate(final Cipher cipher, String title, String subtitle, final Callback callback) {
        if (Build.VERSION.SDK_INT >= 28) {
            authenticateModern(cipher, title, subtitle, callback);
        } else {
            authenticateLegacy(cipher, callback);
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
    private void authenticateLegacy(final Cipher cipher, final Callback callback) {
        FingerprintManager fm = (FingerprintManager) activity.getSystemService(Activity.FINGERPRINT_SERVICE);
        if (fm == null || !fm.isHardwareDetected() || !fm.hasEnrolledFingerprints()) {
            callback.onCancel("");
            return;
        }
        cancellationSignal = new CancellationSignal();
        FingerprintManager.AuthenticationCallback authCallback =
                new FingerprintManager.AuthenticationCallback() {
                    @Override
                    public void onAuthenticationSucceeded(FingerprintManager.AuthenticationResult result) {
                        if (result != null && result.getCryptoObject() != null
                                && result.getCryptoObject().getCipher() != null) {
                            callback.onSuccess(result.getCryptoObject().getCipher());
                        } else {
                            callback.onCancel("No crypto object");
                        }
                    }

                    @Override
                    public void onAuthenticationFailed() {
                        callback.onFailed();
                    }

                    @Override
                    public void onAuthenticationError(int errorCode, CharSequence errString) {
                        callback.onCancel(errString == null ? "" : errString.toString());
                    }
                };
        fm.authenticate(new FingerprintManager.CryptoObject(cipher), cancellationSignal, 0,
                authCallback, mainHandler);
    }
}
