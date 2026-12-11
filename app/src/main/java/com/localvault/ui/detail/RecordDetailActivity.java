package com.localvault.ui.detail;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.localvault.R;
import com.localvault.VaultApp;
import com.localvault.model.CustomField;
import com.localvault.model.VaultRecord;
import com.localvault.repository.VaultRepository;
import com.localvault.ui.BaseActivity;
import com.localvault.ui.edit.RecordEditActivity;
import com.localvault.util.ClipboardHelper;
import com.localvault.util.UiUtil;

public class RecordDetailActivity extends BaseActivity {

    public static final String EXTRA_RECORD_ID = "record_id";

    private static final int TYPE_PLAIN = 0;
    private static final int TYPE_COPY = 1;
    private static final int TYPE_SECRET = 2;
    private static final int TYPE_LINK = 3;

    private VaultRepository repository;
    private VaultRecord record;
    private LinearLayout container;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_detail);
        setTitle(R.string.detail_title);

        repository = VaultApp.get().repository();
        if (!repository.isUnlocked()) {
            return;
        }
        String id = getIntent().getStringExtra(EXTRA_RECORD_ID);
        record = id == null ? null : repository.getRecord(id);
        if (record == null) {
            finish();
            return;
        }
        container = findViewById(R.id.detail_container);
        render();
    }

    private void render() {
        container.removeAllViews();
        setTitle(record.displayName());

        addField(getString(R.string.name), record.name, TYPE_COPY);
        addField(getString(R.string.category), record.category, TYPE_COPY);
        addField(getString(R.string.app_field), record.app, TYPE_COPY);
        addField(getString(R.string.website), record.website, TYPE_LINK);
        addField(getString(R.string.username), record.username, TYPE_COPY);
        addField(getString(R.string.password), record.password, TYPE_SECRET);
        addField(getString(R.string.secret_key), record.secret, TYPE_SECRET);
        addField(getString(R.string.phone), record.phone, TYPE_COPY);
        addField(getString(R.string.email), record.email, TYPE_COPY);
        addField(getString(R.string.recovery_email), record.recoveryEmail, TYPE_COPY);
        addField(getString(R.string.recovery_phone), record.recoveryPhone, TYPE_COPY);
        addField(getString(R.string.two_factor), record.twoFactor, TYPE_COPY);
        addField(getString(R.string.two_factor_secret), record.twoFactorSecret, TYPE_SECRET);
        addField(getString(R.string.two_factor_recovery), record.twoFactorRecovery, TYPE_SECRET);
        addField(getString(R.string.security_question), record.securityQuestion, TYPE_COPY);
        addField(getString(R.string.security_answer), record.securityAnswer, TYPE_SECRET);
        addField(getString(R.string.registered_at), record.registeredAt, TYPE_COPY);
        addField(getString(R.string.status), statusText(record.status), TYPE_PLAIN);
        addField(getString(R.string.notes), record.notes, TYPE_COPY);
        addField(getString(R.string.tags), record.tagsJoined(), TYPE_COPY);

        if (!record.customFields.isEmpty()) {
            addSection(getString(R.string.custom_fields));
            for (CustomField f : record.customFields) {
                String label = f.name == null || f.name.isEmpty() ? getString(R.string.custom_fields) : f.name;
                if (CustomField.TYPE_PASSWORD.equals(f.type)) {
                    addField(label, f.value, TYPE_SECRET);
                } else if (CustomField.TYPE_URL.equals(f.type)) {
                    addField(label, f.value, TYPE_LINK);
                } else {
                    addField(label, f.value, TYPE_COPY);
                }
            }
        }

        addSection(getString(R.string.created_at) + " · " + getString(R.string.updated_at));
        addField(getString(R.string.created_at), UiUtil.formatTime(record.createdAt), TYPE_PLAIN);
        addField(getString(R.string.updated_at), UiUtil.formatTime(record.updatedAt), TYPE_PLAIN);
    }

    private String statusText(String status) {
        return VaultRecord.STATUS_DELETED.equals(status)
                ? getString(R.string.status_deleted) : getString(R.string.status_normal);
    }

    private void addSection(String title) {
        View divider = new View(this);
        divider.setBackgroundColor(getResources().getColor(R.color.divider));
        LinearLayout.LayoutParams dp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, UiUtil.dp(this, 1));
        dp.topMargin = UiUtil.dp(this, 10);
        container.addView(divider, dp);

        TextView tv = new TextView(this);
        tv.setText(title);
        tv.setTextSize(13);
        tv.setTextColor(getResources().getColor(R.color.text_secondary));
        tv.setPadding(0, UiUtil.dp(this, 14), 0, UiUtil.dp(this, 4));
        container.addView(tv);
    }

    private void addField(String label, final String value, final int type) {
        if ((value == null || value.isEmpty()) && type != TYPE_SECRET) {
            return;
        }
        if (value == null || value.isEmpty()) {
            return;
        }
        View row = LayoutInflater.from(this).inflate(R.layout.item_field, container, false);
        TextView labelView = row.findViewById(R.id.field_label);
        final TextView valueView = row.findViewById(R.id.field_value);
        ImageButton copy = row.findViewById(R.id.field_copy);
        final ImageButton toggle = row.findViewById(R.id.field_toggle);

        labelView.setText(label);
        valueView.setText(type == TYPE_SECRET ? UiUtil.mask(value) : value);

        if (type == TYPE_LINK) {
            valueView.setTextColor(getResources().getColor(R.color.accent));
            valueView.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    openLink(value);
                }
            });
        }

        if (type == TYPE_COPY || type == TYPE_SECRET || type == TYPE_LINK) {
            copy.setVisibility(View.VISIBLE);
            copy.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    ClipboardHelper.copySensitive(RecordDetailActivity.this, label, value,
                            VaultApp.get().settings().getClipboardSeconds());
                }
            });
        }

        if (type == TYPE_SECRET) {
            toggle.setVisibility(View.VISIBLE);
            toggle.setTag(Boolean.FALSE);
            toggle.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    boolean shown = Boolean.TRUE.equals(toggle.getTag());
                    if (shown) {
                        valueView.setText(UiUtil.mask(value));
                        toggle.setImageResource(R.drawable.ic_visibility);
                        toggle.setContentDescription(getString(R.string.show_password));
                    } else {
                        valueView.setText(value);
                        toggle.setImageResource(R.drawable.ic_visibility_off);
                        toggle.setContentDescription(getString(R.string.hide_password));
                    }
                    toggle.setTag(!shown);
                }
            });
        }

        container.addView(row);

        View divider = new View(this);
        divider.setBackgroundColor(getResources().getColor(R.color.divider));
        container.addView(divider, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 1));
    }

    private void openLink(String website) {
        String url = website.trim();
        if (TextUtils.isEmpty(url)) {
            return;
        }
        if (!url.matches("(?i)^https?://.*")) {
            url = "https://" + url;
        }
        try {
            Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
            startActivity(intent);
        } catch (Exception e) {
            UiUtil.toast(this, R.string.website_open_hint);
        }
    }

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        getMenuInflater().inflate(R.menu.menu_detail, menu);
        return true;
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        int id = item.getItemId();
        if (id == R.id.action_edit) {
            Intent intent = new Intent(this, RecordEditActivity.class);
            intent.putExtra(RecordEditActivity.EXTRA_RECORD_ID, record.id);
            startActivity(intent);
            return true;
        } else if (id == R.id.action_duplicate) {
            Intent intent = new Intent(this, RecordEditActivity.class);
            intent.putExtra(RecordEditActivity.EXTRA_COPY_OF, record.id);
            startActivity(intent);
            return true;
        } else if (id == R.id.action_delete) {
            confirmDelete();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }

    private void confirmDelete() {
        new android.app.AlertDialog.Builder(this)
                .setTitle(R.string.delete_confirm_title)
                .setMessage(R.string.delete_confirm_message)
                .setPositiveButton(R.string.delete, new android.content.DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(android.content.DialogInterface dialog, int which) {
                        try {
                            repository.deleteRecord(record.id);
                            UiUtil.toast(RecordDetailActivity.this, R.string.record_deleted);
                            finish();
                        } catch (Exception e) {
                            UiUtil.toast(RecordDetailActivity.this, R.string.delete + " " + e.getMessage());
                        }
                    }
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (!repository.isUnlocked()) {
            return;
        }
        if (record == null) {
            finish();
            return;
        }
        VaultRecord latest = repository.getRecord(record.id);
        if (latest == null) {
            finish();
            return;
        }
        record = latest;
        render();
    }
}
