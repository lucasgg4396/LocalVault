package com.localvault.ui.edit;

import android.app.AlertDialog;
import android.content.DialogInterface;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.KeyEvent;
import android.view.LayoutInflater;
import android.view.Menu;
import android.view.MenuItem;
import android.view.MotionEvent;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.ArrayAdapter;
import android.widget.AutoCompleteTextView;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.Spinner;
import android.widget.TextView;

import com.localvault.R;
import com.localvault.VaultApp;
import com.localvault.codec.RecordCodec;
import com.localvault.importexport.ImportPlanner;
import com.localvault.model.CustomField;
import com.localvault.model.VaultRecord;
import com.localvault.repository.VaultRepository;
import com.localvault.ui.BaseActivity;
import com.localvault.ui.widget.FlowLayout;
import com.localvault.util.TagUtils;
import com.localvault.util.UiUtil;

import org.json.JSONException;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class RecordEditActivity extends BaseActivity {

    public static final String EXTRA_RECORD_ID = "record_id";
    public static final String EXTRA_COPY_OF = "copy_of";

    private static final String[] TYPE_VALUES = {
            CustomField.TYPE_TEXT, CustomField.TYPE_PASSWORD, CustomField.TYPE_URL,
            CustomField.TYPE_EMAIL, CustomField.TYPE_PHONE, CustomField.TYPE_MULTILINE
    };

    private static final String[] STATUS_VALUES = {
            VaultRecord.STATUS_NORMAL, VaultRecord.STATUS_DELETED
    };

    private VaultRepository repository;
    private VaultRecord record;
    private boolean isNew;
    /** 保存中标记，避免重复点击保存生成重复记录。 */
    private boolean saving;

    private EditText topicInput;
    private TextView topicError;
    private AutoCompleteTextView categoryInput;
    private EditText appInput;
    private EditText websiteInput;
    private EditText loginNameInput;
    private TextView loginNameError;
    private EditText passwordInput;
    private TextView passwordError;
    private EditText secretInput;
    private EditText phoneInput;
    private EditText emailInput;
    private EditText recoveryEmailInput;
    private EditText recoveryPhoneInput;
    private EditText securityQuestionInput;
    private EditText securityAnswerInput;
    private EditText twoFactorInput;
    private EditText twoFactorSecretInput;
    private EditText twoFactorRecoveryInput;
    private EditText registeredAtInput;
    private Spinner statusInput;
    private EditText notesInput;
    private EditText tagsInput;
    private FlowLayout tagContainer;
    private final List<String> editTags = new ArrayList<>();
    private LinearLayout customContainer;

    private String initialSignature;
    /** 载入时的账号标识，用于判断本次保存是否改动了主题 / 登录名。 */
    private String originalTopic;
    private String originalLoginName;
    /** 判重红字是否正在显示，任意输入变化后收起。 */
    private boolean duplicateHintShown;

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
        originalTopic = record.topic;
        originalLoginName = record.loginName;
        fillForm();

        ArrayAdapter<String> categoryAdapter = new ArrayAdapter<>(this,
                android.R.layout.simple_dropdown_item_1line, repository.listCategories());
        categoryInput.setAdapter(categoryAdapter);
        categoryInput.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                categoryInput.showDropDown();
            }
        });

        ArrayAdapter<String> statusAdapter = new ArrayAdapter<>(this,
                android.R.layout.simple_spinner_item,
                new String[]{getString(R.string.status_normal), getString(R.string.status_deleted)});
        statusAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        statusInput.setAdapter(statusAdapter);
        statusInput.setSelection(VaultRecord.STATUS_DELETED.equals(record.status) ? 1 : 0);

        // 密码不合规时在输入框下方显示红字提示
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

        refreshPasswordError();

        // 必填项改用输入框下方红字提示，重新输入内容即消失
        topicInput.addTextChangedListener(hideErrorWatcher(topicError));
        topicInput.addTextChangedListener(clearDuplicateHintWatcher());
        loginNameInput.addTextChangedListener(hideErrorWatcher(loginNameError));
        loginNameInput.addTextChangedListener(clearDuplicateHintWatcher());

        // 备注高度自适应，但最大不超过屏幕的 60%，超出后内部滚动
        int lineHeight = Math.max(notesInput.getLineHeight(), UiUtil.dp(this, 20));
        int screenHeight = getResources().getDisplayMetrics().heightPixels;
        int maxLines = Math.max(4, (int) (screenHeight * 0.6f / lineHeight));
        notesInput.setMaxLines(maxLines);
        notesInput.setVerticalScrollBarEnabled(true);
        notesInput.setOnTouchListener(new View.OnTouchListener() {
            @Override
            public boolean onTouch(View v, MotionEvent event) {
                android.text.Layout layout = notesInput.getLayout();
                boolean scrollable = layout != null && notesInput.getHeight() > 0
                        && layout.getHeight() > notesInput.getHeight()
                        - notesInput.getCompoundPaddingTop() - notesInput.getCompoundPaddingBottom();
                v.getParent().requestDisallowInterceptTouchEvent(scrollable);
                return false;
            }
        });

        findViewById(R.id.add_custom_field).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                addCustomFieldRow(new CustomField());
            }
        });
        findViewById(R.id.generate_password).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                UiUtil.showPasswordGenerator(RecordEditActivity.this, passwordInput);
            }
        });

        initialSignature = signature();
    }

    private void bindViews() {
        topicInput = findViewById(R.id.edit_topic);
        topicError = findViewById(R.id.edit_topic_error);
        categoryInput = findViewById(R.id.edit_category);
        appInput = findViewById(R.id.edit_app);
        websiteInput = findViewById(R.id.edit_website);
        loginNameInput = findViewById(R.id.edit_login_name);
        loginNameError = findViewById(R.id.edit_login_name_error);
        passwordInput = findViewById(R.id.edit_password);
        passwordError = findViewById(R.id.edit_password_error);
        secretInput = findViewById(R.id.edit_secret);
        phoneInput = findViewById(R.id.edit_phone);
        emailInput = findViewById(R.id.edit_email);
        recoveryEmailInput = findViewById(R.id.edit_recovery_email);
        recoveryPhoneInput = findViewById(R.id.edit_recovery_phone);
        securityQuestionInput = findViewById(R.id.edit_security_question);
        securityAnswerInput = findViewById(R.id.edit_security_answer);
        twoFactorInput = findViewById(R.id.edit_two_factor);
        twoFactorSecretInput = findViewById(R.id.edit_two_factor_secret);
        twoFactorRecoveryInput = findViewById(R.id.edit_two_factor_recovery);
        registeredAtInput = findViewById(R.id.edit_registered_at);
        statusInput = findViewById(R.id.edit_status);
        notesInput = findViewById(R.id.edit_notes);
        tagsInput = findViewById(R.id.edit_tags);
        tagContainer = findViewById(R.id.tag_container);
        setupTagInput();
        customContainer = findViewById(R.id.custom_fields_container);
        ImageButton togglePassword = findViewById(R.id.toggle_password);
        togglePassword.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                togglePasswordVisibility((ImageButton) v);
            }
        });
    }

    private void togglePasswordVisibility(ImageButton button) {
        boolean visible = !(passwordInput.getTransformationMethod()
                instanceof android.text.method.PasswordTransformationMethod);
        int selection = Math.min(passwordInput.getSelectionEnd(), passwordInput.length());
        if (visible) {
            passwordInput.setInputType(android.text.InputType.TYPE_CLASS_TEXT
                    | android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);
            button.setImageResource(R.drawable.ic_eye_off);
            button.setContentDescription(getString(R.string.show_password));
        } else {
            passwordInput.setInputType(android.text.InputType.TYPE_CLASS_TEXT
                    | android.text.InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD);
            button.setImageResource(R.drawable.ic_eye);
            button.setContentDescription(getString(R.string.hide_password));
        }
        passwordInput.setSelection(selection);
    }

    private void setupTagInput() {
        tagsInput.setOnEditorActionListener(new TextView.OnEditorActionListener() {
            @Override
            public boolean onEditorAction(TextView v, int actionId, KeyEvent event) {
                if (actionId == EditorInfo.IME_ACTION_DONE
                        || (event != null && event.getKeyCode() == KeyEvent.KEYCODE_ENTER
                        && event.getAction() == KeyEvent.ACTION_DOWN)) {
                    commitTagInput();
                    return true;
                }
                return false;
            }
        });
        tagsInput.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                String text = s.toString();
                if (text.indexOf(',') >= 0 || text.indexOf('，') >= 0) {
                    commitTagInput();
                }
            }

            @Override
            public void afterTextChanged(Editable s) {
            }
        });
    }

    /** 把输入框里的内容按半角 / 全角逗号拆成标签块。 */
    private void commitTagInput() {
        String text = tagsInput.getText().toString();
        if (text.trim().isEmpty()) {
            return;
        }
        for (String part : TagUtils.split(text)) {
            addTag(part);
        }
        tagsInput.setText("");
    }

    private void addTag(String raw) {
        String tag = raw == null ? "" : raw.trim();
        if (tag.isEmpty()) {
            return;
        }
        for (String existing : editTags) {
            if (existing.equalsIgnoreCase(tag)) {
                return;
            }
        }
        editTags.add(tag);
        tagContainer.addView(createTagChip(tag));
    }

    private TextView createTagChip(final String tag) {
        TextView chip = new TextView(this);
        chip.setText(tag + "  ×");
        chip.setTextSize(12);
        chip.setTextColor(getResources().getColor(R.color.chip_tag_text));
        chip.setBackgroundResource(R.drawable.bg_chip_tag);
        chip.setPadding(UiUtil.dp(this, 10), UiUtil.dp(this, 5),
                UiUtil.dp(this, 10), UiUtil.dp(this, 5));
        chip.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                editTags.remove(tag);
                tagContainer.removeView(v);
            }
        });
        return chip;
    }

    private void fillForm() {
        topicInput.setText(record.topic);
        categoryInput.setText(record.category);
        appInput.setText(record.app);
        websiteInput.setText(record.website);
        loginNameInput.setText(record.loginName);
        passwordInput.setText(record.password);
        secretInput.setText(record.secret);
        phoneInput.setText(record.phone);
        emailInput.setText(record.email);
        recoveryEmailInput.setText(record.recoveryEmail);
        recoveryPhoneInput.setText(record.recoveryPhone);
        securityQuestionInput.setText(record.securityQuestion);
        securityAnswerInput.setText(record.securityAnswer);
        twoFactorInput.setText(record.twoFactor);
        twoFactorSecretInput.setText(record.twoFactorSecret);
        twoFactorRecoveryInput.setText(record.twoFactorRecovery);
        registeredAtInput.setText(record.registeredAt);
        notesInput.setText(record.notes);
        tagsInput.setText("");
        editTags.clear();
        tagContainer.removeAllViews();
        if (record.tags != null) {
            for (String tag : record.tags) {
                addTag(tag);
            }
        }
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
        value.setMinLines(CustomField.TYPE_MULTILINE.equals(field.type) ? 3 : 1);
        type.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(android.widget.AdapterView<?> parent, View view,
                                       int position, long id) {
                value.setMinLines(CustomField.TYPE_MULTILINE.equals(TYPE_VALUES[position]) ? 3 : 1);
            }

            @Override
            public void onNothingSelected(android.widget.AdapterView<?> parent) {
            }
        });
        encrypt.setChecked(field.encryptOnExport);
        row.setTag(field.id);

        remove.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                new AlertDialog.Builder(RecordEditActivity.this)
                        .setMessage(R.string.custom_field_delete_confirm)
                        .setNegativeButton(R.string.cancel, null)
                        .setPositiveButton(R.string.delete, new DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(DialogInterface dialog, int which) {
                                customContainer.removeView(row);
                            }
                        })
                        .show();
            }
        });
        customContainer.addView(row);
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
        r.topic = topicInput.getText().toString().trim();
        r.category = categoryInput.getText().toString().trim();
        r.app = appInput.getText().toString().trim();
        r.website = websiteInput.getText().toString().trim();
        r.loginName = loginNameInput.getText().toString().trim();
        r.password = passwordInput.getText().toString();
        r.secret = secretInput.getText().toString();
        r.phone = phoneInput.getText().toString().trim();
        r.email = emailInput.getText().toString().trim();
        r.recoveryEmail = recoveryEmailInput.getText().toString().trim();
        r.recoveryPhone = recoveryPhoneInput.getText().toString().trim();
        r.securityQuestion = securityQuestionInput.getText().toString().trim();
        r.securityAnswer = securityAnswerInput.getText().toString().trim();
        r.twoFactor = twoFactorInput.getText().toString().trim();
        r.twoFactorSecret = twoFactorSecretInput.getText().toString();
        r.twoFactorRecovery = twoFactorRecoveryInput.getText().toString();
        r.registeredAt = registeredAtInput.getText().toString().trim();
        r.status = STATUS_VALUES[Math.max(statusInput.getSelectedItemPosition(), 0)];
        r.notes = notesInput.getText().toString();
        r.tags = new ArrayList<>();
        commitTagInput();
        r.tags.addAll(editTags);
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

    private boolean isPasswordValid(String password) {
        return UiUtil.passwordFormatError(password, 0) == 0;
    }

    /** 输入内容后自动收起对应的必填红字提示。 */
    private TextWatcher hideErrorWatcher(final TextView error) {
        return new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                if (error.getVisibility() == View.VISIBLE && !s.toString().trim().isEmpty()) {
                    error.setVisibility(View.GONE);
                }
            }
        };
    }

    /** 主题或登录名变化后收起判重红字。 */
    private TextWatcher clearDuplicateHintWatcher() {
        return new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                if (duplicateHintShown) {
                    duplicateHintShown = false;
                    loginNameError.setVisibility(View.GONE);
                }
            }
        };
    }

    /**
     * 主题 + 登录名是账号唯一标识：新增（含复制）必然判重；
     * 编辑仅在标识被改动时判重，避免既有的历史重复记录无法保存。
     */
    private boolean duplicatesExisting(VaultRecord candidate) {
        if (!isNew && sameIdentity(originalTopic, candidate.topic)
                && sameIdentity(originalLoginName, candidate.loginName)) {
            return false;
        }
        for (VaultRecord other : repository.listRecords()) {
            if (other.id.equals(candidate.id)) {
                continue;
            }
            if (ImportPlanner.isDuplicate(candidate, other)) {
                return true;
            }
        }
        return false;
    }

    private static boolean sameIdentity(String a, String b) {
        return norm(a).equals(norm(b));
    }

    private static String norm(String s) {
        return s == null ? "" : s.trim().toLowerCase(Locale.ROOT);
    }

    private void refreshPasswordError() {
        if (isPasswordValid(passwordInput.getText().toString())) {
            passwordError.setVisibility(View.GONE);
        } else {
            passwordError.setText(R.string.password_invalid_chars);
            passwordError.setVisibility(View.VISIBLE);
        }
    }

    private void save() {
        if (saving) {
            return;
        }
        VaultRecord updated = collectRecord();
        if (!isPasswordValid(updated.password)) {
            refreshPasswordError();
            passwordInput.requestFocus();
            return;
        }
        boolean topicMissing = updated.topic.isEmpty();
        boolean loginMissing = updated.loginName.isEmpty();
        duplicateHintShown = false;
        topicError.setVisibility(topicMissing ? View.VISIBLE : View.GONE);
        loginNameError.setVisibility(loginMissing ? View.VISIBLE : View.GONE);
        if (topicMissing || loginMissing) {
            if (topicMissing) {
                topicError.setText(R.string.topic_required);
                topicInput.requestFocus();
            }
            if (loginMissing) {
                loginNameError.setText(R.string.login_name_required);
                loginNameInput.requestFocus();
            }
            return;
        }
        if (duplicatesExisting(updated)) {
            duplicateHintShown = true;
            loginNameError.setText(R.string.duplicate_identity);
            loginNameError.setVisibility(View.VISIBLE);
            loginNameInput.requestFocus();
            return;
        }
        saving = true;
        try {
            repository.saveRecord(updated);
            UiUtil.toast(this, R.string.record_saved);
            finish();
        } catch (Exception e) {
            saving = false;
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
