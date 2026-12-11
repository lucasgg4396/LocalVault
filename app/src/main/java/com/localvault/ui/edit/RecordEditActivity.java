package com.localvault.ui.edit;

import android.app.AlertDialog;
import android.content.DialogInterface;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.AutoCompleteTextView;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.Spinner;
import android.widget.TextView;

import com.localvault.R;
import com.localvault.VaultApp;
import com.localvault.codec.RecordCodec;
import com.localvault.model.CustomField;
import com.localvault.model.VaultRecord;
import com.localvault.repository.VaultRepository;
import com.localvault.ui.BaseActivity;
import com.localvault.util.PasswordGenerator;
import com.localvault.util.UiUtil;

import org.json.JSONException;

import java.util.ArrayList;
import java.util.List;

public class RecordEditActivity extends BaseActivity {

    public static final String EXTRA_RECORD_ID = "record_id";
    public static final String EXTRA_COPY_OF = "copy_of";

    private static final String[] TYPE_VALUES = {
            CustomField.TYPE_TEXT, CustomField.TYPE_PASSWORD, CustomField.TYPE_URL,
            CustomField.TYPE_EMAIL, CustomField.TYPE_PHONE, CustomField.TYPE_MULTILINE
    };

    private VaultRepository repository;
    private VaultRecord record;
    private boolean isNew;

    private EditText nameInput;
    private AutoCompleteTextView categoryInput;
    private EditText appInput;
    private EditText websiteInput;
    private EditText usernameInput;
    private EditText passwordInput;
    private EditText phoneInput;
    private EditText emailInput;
    private EditText recoveryEmailInput;
    private EditText recoveryPhoneInput;
    private EditText securityQuestionInput;
    private EditText securityAnswerInput;
    private EditText notesInput;
    private EditText tagsInput;
    private LinearLayout customContainer;

    private String initialSignature;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_edit);

        repository = VaultApp.get().repository();
        if (!repository.isUnlocked()) {
            return;
        }

        bindViews();

        String id = getIntent().getStringExtra(EXTRA_RECORD_ID);
        String copyOf = getIntent().getStringExtra(EXTRA_COPY_OF);
        if (id != null) {
            record = repository.getRecord(id);
            isNew = false;
        }
        if (record == null && copyOf != null) {
            VaultRecord source = repository.getRecord(copyOf);
            if (source != null) {
                record = source.shallowCopyWithNewId();
                isNew = true;
            }
        }
        if (record == null) {
            record = new VaultRecord();
            isNew = true;
        }

        setTitle(isNew ? R.string.add_record : R.string.edit_record);
        fillForm();

        ArrayAdapter<String> categoryAdapter = new ArrayAdapter<>(this,
                android.R.layout.simple_dropdown_item_1line, repository.listCategories());
        categoryInput.setAdapter(categoryAdapter);

        findViewById(R.id.add_custom_field).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                addCustomFieldRow(new CustomField());
            }
        });
        findViewById(R.id.generate_password).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showPasswordGenerator();
            }
        });

        initialSignature = signature();
    }

    private void bindViews() {
        nameInput = findViewById(R.id.edit_name);
        categoryInput = findViewById(R.id.edit_category);
        appInput = findViewById(R.id.edit_app);
        websiteInput = findViewById(R.id.edit_website);
        usernameInput = findViewById(R.id.edit_username);
        passwordInput = findViewById(R.id.edit_password);
        phoneInput = findViewById(R.id.edit_phone);
        emailInput = findViewById(R.id.edit_email);
        recoveryEmailInput = findViewById(R.id.edit_recovery_email);
        recoveryPhoneInput = findViewById(R.id.edit_recovery_phone);
        securityQuestionInput = findViewById(R.id.edit_security_question);
        securityAnswerInput = findViewById(R.id.edit_security_answer);
        notesInput = findViewById(R.id.edit_notes);
        tagsInput = findViewById(R.id.edit_tags);
        customContainer = findViewById(R.id.custom_fields_container);
    }

    private void fillForm() {
        nameInput.setText(record.name);
        categoryInput.setText(record.category);
        appInput.setText(record.app);
        websiteInput.setText(record.website);
        usernameInput.setText(record.username);
        passwordInput.setText(record.password);
        phoneInput.setText(record.phone);
        emailInput.setText(record.email);
        recoveryEmailInput.setText(record.recoveryEmail);
        recoveryPhoneInput.setText(record.recoveryPhone);
        securityQuestionInput.setText(record.securityQuestion);
        securityAnswerInput.setText(record.securityAnswer);
        notesInput.setText(record.notes);
        tagsInput.setText(record.tagsJoined());
        customContainer.removeAllViews();
        for (CustomField f : record.customFields) {
            addCustomFieldRow(f);
        }
    }

    private void addCustomFieldRow(CustomField field) {
        final View row = LayoutInflater.from(this)
                .inflate(R.layout.item_custom_field_edit, customContainer, false);
        EditText name = row.findViewById(R.id.cf_name);
        EditText value = row.findViewById(R.id.cf_value);
        Spinner type = row.findViewById(R.id.cf_type);
        CheckBox encrypt = row.findViewById(R.id.cf_encrypt);
        ImageButton remove = row.findViewById(R.id.cf_remove);

        List<String> labels = new ArrayList<>();
        labels.add(getString(R.string.custom_field_type_text));
        labels.add(getString(R.string.custom_field_type_password));
        labels.add(getString(R.string.custom_field_type_url));
        labels.add(getString(R.string.custom_field_type_email));
        labels.add(getString(R.string.custom_field_type_phone));
        labels.add(getString(R.string.custom_field_type_multiline));
        ArrayAdapter<String> adapter = new ArrayAdapter<>(this,
                android.R.layout.simple_spinner_item, labels);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        type.setAdapter(adapter);

        name.setText(field.name);
        value.setText(field.value);
        int typeIndex = 0;
        for (int i = 0; i < TYPE_VALUES.length; i++) {
            if (TYPE_VALUES[i].equals(field.type)) {
                typeIndex = i;
                break;
            }
        }
        type.setSelection(typeIndex);
        encrypt.setChecked(field.encryptOnExport);
        row.setTag(field.id);

        remove.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                customContainer.removeView(row);
            }
        });
        customContainer.addView(row);
    }

    private void showPasswordGenerator() {
        View view = LayoutInflater.from(this).inflate(R.layout.dialog_password_generator, null);
        final EditText preview = view.findViewById(R.id.generated_password);
        final SeekBar seek = view.findViewById(R.id.length_seek);
        final TextView lengthLabel = view.findViewById(R.id.length_label);
        final CheckBox upper = view.findViewById(R.id.option_upper);
        final CheckBox lower = view.findViewById(R.id.option_lower);
        final CheckBox digits = view.findViewById(R.id.option_digits);
        final CheckBox symbols = view.findViewById(R.id.option_symbols);
        seek.setProgress(20);

        final Runnable regenerate = new Runnable() {
            @Override
            public void run() {
                int length = Math.max(seek.getProgress(), 6);
                lengthLabel.setText(getString(R.string.length) + ": " + length);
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
                    lengthLabel.setText(getString(R.string.length) + ": " + Math.max(progress, 6));
                }
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
                regenerate.run();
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

        new AlertDialog.Builder(this)
                .setTitle(R.string.generated_password)
                .setView(view)
                .setPositiveButton(R.string.use_password, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        passwordInput.setText(preview.getText().toString());
                    }
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private String signature() {
        try {
            return RecordCodec.toJsonString(collectRecord()).replaceAll("\"updatedAt\":\\d+", "");
        } catch (JSONException e) {
            return "";
        }
    }

    private VaultRecord collectRecord() {
        VaultRecord r = new VaultRecord();
        r.id = record.id;
        r.createdAt = record.createdAt;
        r.name = nameInput.getText().toString().trim();
        r.category = categoryInput.getText().toString().trim();
        r.app = appInput.getText().toString().trim();
        r.website = websiteInput.getText().toString().trim();
        r.username = usernameInput.getText().toString().trim();
        r.password = passwordInput.getText().toString();
        r.phone = phoneInput.getText().toString().trim();
        r.email = emailInput.getText().toString().trim();
        r.recoveryEmail = recoveryEmailInput.getText().toString().trim();
        r.recoveryPhone = recoveryPhoneInput.getText().toString().trim();
        r.securityQuestion = securityQuestionInput.getText().toString().trim();
        r.securityAnswer = securityAnswerInput.getText().toString().trim();
        r.notes = notesInput.getText().toString();
        r.tags = new ArrayList<>();
        for (String tag : tagsInput.getText().toString().split("[,，]")) {
            if (!tag.trim().isEmpty()) {
                r.tags.add(tag.trim());
            }
        }
        r.customFields = new ArrayList<>();
        for (int i = 0; i < customContainer.getChildCount(); i++) {
            View row = customContainer.getChildAt(i);
            String name = ((EditText) row.findViewById(R.id.cf_name)).getText().toString().trim();
            String value = ((EditText) row.findViewById(R.id.cf_value)).getText().toString();
            if (name.isEmpty() && value.trim().isEmpty()) {
                continue;
            }
            CustomField f = new CustomField();
            Object tag = row.getTag();
            if (tag instanceof String && !((String) tag).isEmpty()) {
                f.id = (String) tag;
            }
            f.name = name;
            f.value = value;
            f.type = TYPE_VALUES[((Spinner) row.findViewById(R.id.cf_type)).getSelectedItemPosition()];
            f.encryptOnExport = ((CheckBox) row.findViewById(R.id.cf_encrypt)).isChecked();
            r.customFields.add(f);
        }
        return r;
    }

    private void save() {
        VaultRecord updated = collectRecord();
        if (updated.name.isEmpty() && updated.website.isEmpty() && updated.username.isEmpty()) {
            UiUtil.toast(this, R.string.name_required);
            return;
        }
        try {
            repository.saveRecord(updated);
            UiUtil.toast(this, R.string.record_saved);
            finish();
        } catch (Exception e) {
            UiUtil.toast(this, "保存失败：" + e.getMessage());
        }
    }

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        getMenuInflater().inflate(R.menu.menu_edit, menu);
        return true;
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        if (item.getItemId() == R.id.action_save) {
            save();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }

    @Override
    public void onBackPressed() {
        if (!signature().equals(initialSignature)) {
            new AlertDialog.Builder(this)
                    .setTitle(R.string.unsaved_changes_title)
                    .setMessage(R.string.unsaved_changes_message)
                    .setPositiveButton(R.string.discard, new DialogInterface.OnClickListener() {
                        @Override
                        public void onClick(DialogInterface dialog, int which) {
                            finish();
                        }
                    })
                    .setNegativeButton(R.string.keep_editing, null)
                    .show();
            return;
        }
        super.onBackPressed();
    }
}
