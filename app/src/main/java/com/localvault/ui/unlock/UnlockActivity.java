package com.localvault.ui.unlock;

import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import android.view.inputmethod.EditorInfo;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ProgressBar;
import android.widget.TextView;

import com.localvault.R;
import com.localvault.VaultApp;
import com.localvault.auth.BiometricUnlocker;
import com.localvault.crypto.BiometricKeyManager;
import com.localvault.repository.VaultRepository;
import com.localvault.settings.Settings;
import com.localvault.ui.BaseActivity;
import com.localvault.ui.home.MainActivity;
import com.localvault.util.Bytes;
import com.localvault.util.UiUtil;

import java.security.GeneralSecurityException;

import javax.crypto.Cipher;

public class UnlockActivity extends BaseActivity {

    private EditText passwordInput;
    private EditText confirmInput;
    private TextView passwordError;
    private Button primaryButton;
    private Button biometricButton;
    private ProgressBar progress;
    private TextView subtitle;
    private TextView createHint;

    private VaultRepository repository;
    private Settings settings;
    private BiometricKeyManager biometricKeyManager;
    private BiometricUnlocker unlocker;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private boolean createMode;
    private boolean busy;
    private int failedAttempts;
    private boolean biometricInProgress;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_unlock);

        repository = VaultApp.get().repository();
        settings = VaultApp.get().settings();
        biometricKeyManager = new BiometricKeyManager(this);
        unlocker = new BiometricUnlocker(this);

        if (repository.isUnlocked()) {
            goHome();
            return;
        }

        passwordInput = findViewById(R.id.password_input);
        confirmInput = findViewById(R.id.confirm_input);
        passwordError = findViewById(R.id.password_error);
        primaryButton = findViewById(R.id.primary_button);
        biometricButton = findViewById(R.id.biometric_button);
        progress = findViewById(R.id.progress);
        subtitle = findViewById(R.id.unlock_subtitle);
        createHint = findViewById(R.id.create_hint);

        createMode = !repository.hasVault();

        if (createMode) {
            subtitle.setText(R.string.create_vault);
            confirmInput.setVisibility(View.VISIBLE);
            createHint.setVisibility(View.VISIBLE);
            primaryButton.setText(R.string.create_vault);
            passwordInput.setImeOptions(EditorInfo.IME_ACTION_NEXT);
            confirmInput.setImeOptions(EditorInfo.IME_ACTION_DONE);
        } else {
            subtitle.setText(R.string.unlock_title);
            primaryButton.setText(R.string.unlock);
        }

        primaryButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (createMode) {
                    createVault();
                } else {
                    unlock();
                }
            }
        });

        passwordInput.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                refreshPasswordError();
            }
        });

        biometricButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                unlockWithBiometric();
            }
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (busy) {
            return;
        }
        if (repository.isUnlocked()) {
            goHome();
            return;
        }
        if (!createMode) {
            boolean show = settings.isBiometricEnabled()
                    && biometricKeyManager.isBiometricAvailable()
                    && biometricKeyManager.hasWrapping();
            biometricButton.setVisibility(show ? View.VISIBLE : View.GONE);
            // 已开启指纹时，打开或回到应用默认直接发起指纹解锁
            if (show && !biometricInProgress) {
                unlockWithBiometric();
            }
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        unlocker.cancel();
    }

    private void setBusy(boolean value) {
        busy = value;
        progress.setVisibility(value ? View.VISIBLE : View.GONE);
        progress.setAlpha(0f);
        if (value) {
            progress.animate().alpha(1f).setDuration(200).start();
        }
        primaryButton.setEnabled(!value);
        biometricButton.setEnabled(!value);
        passwordInput.setEnabled(!value);
        confirmInput.setEnabled(!value);
        if (value) {
            primaryButton.setText(createMode ? R.string.initializing : R.string.unlocking);
        } else {
            primaryButton.setText(createMode ? R.string.create_vault : R.string.unlock);
        }
        // 按钮颜色随忙碌状态平滑变淡/恢复，明确表示此刻不可再次点击
        float targetAlpha = value ? 0.55f : 1f;
        primaryButton.animate().cancel();
        primaryButton.animate().alpha(targetAlpha).setDuration(220)
                .setInterpolator(new DecelerateInterpolator()).start();
        biometricButton.animate().cancel();
        biometricButton.animate().alpha(targetAlpha).setDuration(220)
                .setInterpolator(new DecelerateInterpolator()).start();
    }

    /** 返回 0 表示合法，否则返回错误文案资源。 */
    private int passwordFormatError(String password) {
        return UiUtil.passwordFormatError(password, 4);
    }

    private void refreshPasswordError() {
        String password = passwordInput.getText().toString();
        if (password.isEmpty()) {
            passwordError.setVisibility(View.GONE);
            return;
        }
        showPasswordError(passwordFormatError(password));
    }

    private void showPasswordError(int messageRes) {
        if (messageRes == 0) {
            passwordError.setVisibility(View.GONE);
        } else {
            passwordError.setText(messageRes);
            passwordError.setVisibility(View.VISIBLE);
        }
    }

    private void createVault() {
        String password = passwordInput.getText().toString();
        String confirm = confirmInput.getText().toString();
        int error = passwordFormatError(password);
        if (error != 0) {
            showPasswordError(error);
            passwordInput.requestFocus();
            return;
        }
        if (!password.equals(confirm)) {
            UiUtil.toast(this, R.string.password_mismatch);
            return;
        }
        setBusy(true);
        final char[] chars = password.toCharArray();
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    repository.createVault(chars);
                    Bytes.zero(chars);
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            setBusy(false);
                            UiUtil.toast(UnlockActivity.this, R.string.vault_created);
                            goHome();
                        }
                    });
                } catch (final Exception e) {
                    Bytes.zero(chars);
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            setBusy(false);
                            UiUtil.toast(UnlockActivity.this, "创建失败：" + e.getMessage());
                        }
                    });
                }
            }
        }).start();
    }

    private void unlock() {
        String password = passwordInput.getText().toString();
        if (password.isEmpty()) {
            return;
        }
        setBusy(true);
        final char[] chars = password.toCharArray();
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    repository.unlock(chars);
                    Bytes.zero(chars);
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            setBusy(false);
                            goHome();
                        }
                    });
                } catch (final GeneralSecurityException e) {
                    Bytes.zero(chars);
                    failedAttempts++;
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            passwordInput.setText("");
                            UiUtil.toast(UnlockActivity.this, R.string.wrong_password);
                            // 简单的失败退避，降低暴力尝试速度
                            handler.postDelayed(new Runnable() {
                                @Override
                                public void run() {
                                    setBusy(false);
                                }
                            }, Math.min(1000L + failedAttempts * 500L, 5000L));
                        }
                    });
                }
            }
        }).start();
    }

    private void unlockWithBiometric() {
        if (!settings.isBiometricEnabled() || !biometricKeyManager.hasWrapping()) {
            UiUtil.toast(this, R.string.biometric_invalidated);
            return;
        }
        final Cipher cipher;
        try {
            cipher = biometricKeyManager.beginDecrypt();
        } catch (GeneralSecurityException e) {
            disableBiometric();
            UiUtil.toast(this, R.string.biometric_invalidated);
            return;
        }
        setBusy(true);
        biometricInProgress = true;
        unlocker.authenticate(cipher, getString(R.string.unlock_title),
                getString(R.string.unlock_with_fingerprint), new BiometricUnlocker.Callback() {
                    @Override
                    public void onSuccess(Cipher resultCipher) {
                        decryptWithCipher(resultCipher);
                    }

                    @Override
                    public void onCancel(String message) {
                        biometricInProgress = false;
                        setBusy(false);
                    }

                    @Override
                    public void onFailed() {
                        UiUtil.toast(UnlockActivity.this, R.string.biometric_failed);
                    }
                });
    }

    private void decryptWithCipher(final Cipher cipher) {
        new Thread(new Runnable() {
            @Override
            public void run() {
                byte[] wrapped = biometricKeyManager.getWrappedDek();
                try {
                    byte[] dek = cipher.doFinal(wrapped);
                    repository.unlockWithDek(dek);
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            setBusy(false);
                            goHome();
                        }
                    });
                } catch (final Exception e) {
                    if (wrapped != null) {
                        Bytes.zero(wrapped);
                    }
                    boolean invalidated = BiometricKeyManager.isKeyInvalidated(e);
                    if (invalidated) {
                        disableBiometric();
                    }
                    biometricInProgress = false;
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            setBusy(false);
                            UiUtil.toast(UnlockActivity.this,
                                    invalidated ? R.string.biometric_invalidated : R.string.biometric_failed);
                        }
                    });
                }
            }
        }).start();
    }

    private void disableBiometric() {
        biometricKeyManager.clearWrapping();
        settings.setBiometricEnabled(false);
        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                biometricButton.setVisibility(View.GONE);
            }
        });
    }

    private void goHome() {
        // 重置任务栈，保证解锁后主页是唯一入口：
        // 既不把主页压到解锁页之上，也不保留解锁前的旧页面。
        Intent intent = new Intent(this, MainActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(intent);
        finish();
    }

    @Override
    public void onBackPressed() {
        // 锁定页是任务入口：按返回应当退出到桌面，而不是露出栈里的旧页面。
        moveTaskToBack(true);
    }
}
