package com.localvault.ui.home;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.TextView;

import com.localvault.R;
import com.localvault.model.VaultRecord;

import java.util.ArrayList;
import java.util.List;

public class RecordListAdapter extends BaseAdapter {

    private final LayoutInflater inflater;
    private List<VaultRecord> items = new ArrayList<>();

    public RecordListAdapter(Context context) {
        this.inflater = LayoutInflater.from(context);
    }

    public void setItems(List<VaultRecord> records) {
        items = records;
        notifyDataSetChanged();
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
        return convertView;
    }
}
