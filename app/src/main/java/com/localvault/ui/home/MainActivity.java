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
    private LinearLayout selectionBar;
    private TextView selectionCount;
    private TextView selectionAll;
    private TextView selectionDelete;

    private List<VaultRecord> allRecords = new ArrayList<>();
    private final Set<String> selectedTags = new HashSet<>();
    private String selectedCategory;
    private String query = "";

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable searchRunnable = new Runnable() {
        @Override
        public void run() {
            query = searchInput.getText().toString();
            if (adapter != null) {
                adapter.clearSelection();
            }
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
        selectionBar = findViewById(R.id.selection_bar);
        selectionCount = findViewById(R.id.selection_count);
        selectionAll = findViewById(R.id.selection_all);
        selectionDelete = findViewById(R.id.selection_delete);
        ListView list = findViewById(R.id.record_list);

        adapter = new RecordListAdapter(this);
        adapter.setOnRecordActionListener(new RecordListAdapter.OnRecordActionListener() {
            @Override
            public void onDelete(VaultRecord record) {
                adapter.setActionRecord(null);
                confirmDelete(record);
            }

            @Override
            public void onMultiSelect() {
                adapter.setActionRecord(null);
                enterSelectionMode();
            }

            @Override
            public void onMoveUp(VaultRecord record) {
                moveRecord(record, true);
            }

            @Override
            public void onMoveDown(VaultRecord record) {
                moveRecord(record, false);
            }
        });
        list.setAdapter(adapter);
        list.setOnScrollListener(new android.widget.AbsListView.OnScrollListener() {
            @Override
            public void onScrollStateChanged(android.widget.AbsListView view, int scrollState) {
                if (scrollState != android.widget.AbsListView.OnScrollListener.SCROLL_STATE_IDLE) {
                    adapter.setActionRecord(null);
                }
            }

            @Override
            public void onScroll(android.widget.AbsListView view, int firstVisibleItem,
                                 int visibleItemCount, int totalItemCount) {
            }
        });
        list.setOnItemClickListener(new android.widget.AdapterView.OnItemClickListener() {
            @Override
            public void onItemClick(android.widget.AdapterView<?> parent, View view, int position, long id) {
                // 操作条展开时，点任意条目先收起它，避免误触进入详情
                if (adapter.hasAction()) {
                    adapter.setActionRecord(null);
                    return;
                }
                VaultRecord record = adapter.getItem(position);
                if (adapter.isSelectionMode()) {
                    adapter.toggleSelected(record.id);
                    updateSelectionBar();
                    return;
                }
                Intent intent = new Intent(MainActivity.this, RecordDetailActivity.class);
                intent.putExtra(RecordDetailActivity.EXTRA_RECORD_ID, record.id);
                startActivity(intent);
            }
        });
        list.setOnItemLongClickListener(new android.widget.AdapterView.OnItemLongClickListener() {
            @Override
            public boolean onItemLongClick(android.widget.AdapterView<?> parent, View view,
                                           int position, long id) {
                VaultRecord record = adapter.getItem(position);
                if (adapter.isSelectionMode()) {
                    adapter.toggleSelected(record.id);
                    updateSelectionBar();
                } else {
                    // 直接在条目内展开操作条，长按其它条目会顺手切换过去
                    adapter.setActionRecord(record.id);
                }
                return true;
            }
        });

        selectionAll.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                adapter.selectAll(!adapter.isAllSelected());
                updateSelectionBar();
            }
        });
        selectionDelete.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                confirmDeleteSelected();
            }
        });
        findViewById(R.id.selection_cancel).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                exitSelectionMode();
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
                // 勾选状态只属于当前分类：换分类即全部重置，避免"全选"跨分类残留
                adapter.clearSelection();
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
                adapter.clearSelection();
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

    private void confirmDelete(final VaultRecord record) {
        new AlertDialog.Builder(this)
                .setTitle(R.string.delete_confirm_title)
                .setMessage(R.string.delete_confirm_message)
                .setPositiveButton(R.string.delete, new android.content.DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(android.content.DialogInterface dialog, int which) {
                        deleteRecords(java.util.Collections.singletonList(record));
                    }
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    /** 进入多选：条目尾部出现勾选框，底部弹出计数与批量操作条。 */
    private void enterSelectionMode() {
        adapter.setSelectionMode(true);
        updateSelectionBar();
    }

    private void exitSelectionMode() {
        if (adapter != null && adapter.isSelectionMode()) {
            adapter.setSelectionMode(false);
        }
        updateSelectionBar();
    }

    private void updateSelectionBar() {
        if (selectionBar == null || adapter == null) {
            return;
        }
        boolean mode = adapter.isSelectionMode();
        selectionBar.setVisibility(mode ? View.VISIBLE : View.GONE);
        if (!mode) {
            return;
        }
        int count = adapter.selectedCount();
        selectionCount.setText(getString(R.string.selected_count, count));
        // 全部选中后按钮变为「取消全选」，一眼能看出再点一次是反向操作
        selectionAll.setText(adapter.isAllSelected()
                ? R.string.deselect_all : R.string.select_all);
        selectionDelete.setAlpha(count == 0 ? 0.4f : 1f);
    }

    private void confirmDeleteSelected() {
        final List<VaultRecord> targets = adapter.selectedRecords();
        if (targets.isEmpty()) {
            UiUtil.toast(this, R.string.select_none);
            return;
        }
        new AlertDialog.Builder(this)
                .setTitle(R.string.delete_selected_title)
                .setMessage(getString(R.string.delete_selected_message, targets.size()))
                .setPositiveButton(R.string.delete, new android.content.DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(android.content.DialogInterface dialog, int which) {
                        deleteRecords(targets);
                    }
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    /**
     * 单条与批量共用。
     *
     * <p>records 只包含当前列表里可见的勾选项：切换分类 / 搜索 / 标签筛选后，隐藏行的勾选
     * 已被裁剪掉，所以永远不会删到用户当前看不到的记录。</p>
     *
     * <p>删除完成后：分类筛在「全部」时退出多选回到浏览；筛在具体分类时保持多选状态，
     * 方便接着切到别的分类继续删。</p>
     */
    private void deleteRecords(List<VaultRecord> records) {
        int done = 0;
        for (VaultRecord r : records) {
            try {
                repository.deleteRecord(r.id);
                done++;
            } catch (Exception ignored) {
                // 单条失败不影响其余记录，最后按成功条数提示
            }
        }
        if (done == 1) {
            UiUtil.toast(this, R.string.record_deleted);
        } else if (done > 1) {
            UiUtil.toast(this, getString(R.string.records_deleted, done));
        }
        reload();
        if (selectedCategory == null) {
            exitSelectionMode();
        }
        updateSelectionBar();
    }

    /** 长按操作条里的手动排序：只改这条记录的 updatedAt，挪完保持操作条展开，方便连续挪。 */
    private void moveRecord(VaultRecord record, boolean up) {
        try {
            repository.moveRecord(record.id, up);
        } catch (Exception e) {
            UiUtil.toast(this, R.string.move_failed);
            return;
        }
        reload();
        adapter.setActionRecord(record.id);
    }

    @Override
    public void onBackPressed() {
        if (adapter != null && adapter.hasAction()) {
            adapter.setActionRecord(null);
            return;
        }
        if (adapter != null && adapter.isSelectionMode()) {
            exitSelectionMode();
            return;
        }
        super.onBackPressed();
    }

    private void applyFilter() {
        // 列表内容变化时收起长按操作条，避免它挂在不存在的条目上
        if (adapter != null) {
            adapter.setActionRecord(null);
        }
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
        updateSelectionBar();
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
