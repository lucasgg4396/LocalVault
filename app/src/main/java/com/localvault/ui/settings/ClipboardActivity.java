package com.localvault.ui.settings;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.Switch;
import android.widget.TextView;

import com.localvault.R;
import com.localvault.VaultApp;
import com.localvault.settings.Settings;
import com.localvault.ui.BaseActivity;
import com.localvault.util.ClipboardHelper;
import com.localvault.util.UiUtil;

import java.util.List;

/**
 * 剪贴板自动清理页：
 * 1. 选择复制敏感内容后自动清空剪贴板的延时；
 * 2. 显影开关打开后才显示预览面板，关闭时完全不读取剪贴板；
 * 3. 面板分区展示：上方为本应用复制的内容，下方为系统剪贴板，中间用分隔线隔开。
 * Android 10 起只有持有焦点的页面才能读取剪贴板，所以内容在页面获得焦点时刷新。
 */
public class ClipboardActivity extends BaseActivity {

    private static final int[] CLIPBOARD_VALUES = {15, 30, 60, 120};
    /** 单条内容最多展示的字符数，避免超长文本拖慢布局。 */
    private static final int MAX_PREVIEW_CHARS = 4000;
    /** 首次读取为空时稍后再读一次：部分机型刚获得焦点时剪贴板还未就绪。 */
    private static final long RETRY_DELAY_MS = 300;

    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    private Settings settings;
    private LinearLayout optionContainer;
    private LinearLayout clipboardContainer;
    private LinearLayout clipboardCard;
    private Switch revealSwitch;
    private final Runnable retryRead = new Runnable() {
        @Override
        public void run() {
            readAndRender(false);
        }
    };

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        setContentView(R.layout.activity_clipboard);
        setTitle(R.string.clipboard_timeout);
        settings = VaultApp.get().settings();
        optionContainer = findViewById(R.id.option_container);
        optionContainer.setClipToOutline(true);
        clipboardContainer = findViewById(R.id.clipboard_container);
        clipboardCard = findViewById(R.id.clipboard_card);
        clipboardCard.setClipToOutline(true);
        revealSwitch = findViewById(R.id.clipboard_reveal);
        findViewById(R.id.clipboard_refresh).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                refreshClipboard();
            }
        });
        View revealCard = findViewById(R.id.reveal_card);
        revealCard.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                revealSwitch.toggle();
            }
        });
        revealSwitch.setChecked(settings.isClipboardRevealEnabled());
        revealSwitch.setOnCheckedChangeListener(new android.widget.CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(android.widget.CompoundButton buttonView, boolean isChecked) {
                settings.setClipboardRevealEnabled(isChecked);
                onRevealChanged(isChecked);
            }
        });
        onRevealChanged(revealSwitch.isChecked());
        buildOptions();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        MAIN.removeCallbacks(retryRead);
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus && revealSwitch.isChecked()) {
            // 系统限制：页面获得焦点后才允许读取剪贴板
            refreshClipboard();
        }
    }

    /** 显影开关：关闭时隐藏面板并清掉已渲染的内容，避免敏感文本留在视图里。 */
    private void onRevealChanged(boolean revealed) {
        clipboardCard.setVisibility(revealed ? View.VISIBLE : View.GONE);
        clipboardContainer.removeAllViews();
        if (revealed) {
            refreshClipboard();
        }
    }

    private void buildOptions() {
        optionContainer.removeAllViews();
        int selected = indexOf(settings.getClipboardSeconds());
        for (int i = 0; i < CLIPBOARD_VALUES.length; i++) {
            if (i > 0) {
                optionContainer.addView(createDivider());
            }
            optionContainer.addView(createOptionRow(i, i == selected));
        }
    }

    private View createOptionRow(final int index, boolean selected) {
        View row = LayoutInflater.from(this).inflate(R.layout.item_option, optionContainer, false);
        TextView title = row.findViewById(R.id.option_title);
        title.setText(getString(R.string.seconds, CLIPBOARD_VALUES[index]));
        ImageView check = row.findViewById(R.id.option_check);
        if (selected) {
            title.setTextColor(getResources().getColor(R.color.accent));
            check.setVisibility(View.VISIBLE);
        } else {
            check.setVisibility(View.INVISIBLE);
        }
        row.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                settings.setClipboardSeconds(CLIPBOARD_VALUES[index]);
                buildOptions();
            }
        });
        return row;
    }

    private void refreshClipboard() {
        readAndRender(true);
    }

    private void readAndRender(boolean allowRetry) {
        if (clipboardContainer == null || !revealSwitch.isChecked()) {
            return;
        }
        MAIN.removeCallbacks(retryRead);
        clipboardContainer.removeAllViews();

        ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm == null) {
            addStateText(R.string.clipboard_unreadable);
            return;
        }
        ClipData clip = cm.getPrimaryClip();
        if (clip == null || clip.getItemCount() == 0) {
            if (cm.hasPrimaryClip()) {
                addStateText(R.string.clipboard_unreadable);
            } else {
                addStateText(R.string.clipboard_empty);
                if (allowRetry) {
                    // 刚获得焦点时可能还没读到，稍后重试一次
                    MAIN.postDelayed(retryRead, RETRY_DELAY_MS);
                }
            }
            return;
        }

        // 剪贴板是一个整体：本应用复制过的内容排在分割线上面，纯系统内容排在下面，
// 同一条内容只出现一次（本应用复制且仍在剪贴板里的，只在上面出现）。
        int count = clip.getItemCount();
        String[] texts = new String[count];
        List<ClipboardHelper.Recent> recent = ClipboardHelper.recentCopies();
        for (int i = 0; i < count; i++) {
            texts[i] = itemText(clip.getItemAt(i));
        }

        boolean addedApp = false;
        for (int i = 0; i < recent.size(); i++) {
            ClipboardHelper.Recent entry = recent.get(i);
            if (entry.value.isEmpty()) {
                continue;
            }
            if (addedApp) {
                clipboardContainer.addView(createRowDivider());
            }
            clipboardContainer.addView(createItemRow(entry.value,
                    entry.label + " · " + UiUtil.formatTime(entry.time), clipIndexOf(texts, entry.value)));
            addedApp = true;
        }

        boolean hasOther = false;
        for (int i = 0; i < count; i++) {
            if (findRecent(recent, texts[i]) == null) {
                hasOther = true;
                break;
            }
        }
        if (addedApp && hasOther) {
            clipboardContainer.addView(createSectionDivider());
        }
        boolean addedOther = false;
        for (int i = 0; i < count; i++) {
            if (findRecent(recent, texts[i]) != null) {
                continue;
            }
            if (addedOther) {
                clipboardContainer.addView(createRowDivider());
            }
            clipboardContainer.addView(createItemRow(texts[i], null, i));
            addedOther = true;
        }
    }

    private static ClipboardHelper.Recent findRecent(List<ClipboardHelper.Recent> recent, String text) {
        if (text == null || text.isEmpty()) {
            return null;
        }
        for (int i = 0; i < recent.size(); i++) {
            if (recent.get(i).value.equals(text)) {
                return recent.get(i);
            }
        }
        return null;
    }

    /** 该内容在系统剪贴板中的位置，-1 表示已不在剪贴板里。 */
    private static int clipIndexOf(String[] texts, String value) {
        for (int i = 0; i < texts.length; i++) {
            if (value.equals(texts[i])) {
                return i;
            }
        }
        return -1;
    }

    private View createItemRow(final String raw, String note, final int clipIndex) {
        View row = LayoutInflater.from(this).inflate(R.layout.item_clipboard, clipboardContainer, false);
        TextView label = row.findViewById(R.id.clipboard_item_label);
        if (note != null) {
            label.setVisibility(View.VISIBLE);
            label.setText(note);
        }
        TextView text = row.findViewById(R.id.clipboard_item_text);
        text.setText(preview(raw));
        row.findViewById(R.id.clipboard_item_delete).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                deleteValue(raw, clipIndex);
            }
        });
        return row;
    }

    /** 删除一条：仍占据剪贴板的从剪贴板移除，仅是本应用历史记录的只清除记录。 */
    private void deleteValue(String value, int clipIndex) {
        if (clipIndex < 0) {
            ClipboardHelper.forget(value);
            UiUtil.toast(this, R.string.clipboard_item_deleted);
            refreshClipboard();
            return;
        }
        deleteItem(clipIndex, value);
    }

    private String preview(String raw) {
        String shown = raw.isEmpty() ? getString(R.string.clipboard_non_text) : raw;
        if (shown.length() > MAX_PREVIEW_CHARS) {
            shown = shown.substring(0, MAX_PREVIEW_CHARS) + "\n\n"
                    + getString(R.string.clipboard_truncated, MAX_PREVIEW_CHARS);
        }
        return shown;
    }

    /** 删除系统剪贴板中的单条内容；删除前校验未被其他应用更换，避免误删。 */
    private void deleteItem(int index, String expected) {
        ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        ClipData clip = cm == null ? null : cm.getPrimaryClip();
        if (clip == null || index >= clip.getItemCount()
                || !expected.equals(itemText(clip.getItemAt(index)))) {
            UiUtil.toast(this, R.string.clipboard_changed);
            refreshClipboard();
            return;
        }
        ClipboardHelper.forget(expected);
        if (clip.getItemCount() <= 1) {
            clearClipboard(cm);
            UiUtil.toast(this, R.string.clipboard_cleared);
        } else {
            cm.setPrimaryClip(withoutItem(clip, index));
            UiUtil.toast(this, R.string.clipboard_item_deleted);
        }
        refreshClipboard();
    }

    private static void clearClipboard(ClipboardManager cm) {
        if (Build.VERSION.SDK_INT >= 28) {
            cm.clearPrimaryClip();
        } else {
            cm.setPrimaryClip(ClipData.newPlainText("", ""));
        }
    }

    /** 用剩余条目重建剪贴板内容，用于多条目时只删其中一条。 */
    private static ClipData withoutItem(ClipData clip, int skip) {
        int remaining = clip.getItemCount() - 1;
        ClipData.Item[] items = new ClipData.Item[remaining];
        String[] mimeTypes = new String[remaining];
        for (int i = 0, k = 0; i < clip.getItemCount(); i++) {
            if (i == skip) {
                continue;
            }
            items[k] = clip.getItemAt(i);
            mimeTypes[k] = mimeTypeOf(items[k]);
            k++;
        }
        CharSequence label = clip.getDescription() == null ? null : clip.getDescription().getLabel();
        // 构造时传入完整的 MIME 数组，再逐条补齐剩余条目
        ClipData rebuilt = new ClipData(label == null ? "" : label, mimeTypes, items[0]);
        for (int k = 1; k < remaining; k++) {
            rebuilt.addItem(items[k]);
        }
        return rebuilt;
    }

    private static String mimeTypeOf(ClipData.Item item) {
        if (item.getText() != null) {
            return "text/plain";
        }
        if (item.getHtmlText() != null) {
            return "text/html";
        }
        if (item.getUri() != null) {
            return "text/uri-list";
        }
        if (item.getIntent() != null) {
            return "text/vnd.android.intent";
        }
        return "text/plain";
    }

    /** 取条目可展示的文本；非文本类型（图片、文件等）返回空串。 */
    private static String itemText(ClipData.Item item) {
        if (item == null) {
            return "";
        }
        if (item.getText() != null) {
            return item.getText().toString();
        }
        if (item.getHtmlText() != null) {
            return item.getHtmlText();
        }
        if (item.getUri() != null) {
            return item.getUri().toString();
        }
        if (item.getIntent() != null) {
            return item.getIntent().toUri(android.content.Intent.URI_INTENT_SCHEME);
        }
        return "";
    }

    private void addStateText(int resId) {
        TextView state = new TextView(this);
        state.setText(resId);
        state.setTextSize(14);
        state.setTextColor(getResources().getColor(R.color.text_secondary));
        state.setGravity(Gravity.CENTER);
        int pad = UiUtil.dp(this, 20);
        state.setPadding(pad, pad, pad, pad);
        clipboardContainer.addView(state, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
    }

    private View createRowDivider() {
        View divider = new View(this);
        divider.setBackgroundColor(getResources().getColor(R.color.divider));
        divider.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                Math.max(1, Math.round(getResources().getDisplayMetrics().density * 0.5f))));
        return divider;
    }

    /** 两个分区之间的分隔线：比行间线更明显的灰带。 */
    private View createSectionDivider() {
        View divider = new View(this);
        divider.setBackgroundColor(getResources().getColor(R.color.window_bg));
        divider.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, UiUtil.dp(this, 8)));
        return divider;
    }

    private View createDivider() {
        return createRowDivider();
    }

    private static int indexOf(int value) {
        for (int i = 0; i < CLIPBOARD_VALUES.length; i++) {
            if (CLIPBOARD_VALUES[i] == value) {
                return i;
            }
        }
        return 1;
    }
}