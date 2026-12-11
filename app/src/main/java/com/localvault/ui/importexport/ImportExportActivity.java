package com.localvault.ui.importexport;

import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.EditText;
import android.widget.RadioGroup;
import android.widget.TextView;

import com.localvault.R;
import com.localvault.VaultApp;
import com.localvault.importexport.ImportPlanner;
import com.localvault.importexport.VaultExporter;
import com.localvault.importexport.VaultImporter;
import com.localvault.model.VaultRecord;
import com.localvault.repository.VaultRepository;
import com.localvault.settings.FieldPolicy;
import com.localvault.settings.Settings;
import com.localvault.ui.BaseActivity;
import com.localvault.util.Bytes;
import com.localvault.util.UiUtil;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.security.GeneralSecurityException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class ImportExportActivity extends BaseActivity {

    private static final int REQ_CREATE_TXT = 1001;
    private static final int REQ_CREATE_JSON = 1002;
    private static final int REQ_OPEN = 1003;
    private static final int MAX_IMPORT_BYTES = 64 * 1024 * 1024;
    private static final int MAX_ERRORS_SHOWN = 5;

    private VaultRepository repository;
    private Settings settings;

    private List<VaultRecord> pendingExportRecords;
    private VaultExporter.FieldMode pendingMode;
    private FieldPolicy pendingPolicy;
    private char[] pendingPassword;
    private boolean pendingJson;

    private List<VaultRecord> dialogSelectedRecords = new ArrayList<>();
    private String dialogSelectedCategory;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_import_export);
        setTitle(R.string.import_export);
        repository = VaultApp.get().repository();
        settings = VaultApp.get().settings();
        if (!repository.isUnlocked()) {
            return;
        }

        findViewById(R.id.export_txt_button).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showExportDialog(false);
            }
        });
        findViewById(R.id.export_json_button).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showExportDialog(true);
            }
        });
        findViewById(R.id.import_button).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                pickImportFile();
            }
        });
    }

    // ---------------- 导出 ----------------

    private void showExportDialog(final boolean json) {
        View view = LayoutInflater.from(this).inflate(R.layout.dialog_export, null);
        final RadioGroup scopeGroup = view.findViewById(R.id.scope_group);
        final RadioGroup modeGroup = view.findViewById(R.id.mode_group);
        final TextView scopeDetail = view.findViewById(R.id.scope_detail);
        final EditText passwordInput = view.findViewById(R.id.backup_password);
        final View generatePassword = view.findViewById(R.id.generate_backup_password);
        final TextView note = view.findViewById(R.id.export_note);

        dialogSelectedRecords = new ArrayList<>();
        dialogSelectedCategory = null;

        generatePassword.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                UiUtil.showPasswordGenerator(ImportExportActivity.this, passwordInput);
            }
        });

        final Runnable updateDetail = new Runnable() {
            @Override
            public void run() {
                int modeId = modeGroup.getCheckedRadioButtonId();
                boolean plaintext = modeId == R.id.mode_plain;
                passwordInput.setVisibility(plaintext ? View.GONE : View.VISIBLE);
                generatePassword.setVisibility(plaintext ? View.GONE : View.VISIBLE);
                note.setText(plaintext ? R.string.plaintext_warning : R.string.export_encrypted_note);
                int scopeId = scopeGroup.getCheckedRadioButtonId();
                if (scopeId == R.id.scope_category) {
                    scopeDetail.setText(dialogSelectedCategory == null
                            ? getString(R.string.select_category)
                            : dialogSelectedCategory);
                } else if (scopeId == R.id.scope_selected) {
                    scopeDetail.setText(dialogSelectedRecords.isEmpty()
                            ? getString(R.string.export_selected_none)
                            : getString(R.string.selected_count, dialogSelectedRecords.size()));
                } else {
                    scopeDetail.setText(getString(R.string.all_records));
                }
            }
        };
        updateDetail.run();

        scopeGroup.setOnCheckedChangeListener(new RadioGroup.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(RadioGroup group, int checkedId) {
                if (checkedId == R.id.scope_category) {
                    chooseCategory(new Runnable() {
                        @Override
                        public void run() {
                            updateDetail.run();
                        }
                    });
                } else if (checkedId == R.id.scope_selected) {
                    chooseRecords(new Runnable() {
                        @Override
                        public void run() {
                            updateDetail.run();
                        }
                    });
                }
                updateDetail.run();
            }
        });
        modeGroup.setOnCheckedChangeListener(new RadioGroup.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(RadioGroup group, int checkedId) {
                updateDetail.run();
            }
        });

        final AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(json ? R.string.export_json : R.string.export_txt)
                .setView(view)
                .setPositiveButton(R.string.export_txt, null)
                .setNegativeButton(android.R.string.cancel, null)
                .create();
        dialog.setOnShowListener(new DialogInterface.OnShowListener() {
            @Override
            public void onShow(DialogInterface d) {
                dialog.getButton(AlertDialog.BUTTON_POSITIVE)
                        .setOnClickListener(new View.OnClickListener() {
                            @Override
                            public void onClick(View v) {
                                startExport(json, scopeGroup, modeGroup, passwordInput, dialog);
                            }
                        });
            }
        });
        dialog.show();
    }

    private void chooseCategory(final Runnable onDone) {
        final List<String> categories = repository.listCategories();
        if (categories.isEmpty()) {
            UiUtil.toast(this, R.string.export_no_records);
            return;
        }
        new AlertDialog.Builder(this)
                .setTitle(R.string.select_category)
                .setItems(categories.toArray(new String[0]), new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        dialogSelectedCategory = categories.get(which);
                        onDone.run();
                    }
                })
                .show();
    }

    private void chooseRecords(final Runnable onDone) {
        final List<VaultRecord> all = repository.listRecords();
        if (all.isEmpty()) {
            UiUtil.toast(this, R.string.export_no_records);
            return;
        }
        final String[] names = new String[all.size()];
        final boolean[] checked = new boolean[all.size()];
        for (int i = 0; i < all.size(); i++) {
            VaultRecord r = all.get(i);
            names[i] = r.displayName();
            for (VaultRecord selected : dialogSelectedRecords) {
                if (selected.id.equals(r.id)) {
                    checked[i] = true;
                    break;
                }
            }
        }
        new AlertDialog.Builder(this)
                .setTitle(R.string.select_export_records)
                .setMultiChoiceItems(names, checked, new DialogInterface.OnMultiChoiceClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which, boolean isChecked) {
                        checked[which] = isChecked;
                    }
                })
                .setPositiveButton(android.R.string.ok, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        dialogSelectedRecords = new ArrayList<>();
                        for (int i = 0; i < all.size(); i++) {
                            if (checked[i]) {
                                dialogSelectedRecords.add(all.get(i));
                            }
                        }
                        onDone.run();
                    }
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private void startExport(boolean json, RadioGroup scopeGroup, RadioGroup modeGroup,
                             EditText passwordInput, AlertDialog dialog) {
        List<VaultRecord> records;
        int scopeId = scopeGroup.getCheckedRadioButtonId();
        if (scopeId == R.id.scope_category) {
            if (dialogSelectedCategory == null) {
                UiUtil.toast(this, R.string.select_category);
                return;
            }
            records = new ArrayList<>();
            for (VaultRecord r : repository.listRecords()) {
                if (dialogSelectedCategory.equals(r.category)) {
                    records.add(r);
                }
            }
        } else if (scopeId == R.id.scope_selected) {
            records = new ArrayList<>(dialogSelectedRecords);
        } else {
            records = repository.listRecords();
        }
        if (records.isEmpty()) {
            UiUtil.toast(this, R.string.export_no_records);
            return;
        }

        int modeId = modeGroup.getCheckedRadioButtonId();
        VaultExporter.FieldMode mode;
        FieldPolicy policy;
        if (modeId == R.id.mode_plain) {
            mode = VaultExporter.FieldMode.PLAINTEXT;
            policy = FieldPolicy.allPlaintext();
        } else if (modeId == R.id.mode_sensitive) {
            mode = VaultExporter.FieldMode.SENSITIVE;
            policy = FieldPolicy.defaults();
        } else {
            mode = VaultExporter.FieldMode.POLICY;
            policy = settings.getFieldPolicy();
        }

        String password = passwordInput.getText().toString();
        boolean needsPassword = VaultExporter.requiresEncryption(mode, policy, records);
        if (!needsPassword) {
            beginExport(json, records, mode, policy, null, dialog);
            return;
        }
        if (password.isEmpty()) {
            // 未填写备份密码：提示改用应用主登录密码，并要求输入主密码确认
            dialog.dismiss();
            promptMasterPassword(json, records, mode, policy);
            return;
        }
        if (password.length() < 4) {
            UiUtil.toast(this, R.string.backup_password_too_short);
            return;
        }
        beginExport(json, records, mode, policy, password.toCharArray(), dialog);
    }

    /** 备份密码留空时，输入主密码确认后使用主密码加密导出。 */
    private void promptMasterPassword(final boolean json, final List<VaultRecord> records,
                                      final VaultExporter.FieldMode mode, final FieldPolicy policy) {
        final EditText input = new EditText(this);
        input.setHint(R.string.master_password);
        input.setInputType(android.text.InputType.TYPE_CLASS_TEXT
                | android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);
        int pad = UiUtil.dp(this, 20);
        input.setPadding(pad, pad, pad, pad);
        new AlertDialog.Builder(this)
                .setTitle(R.string.backup_password)
                .setMessage(getString(R.string.export_use_master_note) + "\n\n"
                        + getString(R.string.export_use_master_confirm))
                .setView(input)
                .setPositiveButton(android.R.string.ok, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        final char[] password = input.getText().toString().toCharArray();
                        if (password.length == 0) {
                            Bytes.zero(password);
                            return;
                        }
                        new Thread(new Runnable() {
                            @Override
                            public void run() {
                                boolean ok = false;
                                try {
                                    ok = repository.verifyMasterPassword(password);
                                } catch (Exception ignored) {
                                    ok = false;
                                }
                                if (ok) {
                                    runOnUiThread(new Runnable() {
                                        @Override
                                        public void run() {
                                            beginExport(json, records, mode, policy, password, null);
                                        }
                                    });
                                } else {
                                    Bytes.zero(password);
                                    runOnUiThread(new Runnable() {
                                        @Override
                                        public void run() {
                                            UiUtil.toast(ImportExportActivity.this,
                                                    R.string.wrong_password);
                                            promptMasterPassword(json, records, mode, policy);
                                        }
                                    });
                                }
                            }
                        }).start();
                    }
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private void beginExport(boolean json, List<VaultRecord> records,
                             VaultExporter.FieldMode mode, FieldPolicy policy,
                             char[] password, AlertDialog dialog) {
        pendingExportRecords = records;
        pendingMode = mode;
        pendingPolicy = policy;
        pendingPassword = password;
        pendingJson = json;

        String stamp = new SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(new Date());
        Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType(json ? "application/json" : "text/plain");
        intent.putExtra(Intent.EXTRA_TITLE, "vault-" + stamp + (json ? ".json" : ".txt"));
        if (dialog != null) {
            dialog.dismiss();
        }
        startActivityForResult(intent, json ? REQ_CREATE_JSON : REQ_CREATE_TXT);
    }

    private void performExport(final Uri uri, final boolean json) {
        final List<VaultRecord> records = pendingExportRecords;
        final VaultExporter.FieldMode mode = pendingMode;
        final FieldPolicy policy = pendingPolicy;
        final char[] password = pendingPassword;
        clearPendingExport();
        new Thread(new Runnable() {
            @Override
            public void run() {
                OutputStream os = null;
                Writer writer = null;
                try {
                    os = getContentResolver().openOutputStream(uri, "wt");
                    if (os == null) {
                        throw new java.io.IOException("Cannot open output");
                    }
                    writer = new OutputStreamWriter(os, Bytes.UTF8);
                    if (json) {
                        VaultExporter.exportJson(writer, records, mode, policy, password);
                    } else {
                        VaultExporter.exportTxt(writer, records, mode, policy, password);
                    }
                    writer.flush();
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            UiUtil.toast(ImportExportActivity.this, R.string.export_success);
                        }
                    });
                } catch (final Exception e) {
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            UiUtil.toast(ImportExportActivity.this,
                                    getString(R.string.export_failed) + ": " + e.getMessage());
                        }
                    });
                } finally {
                    Bytes.zero(password);
                    closeQuietly(writer);
                    closeQuietly(os);
                }
            }
        }).start();
    }

    private void clearPendingExport() {
        pendingExportRecords = null;
        pendingMode = null;
        pendingPolicy = null;
        pendingPassword = null;
    }

    // ---------------- 导入 ----------------

    private void pickImportFile() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("*/*");
        startActivityForResult(intent, REQ_OPEN);
    }

    private void handleImport(final Uri uri) {
        new Thread(new Runnable() {
            @Override
            public void run() {
                String content = null;
                byte[] raw = null;
                try {
                    raw = readAll(uri);
                    content = new String(raw, Bytes.UTF8);
                } catch (final Exception e) {
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            UiUtil.toast(ImportExportActivity.this, R.string.file_read_failed);
                        }
                    });
                    return;
                } finally {
                    Bytes.zero(raw);
                }
                try {
                    final VaultImporter.ParseResult result = VaultImporter.parse(content);
                    if (result.requiresPassword()) {
                        runOnUiThread(new Runnable() {
                            @Override
                            public void run() {
                                promptImportPassword(result, 0);
                            }
                        });
                    } else {
                        result.decrypt(null);
                        runOnUiThread(new Runnable() {
                            @Override
                            public void run() {
                                showPreview(result);
                            }
                        });
                    }
                } catch (final VaultImporter.UnsupportedFormatException e) {
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            UiUtil.toast(ImportExportActivity.this, R.string.unsupported_file);
                        }
                    });
                } catch (final Exception e) {
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            UiUtil.toast(ImportExportActivity.this, R.string.import_failed);
                        }
                    });
                }
            }
        }).start();
    }

    private byte[] readAll(Uri uri) throws Exception {
        InputStream in = getContentResolver().openInputStream(uri);
        if (in == null) {
            throw new java.io.IOException("Cannot open input");
        }
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            int total = 0;
            int read;
            while ((read = in.read(buffer)) != -1) {
                total += read;
                if (total > MAX_IMPORT_BYTES) {
                    throw new java.io.IOException("File too large");
                }
                out.write(buffer, 0, read);
            }
            Bytes.zero(buffer);
            return out.toByteArray();
        } finally {
            closeQuietly(in);
        }
    }

    private void promptImportPassword(final VaultImporter.ParseResult result, int errorRes) {
        final EditText input = new EditText(this);
        input.setHint(R.string.backup_password);
        input.setInputType(android.text.InputType.TYPE_CLASS_TEXT
                | android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);
        int pad = UiUtil.dp(this, 20);
        input.setPadding(pad, pad, pad, pad);
        new AlertDialog.Builder(this)
                .setTitle(R.string.backup_password_required)
                .setMessage(errorRes == 0 ? getString(R.string.backup_kdf_note)
                        : getString(errorRes))
                .setView(input)
                .setPositiveButton(android.R.string.ok, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        final char[] password = input.getText().toString().toCharArray();
                        new Thread(new Runnable() {
                            @Override
                            public void run() {
                                try {
                                    result.decrypt(password);
                                    Bytes.zero(password);
                                    runOnUiThread(new Runnable() {
                                        @Override
                                        public void run() {
                                            showPreview(result);
                                        }
                                    });
                                } catch (Exception e) {
                                    Bytes.zero(password);
                                    runOnUiThread(new Runnable() {
                                        @Override
                                        public void run() {
                                            promptImportPassword(result, R.string.backup_password_wrong);
                                        }
                                    });
                                }
                            }
                        }).start();
                    }
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private void showPreview(final VaultImporter.ParseResult result) {
        final List<VaultRecord> incoming = result.records;
        if (incoming.isEmpty()) {
            showErrorDialog(result);
            return;
        }
        final List<VaultRecord> existing = repository.listRecords();
        int duplicates = 0;
        for (VaultRecord r : incoming) {
            if (ImportPlanner.findDuplicate(r, existing) >= 0) {
                duplicates++;
            }
        }
        final int duplicateCount = duplicates;
        String summary = getString(R.string.import_summary, result.total(), incoming.size(),
                result.errors.size(), duplicates);
        StringBuilder message = new StringBuilder(summary);
        if (!result.errors.isEmpty()) {
            message.append("\n\n");
            StringBuilder errs = new StringBuilder();
            for (int i = 0; i < Math.min(result.errors.size(), MAX_ERRORS_SHOWN); i++) {
                if (i > 0) {
                    errs.append('\n');
                }
                errs.append(result.errors.get(i));
            }
            message.append(getString(R.string.import_error_list,
                    Math.min(result.errors.size(), MAX_ERRORS_SHOWN), errs.toString()));
        }
        new AlertDialog.Builder(this)
                .setTitle(R.string.import_preview)
                .setMessage(message.toString())
                .setPositiveButton(R.string.ok, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        chooseStrategy(result, duplicateCount);
                    }
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private void showErrorDialog(VaultImporter.ParseResult result) {
        StringBuilder message = new StringBuilder(getString(R.string.import_nothing));
        for (int i = 0; i < Math.min(result.errors.size(), 10); i++) {
            message.append('\n').append(result.errors.get(i));
        }
        new AlertDialog.Builder(this)
                .setTitle(R.string.import_errors)
                .setMessage(message.toString())
                .setPositiveButton(R.string.ok, null)
                .show();
    }

    private void chooseStrategy(final VaultImporter.ParseResult result, int duplicateCount) {
        if (duplicateCount == 0) {
            applyImport(result, ImportPlanner.Strategy.ADD_ALL, null);
            return;
        }
        final ImportPlanner.Strategy[] strategies = {
                ImportPlanner.Strategy.ADD_ALL,
                ImportPlanner.Strategy.SKIP_DUPLICATES,
                ImportPlanner.Strategy.OVERWRITE,
                ImportPlanner.Strategy.MERGE,
                ImportPlanner.Strategy.ASK
        };
        String[] labels = {
                getString(R.string.conflict_add_all),
                getString(R.string.conflict_skip),
                getString(R.string.conflict_overwrite),
                getString(R.string.conflict_merge),
                getString(R.string.conflict_ask)
        };
        new AlertDialog.Builder(this)
                .setTitle(R.string.import_conflicts)
                .setSingleChoiceItems(labels, 1, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        dialog.dismiss();
                        if (strategies[which] == ImportPlanner.Strategy.ASK) {
                            startAskLoop(result, 0, new HashMap<Integer, Boolean>());
                        } else {
                            applyImport(result, strategies[which], null);
                        }
                    }
                })
                .show();
    }

    private void startAskLoop(final VaultImporter.ParseResult result, final int startIndex,
                              final Map<Integer, Boolean> decisions) {
        final List<VaultRecord> existing = repository.listRecords();
        for (int i = startIndex; i < result.records.size(); i++) {
            VaultRecord incoming = result.records.get(i);
            int dup = ImportPlanner.findDuplicate(incoming, existing);
            if (dup < 0) {
                continue;
            }
            final int index = i;
            VaultRecord target = existing.get(dup);
            String message = getString(R.string.import_conflict_detail, target.displayName())
                    + "\n\n" + getString(R.string.name) + ": " + incoming.displayName();
            new AlertDialog.Builder(this)
                    .setTitle(R.string.import_conflicts)
                    .setMessage(message)
                    .setPositiveButton(R.string.import_ask_use, new DialogInterface.OnClickListener() {
                        @Override
                        public void onClick(DialogInterface dialog, int which) {
                            decisions.put(index, Boolean.TRUE);
                            startAskLoop(result, index + 1, decisions);
                        }
                    })
                    .setNegativeButton(R.string.import_ask_keep, new DialogInterface.OnClickListener() {
                        @Override
                        public void onClick(DialogInterface dialog, int which) {
                            decisions.put(index, Boolean.FALSE);
                            startAskLoop(result, index + 1, decisions);
                        }
                    })
                    .setCancelable(false)
                    .show();
            return;
        }
        applyImport(result, ImportPlanner.Strategy.ASK, decisions);
    }

    private void applyImport(final VaultImporter.ParseResult result,
                             final ImportPlanner.Strategy strategy,
                             final Map<Integer, Boolean> decisions) {
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    List<VaultRecord> existing = new ArrayList<>(repository.listRecords());
                    ImportPlanner.Plan plan = ImportPlanner.build(
                            new ArrayList<>(result.records), existing, strategy, decisions);
                    if (plan.toWrite.isEmpty()) {
                        runOnUiThread(new Runnable() {
                            @Override
                            public void run() {
                                UiUtil.toast(ImportExportActivity.this, R.string.import_nothing);
                            }
                        });
                        return;
                    }
                    repository.saveImported(plan.toWrite);
                    final int written = plan.toWrite.size();
                    final int skipped = plan.skipped;
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            UiUtil.toast(ImportExportActivity.this,
                                    getString(R.string.import_success) + " (" + written + ")");
                            finish();
                        }
                    });
                } catch (final Exception e) {
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            UiUtil.toast(ImportExportActivity.this,
                                    getString(R.string.import_failed) + ": " + e.getMessage());
                        }
                    });
                }
            }
        }).start();
    }

    // ---------------- 生命周期 ----------------

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (resultCode != RESULT_OK || data == null || data.getData() == null) {
            if (requestCode == REQ_CREATE_TXT || requestCode == REQ_CREATE_JSON) {
                Bytes.zero(pendingPassword);
                clearPendingExport();
            }
            return;
        }
        Uri uri = data.getData();
        if (requestCode == REQ_CREATE_TXT) {
            performExport(uri, false);
        } else if (requestCode == REQ_CREATE_JSON) {
            performExport(uri, true);
        } else if (requestCode == REQ_OPEN) {
            handleImport(uri);
        }
    }

    @Override
    protected void onDestroy() {
        Bytes.zero(pendingPassword);
        super.onDestroy();
    }

    private static void closeQuietly(java.io.Closeable c) {
        if (c != null) {
            try {
                c.close();
            } catch (Exception ignored) {
            }
        }
    }
}
