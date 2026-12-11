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

public class ExportPolicyActivity extends BaseActivity {

    private FieldPolicy policy;
    private Settings settings;
    private final String[] fields = FieldPolicy.ALL_FIELDS;
    private PolicyAdapter adapter;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_policy);
        setTitle(R.string.field_encryption_policy);
        settings = VaultApp.get().settings();
        policy = settings.getFieldPolicy().copy();
        ListView list = findViewById(R.id.policy_list);
        adapter = new PolicyAdapter();
        list.setAdapter(adapter);
    }

    private int labelFor(String field) {
        switch (field) {
            case FieldPolicy.F_NAME:
                return R.string.name;
            case FieldPolicy.F_APP:
                return R.string.app_field;
            case FieldPolicy.F_WEBSITE:
                return R.string.website;
            case FieldPolicy.F_USERNAME:
                return R.string.username;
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
            return fields.length;
        }

        @Override
        public Object getItem(int position) {
            return fields[position];
        }

        @Override
        public long getItemId(int position) {
            return position;
        }

        @Override
        public View getView(final int position, View convertView, ViewGroup parent) {
            View view = convertView;
            if (view == null) {
                view = getLayoutInflater().inflate(R.layout.item_policy, parent, false);
            }
            TextView label = view.findViewById(R.id.policy_label);
            final CheckBox check = view.findViewById(R.id.policy_check);
            final String field = fields[position];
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
