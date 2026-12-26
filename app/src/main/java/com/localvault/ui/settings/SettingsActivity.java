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

    private static final int REQUEST_THEME = 1;
    private static final int REQUEST_LANGUAGE = 2;
    private static final int REQUEST_AUTO_LOCK = 3;
    private static final int REQUEST_CLIPBOARD = 4;

    private VaultRepository repository;
    private Settings settings;
    private BiometricKeyManager biometricKeyManager;
    private BiometricUnlocker unlocker;
    private LinearLayout container;
    private LinearLayout currentCard;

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

        addSection(R.string.settings_section_general);
        beginCard();
        addRow(R.string.appearance, appearanceSummary(), new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openThemePicker();
            }
        });
        addRow(R.string.language, languageSummary(), new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openLanguagePicker();
            }
        });

        addSection(R.string.settings_section_security);
        beginCard();
        addRow(R.string.auto_lock, autoLockSummary(), new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openAutoLockPicker();
            }
        });
        addRow(R.string.clipboard_timeout, clipboardSummary(), new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openClipboardPicker();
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
                }, false);
        addRow(R.string.biometric_unlock,
                settings.isBiometricEnabled() ? getString(R.string.enabled) : getString(R.string.disabled),
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        onBiometricClicked();
                    }
                });

        addSection(R.string.settings_section_data);
        beginCard();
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

        addSection(R.string.settings_section_about);
        beginCard();
        addRow(R.string.about, getString(R.string.app_name) + " " + BuildConfig.VERSION_NAME,
                new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(SettingsActivity.this, AboutActivity.class));
            }
        });
    }

    private void addSection(int titleRes) {
        TextView title = new TextView(this);
        title.setText(titleRes);
        title.setTextSize(12);
        title.setTextColor(getResources().getColor(R.color.text_secondary));
        title.setPadding(UiUtil.dp(this, 6), UiUtil.dp(this, 2),
                0, UiUtil.dp(this, 8));
        container.addView(title);
    }

    private void beginCard() {
        currentCard = new LinearLayout(this);
        currentCard.setOrientation(LinearLayout.VERTICAL);
        currentCard.setBackgroundResource(R.drawable.bg_card);
        // 让子项的触摸反馈被卡片圆角裁剪
        currentCard.setClipToOutline(true);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        params.bottomMargin = UiUtil.dp(this, 14);
        container.addView(currentCard, params);
    }

    private void addRow(int titleRes, CharSequence summary, View.OnClickListener listener) {
        addRow(titleRes, summary, listener, true);
    }

    private void addRow(int titleRes, CharSequence summary, View.OnClickListener listener,
                        boolean showChevron) {
        if (currentCard.getChildCount() > 0) {
            View divider = new View(this);
            divider.setBackgroundColor(getResources().getColor(R.color.divider));
            currentCard.addView(divider, new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, 1));
        }
        View row = LayoutInflater.from(this).inflate(R.layout.item_setting, currentCard, false);
        ((TextView) row.findViewById(R.id.setting_title)).setText(titleRes);
        TextView summaryView = row.findViewById(R.id.setting_summary);
        summaryView.setText(summary);
        row.findViewById(R.id.setting_chevron)
                .setVisibility(showChevron ? View.VISIBLE : View.INVISIBLE);
        row.setOnClickListener(listener);
        currentCard.addView(row);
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

    private void openThemePicker() {
        String[] labels = {
                getString(R.string.follow_system),
                getString(R.string.appearance_light),
                getString(R.string.appearance_dark)
        };
        startActivityForResult(OptionPickerActivity.intent(this, getString(R.string.appearance),
                labels, indexOf(THEME_VALUES, settings.getThemeMode())), REQUEST_THEME);
    }

    private void openLanguagePicker() {
        String[] labels = {
                getString(R.string.follow_system),
                getString(R.string.language_zh),
                getString(R.string.language_en)
        };
        startActivityForResult(OptionPickerActivity.intent(this, getString(R.string.language),
                labels, indexOf(LANGUAGE_VALUES, settings.getLanguage())), REQUEST_LANGUAGE);
    }

    private void openAutoLockPicker() {
        String[] labels = {
                getString(R.string.immediately),
                getString(R.string.seconds, 15),
                getString(R.string.seconds, 30),
                getString(R.string.minutes, 1),
                getString(R.string.minutes, 5),
                getString(R.string.minutes, 10),
                getString(R.string.minutes, 30),
                getString(R.string.never)
        };
        startActivityForResult(OptionPickerActivity.intent(this, getString(R.string.auto_lock),
                labels, indexOf(AUTO_LOCK_VALUES, settings.getAutoLockSeconds())), REQUEST_AUTO_LOCK);
    }

    private void openClipboardPicker() {
        String[] labels = {
                getString(R.string.seconds, 15),
                getString(R.string.seconds, 30),
                getString(R.string.seconds, 60),
                getString(R.string.seconds, 120)
        };
        startActivityForResult(OptionPickerActivity.intent(this, getString(R.string.clipboard_timeout),
                labels, indexOf(CLIPBOARD_VALUES, settings.getClipboardSeconds())), REQUEST_CLIPBOARD);
    }

    private static int indexOf(int[] values, int value) {
        for (int i = 0; i < values.length; i++) {
            if (values[i] == value) {
                return i;
            }
        }
        return 0;
    }

    private static int indexOf(String[] values, String value) {
        for (int i = 0; i < values.length; i++) {
            if (values[i].equals(value)) {
                return i;
            }
        }
        return 0;
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (resultCode != RESULT_OK || data == null) {
            return;
        }
        int index = data.getIntExtra(OptionPickerActivity.EXTRA_SELECTED, -1);
        if (index < 0) {
            return;
        }
        switch (requestCode) {
            case REQUEST_THEME:
                if (index < THEME_VALUES.length) {
                    settings.setThemeMode(THEME_VALUES[index]);
                    recreate();
                }
                break;
            case REQUEST_LANGUAGE:
                if (index < LANGUAGE_VALUES.length) {
                    settings.setLanguage(LANGUAGE_VALUES[index]);
                    recreate();
                }
                break;
            case REQUEST_AUTO_LOCK:
                if (index < AUTO_LOCK_VALUES.length) {
                    settings.setAutoLockSeconds(AUTO_LOCK_VALUES[index]);
                    rebuild();
                }
                break;
            case REQUEST_CLIPBOARD:
                if (index < CLIPBOARD_VALUES.length) {
                    settings.setClipboardSeconds(CLIPBOARD_VALUES[index]);
                    rebuild();
                }
                break;
            default:
                break;
        }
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
