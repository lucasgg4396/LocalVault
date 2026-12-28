package com.localvault.ui.home;

import android.app.AlertDialog;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.os.Bundle;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ScrollView;
import android.widget.TextView;

import com.localvault.R;
import com.localvault.VaultApp;
import com.localvault.model.VaultRecord;
import com.localvault.repository.VaultRepository;
import com.localvault.ui.BaseActivity;
import com.localvault.ui.detail.RecordDetailActivity;
import com.localvault.ui.edit.RecordEditActivity;
import com.localvault.ui.importexport.ImportExportActivity;
import com.localvault.ui.settings.SettingsActivity;
import com.localvault.ui.unlock.UnlockActivity;
import com.localvault.util.UiUtil;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class MainActivity extends BaseActivity {

    private VaultRepository repository;
    private RecordListAdapter adapter;
    private EditText searchInput;
    private ImageButton clearSearch;
    private TextView resultCount;
    private TextView emptyText;
    private LinearLayout categoryContainer;
    private HorizontalScrollView categoryScroll;
    private ImageButton filterButton;
    private View passwordBanner;

    private List<VaultRecord> allRecords = new ArrayList<>();
    private final Set<String> selectedTags = new HashSet<>();
    private String selectedCategory;
    private String query = "";

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable searchRunnable = new Runnable() {
        @Override
        public void run() {
            query = searchInput.getText().toString();
            applyFilter();
        }
    };

    /** Android 13+ 需要通知权限，剪贴板清理倒计时通知才会显示。 */
    private void requestNotificationPermission() {
        if (Build.VERSION.SDK_INT < 33) {
            return;
        }
        if (checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)
                == android.content.pm.PackageManager.PERMISSION_GRANTED) {
            return;
        }
        requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS}, 100);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        setTitle(R.string.app_name);

        repository = VaultApp.get().repository();
        if (!repository.isUnlocked()) {
            return;
        }
        requestNotificationPermission();

        searchInput = findViewById(R.id.search_input);
        clearSearch = findViewById(R.id.clear_search);
        resultCount = findViewById(R.id.result_count);
        emptyText = findViewById(R.id.empty_text);
        categoryContainer = findViewById(R.id.category_container);
        categoryScroll = findViewById(R.id.category_scroll);
        filterButton = findViewById(R.id.filter_tags);
        passwordBanner = findViewById(R.id.password_banner);
        ListView list = findViewById(R.id.record_list);

        adapter = new RecordListAdapter(this);
        list.setAdapter(adapter);
        list.setOnItemClickListener(new android.widget.AdapterView.OnItemClickListener() {
            @Override
            public void onItemClick(android.widget.AdapterView<?> parent, View view, int position, long id) {
                VaultRecord record = adapter.getItem(position);
                Intent intent = new Intent(MainActivity.this, RecordDetailActivity.class);
                intent.putExtra(RecordDetailActivity.EXTRA_RECORD_ID, record.id);
                startActivity(intent);
            }
        });

        findViewById(R.id.add_record).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(MainActivity.this, RecordEditActivity.class));
            }
        });

        filterButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showTagFilter();
            }
        });

        // 只有“去设置”按钮可点击，横幅本身不响应
        findViewById(R.id.password_banner_action).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openPasswordSetup();
            }
        });

        clearSearch.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                searchInput.setText("");
            }
        });

        searchInput.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                clearSearch.setVisibility(s.length() == 0 ? View.GONE : View.VISIBLE);
                handler.removeCallbacks(searchRunnable);
                handler.postDelayed(searchRunnable, 120);
            }
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (!repository.isUnlocked()) {
            return;
        }
        updatePasswordBanner();
        reload();
    }

    /** 未设置主密码时显示常驻提示横幅；设置完成后自动消失。 */
    private void updatePasswordBanner() {
        if (passwordBanner == null) {
            return;
        }
        boolean show = VaultApp.get().settings().isDefaultPasswordMode();
        passwordBanner.setVisibility(show ? View.VISIBLE : View.GONE);
    }

    private void openPasswordSetup() {
        Intent intent = new Intent(this, SettingsActivity.class);
        intent.putExtra(SettingsActivity.EXTRA_OPEN_PASSWORD_DIALOG, true);
        startActivity(intent);
    }

    @Override
    protected void onDestroy() {
        handler.removeCallbacks(searchRunnable);
        super.onDestroy();
    }

    private void reload() {
        allRecords = repository.listRecords();
        rebuildCategoryChips();
        updateFilterButton();
        applyFilter();
    }

    private void rebuildCategoryChips() {
        List<String> categories = repository.listCategories();
        if (selectedCategory != null && !categories.contains(selectedCategory)) {
            selectedCategory = null;
        }
        categoryScroll.setVisibility(categories.isEmpty() ? View.GONE : View.VISIBLE);
        categoryContainer.removeAllViews();
        addCategoryChip(getString(R.string.all_categories), null);
        for (String category : categories) {
            addCategoryChip(category, category);
        }
    }

    private void addCategoryChip(String label, final String category) {
        boolean selected = category == null ? selectedCategory == null : category.equals(selectedCategory);
        TextView chip = createChip(label, selected);
        chip.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                selectedCategory = category;
                rebuildCategoryChips();
                applyFilter();
            }
        });
        categoryContainer.addView(chip);
    }

    private TextView createChip(String label, boolean selected) {
        TextView chip = new TextView(this);
        chip.setText(label);
        chip.setTextSize(12);
        chip.setGravity(Gravity.CENTER);
        chip.setPadding(UiUtil.dp(this, 12), 0, UiUtil.dp(this, 12), 0);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, UiUtil.dp(this, 30));
        params.rightMargin = UiUtil.dp(this, 8);
        chip.setLayoutParams(params);
        chip.setBackgroundResource(selected ? R.drawable.bg_chip_selected : R.drawable.bg_chip);
        chip.setTextColor(selected ? 0xFFFFFFFF : getResources().getColor(R.color.text_primary));
        return chip;
    }

    /** 筛选入口只在有标签时出现；已选标签时图标着主色，提示筛选处于生效状态。 */
    private void updateFilterButton() {
        List<String> tags = repository.listTags();
        // 记录被删除后标签可能消失，清掉残留选择，否则筛选结果会一直是空
        if (!selectedTags.isEmpty()) {
            selectedTags.retainAll(new HashSet<>(tags));
        }
        // 有标签时按钮才出现；未筛选为浅底蓝图标，筛选中变成实心主色，状态一眼可辨
        filterButton.setVisibility(tags.isEmpty() ? View.GONE : View.VISIBLE);
        boolean active = !selectedTags.isEmpty();
        filterButton.setBackgroundResource(active ? R.drawable.bg_fab : R.drawable.bg_chip);
        filterButton.setImageTintList(ColorStateList.valueOf(
                getResources().getColor(active ? android.R.color.white : R.color.primary)));
    }

    /** 标签筛选弹窗：多选列表，选中项打勾，支持清空后一次应用。 */
    private void showTagFilter() {
        final List<String> tags = repository.listTags();
        if (tags.isEmpty()) {
            return;
        }
        View view = LayoutInflater.from(this).inflate(R.layout.dialog_tag_filter, null);
        final TextView subtitle = view.findViewById(R.id.tag_dialog_subtitle);
        final LinearLayout card = view.findViewById(R.id.tag_dialog_card);
        ScrollView scroll = view.findViewById(R.id.tag_dialog_scroll);
        card.setClipToOutline(true);

        final boolean[] checked = new boolean[tags.size()];
        final List<TextView> rowTitles = new ArrayList<>();
        final List<ImageView> rowChecks = new ArrayList<>();
        final Runnable refresh = new Runnable() {
            @Override
            public void run() {
                int count = 0;
                for (int i = 0; i < checked.length; i++) {
                    if (checked[i]) {
                        count++;
                    }
                    rowTitles.get(i).setTextColor(getResources().getColor(
                            checked[i] ? R.color.accent : R.color.text_primary));
                    rowChecks.get(i).setVisibility(checked[i] ? View.VISIBLE : View.INVISIBLE);
                }
                subtitle.setText(count == 0
                        ? getString(R.string.tags_multi_hint)
                        : getString(R.string.tags_selected_count, count));
                // 勾选即时生效：弹窗保持打开，背后的列表立刻跟着变
                selectedTags.clear();
                for (int i = 0; i < checked.length; i++) {
                    if (checked[i]) {
                        selectedTags.add(tags.get(i));
                    }
                }
                updateFilterButton();
                applyFilter();
            }
        };

        for (int i = 0; i < tags.size(); i++) {
            checked[i] = selectedTags.contains(tags.get(i));
            if (i > 0) {
                card.addView(createDivider(card));
            }
            View row = LayoutInflater.from(this).inflate(R.layout.item_tag_option, card, false);
            TextView title = row.findViewById(R.id.tag_option_title);
            ImageView check = row.findViewById(R.id.tag_option_check);
            title.setText(tags.get(i));
            rowTitles.add(title);
            rowChecks.add(check);
            final int index = i;
            row.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    checked[index] = !checked[index];
                    refresh.run();
                }
            });
            card.addView(row);
        }

        // 高度尽量铺满：能全部放下就不滚动；放不下时按整行取整，避免最后一行被裁掉半截，
        // 高度上限取屏幕的 72%
        int rowHeight = 40;
        int rowPx = UiUtil.dp(this, rowHeight);
        int divider = Math.max(1, Math.round(getResources().getDisplayMetrics().density * 0.5f));
        int needed = tags.size() * rowPx + (tags.size() - 1) * divider;
        int maxRows = Math.max(6, (Math.round(getResources().getDisplayMetrics().heightPixels * 0.72f)
                + divider) / (rowPx + divider));
        int capped = maxRows * rowPx + (maxRows - 1) * divider;
        if (needed > capped) {
            scroll.getLayoutParams().height = capped;
        }

        final AlertDialog dialog = new AlertDialog.Builder(this).setView(view).create();
        dialog.show();
        Window window = dialog.getWindow();
        if (window != null) {
            // 用圆角卡片替代系统方形对话框底，靠卡片自身描边区分层次
            window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            // 收窄并靠右：宽度固定 300dp，高度随内容，操作时拇指不用跨屏
            WindowManager.LayoutParams lp = window.getAttributes();
            lp.gravity = Gravity.END | Gravity.CENTER_VERTICAL;
            lp.width = UiUtil.dp(this, 240);
            lp.height = WindowManager.LayoutParams.WRAP_CONTENT;
            lp.dimAmount = 0.35f;
            window.setAttributes(lp);
            window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
        }
        refresh.run();

        // 勾选/取消都即时生效；底部两个独立按钮：清空 + 收起（等同返回）
        view.findViewById(R.id.tag_dialog_clear).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Arrays.fill(checked, false);
                refresh.run();
            }
        });
        view.findViewById(R.id.tag_dialog_collapse).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                dialog.dismiss();
            }
        });
    }

    private View createDivider(LinearLayout parent) {
        View divider = new View(this);
        divider.setBackgroundColor(getResources().getColor(R.color.divider));
        divider.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                Math.max(1, Math.round(getResources().getDisplayMetrics().density * 0.5f))));
        return divider;
    }

    private void applyFilter() {
        List<VaultRecord> base = query.trim().isEmpty()
                ? allRecords
                : repository.search(query);
        List<VaultRecord> filtered = new ArrayList<>();
        for (VaultRecord r : base) {
            if (selectedCategory != null) {
                String c = r.category == null ? "" : r.category.trim();
                if (!selectedCategory.equals(c)) {
                    continue;
                }
            }
            if (!selectedTags.isEmpty()) {
                boolean match = false;
                if (r.tags != null) {
                    for (String tag : r.tags) {
                        if (selectedTags.contains(tag.trim())) {
                            match = true;
                            break;
                        }
                    }
                }
                if (!match) {
                    continue;
                }
            }
            filtered.add(r);
        }
        adapter.setItems(filtered);
        resultCount.setText(getString(R.string.result_count, filtered.size()));
        boolean empty = filtered.isEmpty();
        emptyText.setVisibility(empty ? View.VISIBLE : View.GONE);
        if (empty) {
            emptyText.setText(allRecords.isEmpty() ? R.string.no_records : R.string.no_results);
        }
    }

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        getMenuInflater().inflate(R.menu.menu_main, menu);
        return true;
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        int id = item.getItemId();
        if (id == R.id.action_import_export) {
            startActivity(new Intent(this, ImportExportActivity.class));
            return true;
        } else if (id == R.id.action_settings) {
            startActivity(new Intent(this, SettingsActivity.class));
            return true;
        } else if (id == R.id.action_lock) {
            lockNow();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }

    private void lockNow() {
        repository.lock();
        // 与解锁页跳转保持一致：重置任务栈，避免遗留可返回的旧页面。
        Intent intent = new Intent(this, UnlockActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(intent);
        finish();
    }
}
