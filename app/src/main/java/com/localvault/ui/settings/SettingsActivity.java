package com.localvault.ui.settings;

import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.os.Bundle;
import android.text.Editable;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.TextWatcher;
import android.text.style.ForegroundColorSpan;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.localvault.BuildConfig;
import com.localvault.R;
import com.localvault.VaultApp;
import com.localvault.auth.BiometricUnlocker;
import com.localvault.crypto.BiometricKeyManager;
import com.localvault.repository.VaultRepository;
import com.localvault.settings.Settings;
import com.localvault.ui.BaseActivity;
import com.localvault.util.Bytes;
import com.localvault.util.UiUtil;

import java.security.GeneralSecurityException;
import java.util.List;

import javax.crypto.Cipher;

public class SettingsActivity extends BaseActivity {

    private static final int[] AUTO_LOCK_VALUES = {0, 15, 30, 60, 300, 600, 1800, -1};
    private static final int[] CLIPBOARD_VALUES = {15, 30, 60, 120};
    private static final int[] THEME_VALUES = {
            Settings.THEME_SYSTEM, Settings.THEME_LIGHT, Settings.THEME_DARK
    };
    private static final String[] LANGUAGE_VALUES = {
            Settings.LANG_SYSTEM, Settings.LANG_ZH, Settings.LANG_EN
    };

    private VaultRepository repository;
    private Settings settings;
    private BiometricKeyManager biometricKeyManager;
    private BiometricUnlocker unlocker;
    private LinearLayout container;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_settings);
        setTitle(R.string.settings);

        repository = VaultApp.get().repository();
        settings = VaultApp.get().settings();
        biometricKeyManager = new BiometricKeyManager(this);
        unlocker = new BiometricUnlocker(this);
        container = findViewById(R.id.settings_container);
        rebuild();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (repository.isUnlocked()) {
            rebuild();
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        unlocker.cancel();
    }

    private void rebuild() {
        if (container == null) {
            return;
        }
        container.removeAllViews();
        addRow(R.string.appearance, appearanceSummary(), new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showThemeDialog();
            }
        });
        addRow(R.string.language, languageSummary(), new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showLanguageDialog();
            }
        });
        addRow(R.string.auto_lock, autoLockSummary(), new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showAutoLockDialog();
            }
        });
        addRow(R.string.clipboard_timeout, clipboardSummary(), new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showClipboardDialog();
            }
        });
        addRow(R.string.screenshot_protection, screenshotSummary(),
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        settings.setScreenshotProtectionEnabled(!settings.isScreenshotProtectionEnabled());
                        applyScreenshotProtection();
                        rebuild();
                    }
                });
        addRow(R.string.biometric_unlock,
                settings.isBiometricEnabled() ? getString(R.string.enabled) : getString(R.string.disabled),
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        onBiometricClicked();
                    }
                });
        addRow(R.string.change_master_password, getString(R.string.change_password_summary), new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showChangePasswordDialog();
            }
        });
        addRow(R.string.field_encryption_policy, getString(R.string.field_encryption_policy_summary),
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        startActivity(new Intent(SettingsActivity.this, ExportPolicyActivity.class));
                    }
                });
        addRow(R.string.verify_integrity, getString(R.string.verify_integrity_summary),
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        runIntegrityCheck();
                    }
                });
        addRow(R.string.about, getString(R.string.app_name) + " " + BuildConfig.VERSION_NAME,
                new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                new AlertDialog.Builder(SettingsActivity.this)
                        .setTitle(R.string.about)
                        .setMessage(R.string.about_text)
                        .setPositiveButton(R.string.ok, null)
                        .show();
            }
        });
    }

    private void addRow(int titleRes, CharSequence summary, View.OnClickListener listener) {
        View row = LayoutInflater.from(this).inflate(R.layout.item_setting, container, false);
        ((TextView) row.findViewById(R.id.setting_title)).setText(titleRes);
        TextView summaryView = row.findViewById(R.id.setting_summary);
        summaryView.setText(summary);
        row.setOnClickListener(listener);
        container.addView(row);
        View divider = new View(this);
        divider.setBackgroundColor(getResources().getColor(R.color.divider));
        container.addView(divider, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 1));
    }

    private CharSequence screenshotSummary() {
        if (settings.isScreenshotProtectionEnabled()) {
            return getString(R.string.enabled);
        }
        SpannableStringBuilder sb = new SpannableStringBuilder(getString(R.string.disabled));
        sb.append(' ');
        int start = sb.length();
        sb.append(getString(R.string.screenshot_protection_warning));
        sb.setSpan(new ForegroundColorSpan(getResources().getColor(R.color.error)),
                start, sb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        return sb;
    }

    private String autoLockSummary() {
        int seconds = settings.getAutoLockSeconds();
        if (seconds == Settings.AUTO_LOCK_NEVER) {
            return getString(R.string.never);
        }
        if (seconds == Settings.AUTO_LOCK_IMMEDIATE) {
            return getString(R.string.immediately);
        }
        if (seconds < 60) {
            return getString(R.string.seconds, seconds);
        }
        return getString(R.string.minutes, seconds / 60);
    }

    private String clipboardSummary() {
        return getString(R.string.seconds, settings.getClipboardSeconds());
    }

    private CharSequence appearanceSummary() {
        switch (settings.getThemeMode()) {
            case Settings.THEME_LIGHT:
                return getString(R.string.appearance_light);
            case Settings.THEME_DARK:
                return getString(R.string.appearance_dark);
            default:
                return getString(R.string.follow_system);
        }
    }

    private CharSequence languageSummary() {
        String language = settings.getLanguage();
        if (Settings.LANG_ZH.equals(language)) {
            return getString(R.string.language_zh);
        }
        if (Settings.LANG_EN.equals(language)) {
            return getString(R.string.language_en);
        }
        return getString(R.string.follow_system);
    }

    private void showThemeDialog() {
        final String[] labels = {
                getString(R.string.follow_system),
                getString(R.string.appearance_light),
                getString(R.string.appearance_dark)
        };
        int current = settings.getThemeMode();
        int checked = 0;
        for (int i = 0; i < THEME_VALUES.length; i++) {
            if (THEME_VALUES[i] == current) {
                checked = i;
            }
        }
        new AlertDialog.Builder(this)
                .setTitle(R.string.appearance)
                .setSingleChoiceItems(labels, checked, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        settings.setThemeMode(THEME_VALUES[which]);
                        dialog.dismiss();
                        recreate();
                    }
                })
                .show();
    }

    private void showLanguageDialog() {
        final String[] labels = {
                getString(R.string.follow_system),
                getString(R.string.language_zh),
                getString(R.string.language_en)
        };
        String current = settings.getLanguage();
        int checked = 0;
        for (int i = 0; i < LANGUAGE_VALUES.length; i++) {
            if (LANGUAGE_VALUES[i].equals(current)) {
                checked = i;
            }
        }
        new AlertDialog.Builder(this)
                .setTitle(R.string.language)
                .setSingleChoiceItems(labels, checked, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        settings.setLanguage(LANGUAGE_VALUES[which]);
                        dialog.dismiss();
                        recreate();
                    }
                })
                .show();
    }

    private void showAutoLockDialog() {
        final String[] labels = {
                getString(R.string.immediately), "15 秒", "30 秒", "1 分钟", "5 分钟", "10 分钟",
                "30 分钟", getString(R.string.never)
        };
        int current = settings.getAutoLockSeconds();
        int checked = 0;
        for (int i = 0; i < AUTO_LOCK_VALUES.length; i++) {
            if (AUTO_LOCK_VALUES[i] == current) {
                checked = i;
            }
        }
        new AlertDialog.Builder(this)
                .setTitle(R.string.auto_lock)
                .setSingleChoiceItems(labels, checked, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        settings.setAutoLockSeconds(AUTO_LOCK_VALUES[which]);
                        dialog.dismiss();
                        rebuild();
                    }
                })
                .show();
    }

    private void showClipboardDialog() {
        final String[] labels = {"15 秒", "30 秒", "60 秒", "120 秒"};
        int current = settings.getClipboardSeconds();
        int checked = 1;
        for (int i = 0; i < CLIPBOARD_VALUES.length; i++) {
            if (CLIPBOARD_VALUES[i] == current) {
                checked = i;
            }
        }
        new AlertDialog.Builder(this)
                .setTitle(R.string.clipboard_timeout)
                .setSingleChoiceItems(labels, checked, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        settings.setClipboardSeconds(CLIPBOARD_VALUES[which]);
                        dialog.dismiss();
                        rebuild();
                    }
                })
                .show();
    }

    private void onBiometricClicked() {
        if (settings.isBiometricEnabled()) {
            new AlertDialog.Builder(this)
                    .setTitle(R.string.biometric_unlock)
                    .setMessage(R.string.biometric_unlock)
                    .setPositiveButton(R.string.disabled, new DialogInterface.OnClickListener() {
                        @Override
                        public void onClick(DialogInterface dialog, int which) {
                            biometricKeyManager.clearWrapping();
                            settings.setBiometricEnabled(false);
                            rebuild();
                        }
                    })
                    .setNegativeButton(android.R.string.cancel, null)
                    .show();
            return;
        }
        if (!biometricKeyManager.isBiometricAvailable()) {
            UiUtil.toast(this, R.string.biometric_unavailable);
            return;
        }
        new AlertDialog.Builder(this)
                .setTitle(R.string.biometric_unlock)
                .setMessage(R.string.biometric_enable_prompt)
                .setPositiveButton(android.R.string.ok, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        startEnrollment();
                    }
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private void startEnrollment() {
        final byte[] dek = repository.copyDek();
        if (dek == null) {
            return;
        }
        final Cipher cipher;
        try {
            biometricKeyManager.createKey();
            cipher = biometricKeyManager.beginEncrypt();
        } catch (GeneralSecurityException e) {
            Bytes.zero(dek);
            UiUtil.toast(this, R.string.biometric_unavailable);
            return;
        }
        unlocker.authenticate(cipher, getString(R.string.biometric_unlock),
                getString(R.string.fingerprint_enroll_hint), new BiometricUnlocker.Callback() {
                    @Override
                    public void onSuccess(final Cipher resultCipher) {
                        new Thread(new Runnable() {
                            @Override
                            public void run() {
                                boolean ok = false;
                                try {
                                    byte[] wrapped = resultCipher.doFinal(dek);
                                    biometricKeyManager.storeWrapped(wrapped, resultCipher.getIV());
                                    ok = true;
                                } catch (Exception e) {
                                    if (BiometricKeyManager.isKeyInvalidated(e)) {
                                        biometricKeyManager.clearWrapping();
                                    }
                                } finally {
                                    Bytes.zero(dek);
                                }
                                final boolean success = ok;
                                runOnUiThread(new Runnable() {
                                    @Override
                                    public void run() {
                                        settings.setBiometricEnabled(success);
                                        if (!success) {
                                            UiUtil.toast(SettingsActivity.this, R.string.biometric_failed);
                                        }
                                        rebuild();
                                    }
                                });
                            }
                        }).start();
                    }

                    @Override
                    public void onCancel(String message) {
                        Bytes.zero(dek);
                        biometricKeyManager.clearWrapping();
                        settings.setBiometricEnabled(false);
                        rebuild();
                    }

                    @Override
                    public void onFailed() {
                        UiUtil.toast(SettingsActivity.this, R.string.biometric_failed);
                    }
                });
    }

    private void refreshNewPasswordError(TextView errorView, String password) {
        if (password.isEmpty()) {
            errorView.setVisibility(View.GONE);
            return;
        }
        int error = UiUtil.passwordFormatError(password, 4);
        if (error == 0) {
            errorView.setVisibility(View.GONE);
        } else {
            errorView.setText(error);
            errorView.setVisibility(View.VISIBLE);
        }
    }

    private void showChangePasswordDialog() {
        View view = LayoutInflater.from(this).inflate(R.layout.dialog_change_password, null);
        final EditText oldPw = view.findViewById(R.id.old_password);
        final EditText newPw = view.findViewById(R.id.new_password);
        final EditText confirmPw = view.findViewById(R.id.confirm_new_password);
        final TextView newError = view.findViewById(R.id.new_password_error);
        newPw.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                refreshNewPasswordError(newError, s.toString());
            }
        });
        final AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(R.string.change_master_password)
                .setView(view)
                .setPositiveButton(android.R.string.ok, null)
                .setNegativeButton(android.R.string.cancel, null)
                .create();
        dialog.setOnShowListener(new DialogInterface.OnShowListener() {
            @Override
            public void onShow(DialogInterface d) {
                dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        final String oldValue = oldPw.getText().toString();
                        String newValue = newPw.getText().toString();
                        int error = UiUtil.passwordFormatError(newValue, 4);
                        if (error != 0) {
                            refreshNewPasswordError(newError, newValue);
                            newPw.requestFocus();
                            return;
                        }
                        if (!newValue.equals(confirmPw.getText().toString())) {
                            UiUtil.toast(SettingsActivity.this, R.string.password_mismatch);
                            return;
                        }
                        changePassword(oldValue, newValue, dialog);
                    }
                });
            }
        });
        dialog.show();
    }

    private void changePassword(final String oldValue, String newValue, final AlertDialog dialog) {
        final char[] oldChars = oldValue.toCharArray();
        final char[] newChars = newValue.toCharArray();
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    repository.changeMasterPassword(oldChars, newChars);
                    Bytes.zero(oldChars);
                    Bytes.zero(newChars);
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            dialog.dismiss();
                            UiUtil.toast(SettingsActivity.this, R.string.password_changed);
                            if (settings.isBiometricEnabled()) {
                                biometricKeyManager.clearWrapping();
                                startEnrollment();
                            }
                        }
                    });
                } catch (final Exception e) {
                    Bytes.zero(oldChars);
                    Bytes.zero(newChars);
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            UiUtil.toast(SettingsActivity.this, R.string.wrong_password);
                        }
                    });
                }
            }
        }).start();
    }

    private void runIntegrityCheck() {
        UiUtil.toast(this, R.string.please_wait);
        new Thread(new Runnable() {
            @Override
            public void run() {
                final int total = repository.recordCount();
                final int bad;
                String message;
                try {
                    List<String> corrupted = repository.verifyIntegrity();
                    bad = corrupted.size();
                } catch (final Exception e) {
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            UiUtil.toast(SettingsActivity.this, e.getMessage());
                        }
                    });
                    return;
                }
                if (bad == 0) {
                    message = getString(R.string.integrity_ok, total);
                } else {
                    message = getString(R.string.integrity_bad, bad);
                }
                final String finalMessage = message;
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        new AlertDialog.Builder(SettingsActivity.this)
                                .setTitle(R.string.verify_integrity)
                                .setMessage(finalMessage)
                                .setPositiveButton(R.string.ok, null)
                                .show();
                    }
                });
            }
        }).start();
    }
}
