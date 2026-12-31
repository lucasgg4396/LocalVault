package com.localvault.ui.home;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.ImageView;
import android.widget.TextView;

import com.localvault.R;
import com.localvault.model.VaultRecord;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class RecordListAdapter extends BaseAdapter {

    private final LayoutInflater inflater;
    private List<VaultRecord> items = new ArrayList<>();
    /** 多选模式下被勾选的记录 ID；只统计当前列表中可见的记录。 */
    private final Set<String> selectedIds = new HashSet<>();
    private boolean selectionMode;
    /** 当前展开操作条的记录 ID（同一时刻只有一条）。 */
    private String actionRecordId;
    private OnRecordActionListener actionListener;

    /** 条目内操作条的回调，由界面层处理删除二次确认、手动排序与进入多选。 */
    public interface OnRecordActionListener {
        void onDelete(VaultRecord record);

        void onMultiSelect();

        /** 上挪一位。 */
        void onMoveUp(VaultRecord record);

        /** 下挪一位。 */
        void onMoveDown(VaultRecord record);
    }

    public void setOnRecordActionListener(OnRecordActionListener listener) {
        this.actionListener = listener;
    }

    /** 展开 / 收起某条目的操作条；传入 null 收起。 */
    public void setActionRecord(String recordId) {
        if (actionRecordId == null ? recordId == null : actionRecordId.equals(recordId)) {
            return;
        }
        actionRecordId = recordId;
        notifyDataSetChanged();
    }

    public boolean hasAction() {
        return actionRecordId != null;
    }

    public RecordListAdapter(Context context) {
        this.inflater = LayoutInflater.from(context);
    }

    public void setItems(List<VaultRecord> records) {
        items = records;
        // 记录被删除或过滤掉后勾选会失效，这里同步裁剪，避免计数与列表对不上
        if (!selectedIds.isEmpty()) {
            Set<String> visibleIds = new HashSet<>();
            for (VaultRecord r : records) {
                visibleIds.add(r.id);
            }
            selectedIds.retainAll(visibleIds);
        }
        notifyDataSetChanged();
    }

    /** 进入多选模式时清空勾选；退出时收起所有勾选框。 */
    public void setSelectionMode(boolean enabled) {
        if (selectionMode == enabled) {
            return;
        }
        selectionMode = enabled;
        selectedIds.clear();
        notifyDataSetChanged();
    }

    public boolean isSelectionMode() {
        return selectionMode;
    }

    public void toggleSelected(String id) {
        if (selectedIds.contains(id)) {
            selectedIds.remove(id);
        } else {
            selectedIds.add(id);
        }
        notifyDataSetChanged();
    }

    public int selectedCount() {
        return selectedIds.size();
    }

    public boolean isAllSelected() {
        return !items.isEmpty() && selectedIds.size() >= items.size();
    }

    public void selectAll(boolean select) {
        selectedIds.clear();
        if (select) {
            for (VaultRecord r : items) {
                selectedIds.add(r.id);
            }
        }
        notifyDataSetChanged();
    }

    /** 切换分类 / 筛选 / 搜索后清空勾选：选择状态始终只属于当前看到的这一屏。 */
    public void clearSelection() {
        if (selectedIds.isEmpty()) {
            return;
        }
        selectedIds.clear();
        notifyDataSetChanged();
    }

    public List<VaultRecord> selectedRecords() {
        List<VaultRecord> result = new ArrayList<>();
        for (VaultRecord r : items) {
            if (selectedIds.contains(r.id)) {
                result.add(r);
            }
        }
        return result;
    }

    @Override
    public int getCount() {
        return items.size();
    }

    @Override
    public VaultRecord getItem(int position) {
        return items.get(position);
    }

    @Override
    public long getItemId(int position) {
        return position;
    }

    private static final class Holder {
        TextView avatar;
        TextView name;
        TextView subtitle;
        TextView meta;
        ImageView check;
        View actions;
        TextView deleteAction;
        TextView upAction;
        TextView downAction;
        TextView multiAction;
    }

    @Override
    public View getView(int position, View convertView, ViewGroup parent) {
        Holder holder;
        if (convertView == null) {
            convertView = inflater.inflate(R.layout.item_record, parent, false);
            holder = new Holder();
            holder.avatar = convertView.findViewById(R.id.item_avatar);
            holder.name = convertView.findViewById(R.id.item_name);
            holder.subtitle = convertView.findViewById(R.id.item_subtitle);
            holder.meta = convertView.findViewById(R.id.item_meta);
            holder.check = convertView.findViewById(R.id.item_check);
            holder.actions = convertView.findViewById(R.id.item_actions);
            holder.deleteAction = convertView.findViewById(R.id.item_action_delete);
            holder.upAction = convertView.findViewById(R.id.item_action_up);
            holder.downAction = convertView.findViewById(R.id.item_action_down);
            holder.multiAction = convertView.findViewById(R.id.item_action_multi);
            holder.deleteAction.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    Object tag = v.getTag();
                    if (actionListener != null && tag instanceof VaultRecord) {
                        actionListener.onDelete((VaultRecord) tag);
                    }
                }
            });
            holder.upAction.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    Object tag = v.getTag();
                    if (actionListener != null && tag instanceof VaultRecord) {
                        actionListener.onMoveUp((VaultRecord) tag);
                    }
                }
            });
            holder.downAction.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    Object tag = v.getTag();
                    if (actionListener != null && tag instanceof VaultRecord) {
                        actionListener.onMoveDown((VaultRecord) tag);
                    }
                }
            });
            holder.multiAction.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    if (actionListener != null) {
                        actionListener.onMultiSelect();
                    }
                }
            });
            convertView.setTag(holder);
        } else {
            holder = (Holder) convertView.getTag();
        }
        VaultRecord r = items.get(position);
        String displayName = r.displayName();
        holder.avatar.setText(displayName.substring(0, 1).toUpperCase());
        holder.name.setText(displayName);

        // 紧凑布局：应用 + 账号合并为一行，空值自动省略；没有应用时退回显示网站
        String primary = r.app == null ? "" : r.app.trim();
        if (primary.isEmpty() && r.website != null) {
            primary = r.website.trim();
        }
        String account = r.accountLine();
        String subtitle = primary;
        if (!subtitle.isEmpty() && !account.isEmpty()) {
            subtitle = subtitle + " · " + account;
        } else if (subtitle.isEmpty()) {
            subtitle = account;
        }
        holder.subtitle.setText(subtitle);
        holder.subtitle.setVisibility(subtitle.isEmpty() ? View.GONE : View.VISIBLE);

        StringBuilder meta = new StringBuilder();
        if (r.category != null && !r.category.trim().isEmpty()) {
            meta.append(r.category.trim());
        }
        String tags = r.tagsJoined();
        if (!tags.isEmpty()) {
            if (meta.length() > 0) {
                meta.append(" · ");
            }
            // 列表中最多显示 2 个标签，其余折叠为 +N，避免右侧被标签挤满
            if (r.tags != null && r.tags.size() > 2) {
                meta.append(r.tags.get(0)).append(", ").append(r.tags.get(1))
                        .append(" +").append(r.tags.size() - 2);
            } else {
                meta.append(tags);
            }
        }
        holder.meta.setText(meta);
        holder.meta.setVisibility(meta.length() == 0 ? View.GONE : View.VISIBLE);

        holder.check.setVisibility(selectionMode ? View.VISIBLE : View.GONE);
        if (selectionMode) {
            boolean checked = selectedIds.contains(r.id);
            holder.check.setBackgroundResource(checked
                    ? R.drawable.bg_checkbox_on : R.drawable.bg_checkbox_off);
            // 空心圆里不显示勾，靠 alpha 切换，省掉额外的 drawable
            holder.check.setImageAlpha(checked ? 255 : 0);
        }

        // 长按操作条：同一时刻只展开一条，点击按钮时通过 tag 取到对应记录
        holder.deleteAction.setTag(r);
        holder.upAction.setTag(r);
        holder.downAction.setTag(r);
        // 列表首条不能再上移、末条不能再下移，直接不显示对应按钮
        holder.upAction.setVisibility(position > 0 ? View.VISIBLE : View.GONE);
        holder.downAction.setVisibility(position < items.size() - 1 ? View.VISIBLE : View.GONE);
        holder.actions.setVisibility(!selectionMode && r.id.equals(actionRecordId)
                ? View.VISIBLE : View.GONE);
        return convertView;
    }
}
