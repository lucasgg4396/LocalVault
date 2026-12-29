package com.localvault.ui.settings;

import android.os.Bundle;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.CheckBox;
import android.widget.ListView;
import android.widget.TextView;

import com.localvault.R;
import com.localvault.VaultApp;
import com.localvault.settings.FieldPolicy;
import com.localvault.settings.Settings;
import com.localvault.ui.BaseActivity;

import java.util.ArrayList;
import java.util.List;

/**
 * 导出字段加密策略：字段分为「默认加密的敏感字段」与「其余字段」两组。
 *
 * <p>导出弹框只区分明文/加密，加密时完全按本页勾选执行，
 * 不再有“固定敏感字段”这一独立选项。</p>
 */
public class ExportPolicyActivity extends BaseActivity {

    private static final int TYPE_HEADER = 0;
    private static final int TYPE_FIELD = 1;

    /** 列表行：分组标题或单个字段。 */
    private static final class Row {
        final int titleRes;
        final int hintRes;
        final String field;

        Row(int titleRes, int hintRes) {
            this.titleRes = titleRes;
            this.hintRes = hintRes;
            this.field = null;
        }

        Row(String field) {
            this.titleRes = 0;
            this.hintRes = 0;
            this.field = field;
        }

        boolean isHeader() {
            return field == null;
        }
    }

    private FieldPolicy policy;
    private Settings settings;
    private final List<Row> rows = new ArrayList<>();
    private PolicyAdapter adapter;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_policy);
        setTitle(R.string.field_encryption_policy);
        settings = VaultApp.get().settings();
        policy = settings.getFieldPolicy().copy();
        buildRows();
        ListView list = findViewById(R.id.policy_list);
        adapter = new PolicyAdapter();
        list.setAdapter(adapter);
    }

    /** 分组依据固定为默认策略：默认加密的字段在前，其余在后。 */
    private void buildRows() {
        FieldPolicy defaults = FieldPolicy.defaults();
        List<String> sensitive = new ArrayList<>();
        List<String> others = new ArrayList<>();
        for (String field : FieldPolicy.ALL_FIELDS) {
            if (defaults.isEncrypted(field)) {
                sensitive.add(field);
            } else {
                others.add(field);
            }
        }
        rows.add(new Row(R.string.policy_section_sensitive,
                R.string.policy_section_sensitive_hint));
        for (String field : sensitive) {
            rows.add(new Row(field));
        }
        rows.add(new Row(R.string.policy_section_other, R.string.policy_section_other_hint));
        for (String field : others) {
            rows.add(new Row(field));
        }
    }

    private int labelFor(String field) {
        switch (field) {
            case FieldPolicy.F_TOPIC:
                return R.string.topic;
            case FieldPolicy.F_APP:
                return R.string.app_field;
            case FieldPolicy.F_WEBSITE:
                return R.string.website;
            case FieldPolicy.F_LOGIN_NAME:
                return R.string.login_name;
            case FieldPolicy.F_PASSWORD:
                return R.string.password;
            case FieldPolicy.F_SECRET:
                return R.string.secret_key;
            case FieldPolicy.F_PHONE:
                return R.string.phone;
            case FieldPolicy.F_EMAIL:
                return R.string.email;
            case FieldPolicy.F_RECOVERY_EMAIL:
                return R.string.recovery_email;
            case FieldPolicy.F_RECOVERY_PHONE:
                return R.string.recovery_phone;
            case FieldPolicy.F_SECURITY_QUESTION:
                return R.string.security_question;
            case FieldPolicy.F_SECURITY_ANSWER:
                return R.string.security_answer;
            case FieldPolicy.F_TWO_FACTOR:
                return R.string.two_factor;
            case FieldPolicy.F_TWO_FACTOR_SECRET:
                return R.string.two_factor_secret;
            case FieldPolicy.F_TWO_FACTOR_RECOVERY:
                return R.string.two_factor_recovery;
            case FieldPolicy.F_STATUS:
                return R.string.status;
            case FieldPolicy.F_REGISTERED_AT:
                return R.string.registered_at;
            case FieldPolicy.F_NOTES:
                return R.string.notes;
            case FieldPolicy.F_TAGS:
                return R.string.tags;
            default:
                return R.string.custom_fields;
        }
    }

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        getMenuInflater().inflate(R.menu.menu_policy, menu);
        return true;
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        if (item.getItemId() == R.id.action_reset_policy) {
            // 恢复默认即回到“敏感字段全加密、其余全明文”的初始分组勾选
            policy = FieldPolicy.defaults();
            settings.setFieldPolicy(policy);
            adapter.notifyDataSetChanged();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }

    private final class PolicyAdapter extends BaseAdapter {

        @Override
        public int getCount() {
            return rows.size();
        }

        @Override
        public Object getItem(int position) {
            return rows.get(position);
        }

        @Override
        public long getItemId(int position) {
            return position;
        }

        @Override
        public int getViewTypeCount() {
            return 2;
        }

        @Override
        public int getItemViewType(int position) {
            return rows.get(position).isHeader() ? TYPE_HEADER : TYPE_FIELD;
        }

        /** 分组标题不可点击，只有字段行参与勾选。 */
        @Override
        public boolean areAllItemsEnabled() {
            return false;
        }

        @Override
        public boolean isEnabled(int position) {
            return !rows.get(position).isHeader();
        }

        @Override
        public View getView(int position, View convertView, ViewGroup parent) {
            Row row = rows.get(position);
            if (row.isHeader()) {
                View header = convertView;
                if (header == null || header.findViewById(R.id.policy_section_title) == null) {
                    header = getLayoutInflater().inflate(R.layout.item_policy_header, parent, false);
                }
                ((TextView) header.findViewById(R.id.policy_section_title)).setText(row.titleRes);
                ((TextView) header.findViewById(R.id.policy_section_hint)).setText(row.hintRes);
                return header;
            }

            View view = convertView;
            if (view == null || view.findViewById(R.id.policy_label) == null) {
                view = getLayoutInflater().inflate(R.layout.item_policy, parent, false);
            }
            TextView label = view.findViewById(R.id.policy_label);
            final CheckBox check = view.findViewById(R.id.policy_check);
            final String field = row.field;
            label.setText(labelFor(field));
            check.setChecked(policy.isEncrypted(field));
            view.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    boolean next = !policy.isEncrypted(field);
                    policy.setEncrypted(field, next);
                    check.setChecked(next);
                    settings.setFieldPolicy(policy);
                }
            });
            return view;
        }
    }
}