package com.localvault.ui.detail;

import android.content.Intent;
import android.graphics.Typeface;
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

import java.util.ArrayList;
import java.util.List;

public class RecordDetailActivity extends BaseActivity {

    public static final String EXTRA_RECORD_ID = "record_id";

    private static final int TYPE_PLAIN = 0;
    private static final int TYPE_COPY = 1;
    private static final int TYPE_SECRET = 2;
    private static final int TYPE_LINK = 3;

    private VaultRepository repository;
    private VaultRecord record;
    private LinearLayout container;
    private LinearLayout currentCard;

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

        addHero();
        addGroup(R.string.detail_section_account, new FieldSpec[]{
                new FieldSpec(getString(R.string.app_field), record.app, TYPE_COPY),
                new FieldSpec(getString(R.string.website), record.website, TYPE_LINK),
                new FieldSpec(getString(R.string.username), record.username, TYPE_COPY),
                new FieldSpec(getString(R.string.password), record.password, TYPE_SECRET),
                new FieldSpec(getString(R.string.secret_key), record.secret, TYPE_SECRET)
        });
        addGroup(R.string.detail_section_contact, new FieldSpec[]{
                new FieldSpec(getString(R.string.phone), record.phone, TYPE_COPY),
                new FieldSpec(getString(R.string.email), record.email, TYPE_COPY),
                new FieldSpec(getString(R.string.recovery_email), record.recoveryEmail, TYPE_COPY),
                new FieldSpec(getString(R.string.recovery_phone), record.recoveryPhone, TYPE_COPY)
        });
        addGroup(R.string.detail_section_security, new FieldSpec[]{
                new FieldSpec(getString(R.string.two_factor), record.twoFactor, TYPE_COPY),
                new FieldSpec(getString(R.string.two_factor_secret), record.twoFactorSecret, TYPE_SECRET),
                new FieldSpec(getString(R.string.two_factor_recovery), record.twoFactorRecovery, TYPE_SECRET),
                new FieldSpec(getString(R.string.security_question), record.securityQuestion, TYPE_COPY),
                new FieldSpec(getString(R.string.security_answer), record.securityAnswer, TYPE_SECRET)
        });

        if (!record.customFields.isEmpty()) {
            List<FieldSpec> custom = new ArrayList<>();
            for (CustomField f : record.customFields) {
                String label = f.name == null || f.name.isEmpty()
                        ? getString(R.string.custom_fields) : f.name;
                int type = CustomField.TYPE_PASSWORD.equals(f.type) ? TYPE_SECRET
                        : CustomField.TYPE_URL.equals(f.type) ? TYPE_LINK : TYPE_COPY;
                custom.add(new FieldSpec(label, f.value, type));
            }
            addGroup(R.string.custom_fields, custom.toArray(new FieldSpec[0]));
        }

        addGroup(R.string.detail_section_more, new FieldSpec[]{
                new FieldSpec(getString(R.string.registered_at), record.registeredAt, TYPE_COPY),
                new FieldSpec(getString(R.string.status), statusText(record.status), TYPE_PLAIN),
                new FieldSpec(getString(R.string.notes), record.notes, TYPE_COPY),
                new FieldSpec(getString(R.string.tags), record.tagsJoined(), TYPE_COPY)
        });
        addGroup(R.string.detail_section_time, new FieldSpec[]{
                new FieldSpec(getString(R.string.created_at), UiUtil.formatTime(record.createdAt), TYPE_PLAIN),
                new FieldSpec(getString(R.string.updated_at), UiUtil.formatTime(record.updatedAt), TYPE_PLAIN)
        });
    }

    private String statusText(String status) {
        return VaultRecord.STATUS_DELETED.equals(status)
                ? getString(R.string.status_deleted) : getString(R.string.status_normal);
    }

    /** 顶部信息卡：主题名称 + 分类 / 标签 + 最近修改时间。 */
    private void addHero() {
        LinearLayout card = createCard();
        int padding = UiUtil.dp(this, 16);
        card.setPadding(padding, padding, padding, padding);

        TextView name = new TextView(this);
        name.setText(record.displayName());
        name.setTextSize(20);
        name.setTextColor(getResources().getColor(R.color.text_primary));
        name.setTypeface(null, Typeface.BOLD);
        card.addView(name);

        StringBuilder meta = new StringBuilder();
        if (record.category != null && !record.category.trim().isEmpty()) {
            meta.append(record.category.trim());
        }
        String tags = record.tagsJoined();
        if (!tags.isEmpty()) {
            if (meta.length() > 0) {
                meta.append(" · ");
            }
            // 标签过多时顶部信息卡只展示前 3 个，其余折叠为 +N，避免整卡被标签占满
            if (record.tags != null && record.tags.size() > 3) {
                StringBuilder brief = new StringBuilder();
                for (int i = 0; i < 3; i++) {
                    if (i > 0) {
                        brief.append(", ");
                    }
                    brief.append(record.tags.get(i));
                }
                brief.append(" +").append(record.tags.size() - 3);
                meta.append(brief);
            } else {
                meta.append(tags);
            }
        }
        if (meta.length() > 0) {
            TextView metaView = new TextView(this);
            metaView.setText(meta);
            metaView.setTextSize(12);
            metaView.setTextColor(getResources().getColor(R.color.accent));
            metaView.setPadding(0, UiUtil.dp(this, 6), 0, 0);
            card.addView(metaView);
        }

        TextView timeView = new TextView(this);
        timeView.setText(getString(R.string.updated_at) + " · "
                + UiUtil.formatTime(record.updatedAt));
        timeView.setTextSize(11);
        timeView.setTextColor(getResources().getColor(R.color.text_secondary));
        timeView.setPadding(0, UiUtil.dp(this, 4), 0, 0);
        card.addView(timeView);
    }

    private LinearLayout createCard() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackgroundResource(R.drawable.bg_card);
        card.setClipToOutline(true);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        params.bottomMargin = UiUtil.dp(this, 12);
        container.addView(card, params);
        return card;
    }

    private void addSection(int titleRes) {
        TextView tv = new TextView(this);
        tv.setText(titleRes);
        tv.setTextSize(12);
        tv.setTextColor(getResources().getColor(R.color.text_secondary));
        tv.setPadding(UiUtil.dp(this, 6), UiUtil.dp(this, 2), 0, UiUtil.dp(this, 8));
        container.addView(tv);
    }

    private void addGroup(int titleRes, FieldSpec[] specs) {
        List<FieldSpec> visible = new ArrayList<>();
        for (FieldSpec spec : specs) {
            if (spec.value != null && !spec.value.isEmpty()) {
                visible.add(spec);
            }
        }
        if (visible.isEmpty()) {
            return;
        }
        addSection(titleRes);
        currentCard = createCard();
        int horizontal = UiUtil.dp(this, 12);
        currentCard.setPadding(horizontal, UiUtil.dp(this, 4),
                horizontal, UiUtil.dp(this, 4));
        for (FieldSpec spec : visible) {
            addField(spec);
        }
    }

    private void addField(FieldSpec spec) {
        if (currentCard.getChildCount() > 0) {
            View divider = new View(this);
            divider.setBackgroundColor(getResources().getColor(R.color.divider));
            currentCard.addView(divider, new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, 1));
        }

        final String value = spec.value;
        final int type = spec.type;
        View row = LayoutInflater.from(this).inflate(R.layout.item_field, currentCard, false);
        TextView labelView = row.findViewById(R.id.field_label);
        final TextView valueView = row.findViewById(R.id.field_value);
        ImageButton copy = row.findViewById(R.id.field_copy);
        final ImageButton toggle = row.findViewById(R.id.field_toggle);

        labelView.setText(spec.label);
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
                    ClipboardHelper.copySensitive(RecordDetailActivity.this, spec.label, value,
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

        currentCard.addView(row);
    }

    /** 详情页字段：标签 + 值 + 展示类型。 */
    private static final class FieldSpec {
        final String label;
        final String value;
        final int type;

        FieldSpec(String label, String value, int type) {
            this.label = label;
            this.value = value;
            this.type = type;
        }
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
