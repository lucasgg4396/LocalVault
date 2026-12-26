package com.localvault.ui.settings;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.localvault.R;
import com.localvault.ui.BaseActivity;
import com.localvault.util.UiUtil;

import java.util.ArrayList;
import java.util.Arrays;

/**
 * 二级选项页：替代 AlertDialog 的单选弹窗。
 * 点击任一项立即生效并返回，当前值右侧打勾。
 */
public class OptionPickerActivity extends BaseActivity {

    public static final String EXTRA_TITLE = "extra_title";
    public static final String EXTRA_LABELS = "extra_labels";
    public static final String EXTRA_SELECTED = "extra_selected";

    public static Intent intent(Context context, String title, String[] labels, int selected) {
        Intent intent = new Intent(context, OptionPickerActivity.class);
        intent.putExtra(EXTRA_TITLE, title);
        intent.putStringArrayListExtra(EXTRA_LABELS, new ArrayList<>(Arrays.asList(labels)));
        intent.putExtra(EXTRA_SELECTED, selected);
        return intent;
    }

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        setContentView(R.layout.activity_option_picker);
        applyIntent();
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        applyIntent();
    }

    private void applyIntent() {
        setTitle(getIntent().getStringExtra(EXTRA_TITLE));
        LinearLayout card = findViewById(R.id.option_container);
        card.setClipToOutline(true);
        card.removeAllViews();
        ArrayList<String> labels = getIntent().getStringArrayListExtra(EXTRA_LABELS);
        if (labels == null) {
            return;
        }
        int selected = getIntent().getIntExtra(EXTRA_SELECTED, 0);
        for (int i = 0; i < labels.size(); i++) {
            if (i > 0) {
                card.addView(createDivider(card));
            }
            card.addView(createRow(card, labels.get(i), i, selected));
        }
    }

    private View createRow(LinearLayout parent, String label, final int index, int selected) {
        View row = LayoutInflater.from(this).inflate(R.layout.item_option, parent, false);
        TextView title = row.findViewById(R.id.option_title);
        title.setText(label);
        ImageView check = row.findViewById(R.id.option_check);
        if (index == selected) {
            title.setTextColor(getResources().getColor(R.color.accent));
            check.setVisibility(View.VISIBLE);
        } else {
            check.setVisibility(View.INVISIBLE);
        }
        row.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Intent result = new Intent();
                result.putExtra(EXTRA_SELECTED, index);
                setResult(RESULT_OK, result);
                finish();
            }
        });
        return row;
    }

    private View createDivider(LinearLayout parent) {
        View divider = new View(this);
        divider.setBackgroundColor(getResources().getColor(R.color.divider));
        divider.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                Math.max(1, Math.round(getResources().getDisplayMetrics().density * 0.5f))));
        return divider;
    }
}