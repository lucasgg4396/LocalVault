package com.localvault.ui.home;

import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.ListView;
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

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        setTitle(R.string.app_name);

        repository = VaultApp.get().repository();
        if (!repository.isUnlocked()) {
            return;
        }

        searchInput = findViewById(R.id.search_input);
        clearSearch = findViewById(R.id.clear_search);
        resultCount = findViewById(R.id.result_count);
        emptyText = findViewById(R.id.empty_text);
        categoryContainer = findViewById(R.id.category_container);
        categoryScroll = findViewById(R.id.category_scroll);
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
        reload();
    }

    @Override
    protected void onDestroy() {
        handler.removeCallbacks(searchRunnable);
        super.onDestroy();
    }

    private void reload() {
        allRecords = repository.listRecords();
        rebuildCategoryChips();
        applyFilter();
    }

    private void rebuildCategoryChips() {
        List<String> categories = repository.listCategories();
        if (selectedCategory != null && !categories.contains(selectedCategory)) {
            selectedCategory = null;
        }
        categoryScroll.setVisibility(categories.isEmpty() ? View.GONE : View.VISIBLE);
        categoryContainer.removeAllViews();
        addChip(getString(R.string.all_categories), null);
        for (String category : categories) {
            addChip(category, category);
        }
    }

    private void addChip(String label, final String category) {
        TextView chip = new TextView(this);
        chip.setText(label);
        chip.setTextSize(12);
        chip.setGravity(android.view.Gravity.CENTER);
        chip.setPadding(UiUtil.dp(this, 12), 0, UiUtil.dp(this, 12), 0);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, UiUtil.dp(this, 30));
        params.rightMargin = UiUtil.dp(this, 8);
        chip.setLayoutParams(params);
        boolean selected = category == null ? selectedCategory == null : category.equals(selectedCategory);
        chip.setBackgroundResource(selected ? R.drawable.bg_chip_selected : R.drawable.bg_chip);
        chip.setTextColor(selected ? 0xFFFFFFFF : getResources().getColor(R.color.text_primary));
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
    public boolean onPrepareOptionsMenu(Menu menu) {
        MenuItem tags = menu.findItem(R.id.action_filter_tags);
        if (tags != null) {
            tags.setVisible(!repository.listTags().isEmpty());
        }
        return super.onPrepareOptionsMenu(menu);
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
        } else if (id == R.id.action_filter_tags) {
            showTagFilter();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }

    private void showTagFilter() {
        final List<String> tags = repository.listTags();
        final boolean[] checked = new boolean[tags.size()];
        for (int i = 0; i < tags.size(); i++) {
            checked[i] = selectedTags.contains(tags.get(i));
        }
        new AlertDialog.Builder(this)
                .setTitle(R.string.filter_tags)
                .setMultiChoiceItems(tags.toArray(new String[0]), checked,
                        new DialogInterface.OnMultiChoiceClickListener() {
                            @Override
                            public void onClick(DialogInterface dialog, int which, boolean isChecked) {
                                checked[which] = isChecked;
                            }
                        })
                .setPositiveButton(android.R.string.ok, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        selectedTags.clear();
                        for (int i = 0; i < tags.size(); i++) {
                            if (checked[i]) {
                                selectedTags.add(tags.get(i));
                            }
                        }
                        applyFilter();
                    }
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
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
