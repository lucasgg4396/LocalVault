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
        TextView name;
        TextView subtitle;
        TextView account;
        TextView meta;
    }

    @Override
    public View getView(int position, View convertView, ViewGroup parent) {
        Holder holder;
        if (convertView == null) {
            convertView = inflater.inflate(R.layout.item_record, parent, false);
            holder = new Holder();
            holder.name = convertView.findViewById(R.id.item_name);
            holder.subtitle = convertView.findViewById(R.id.item_subtitle);
            holder.account = convertView.findViewById(R.id.item_account);
            holder.meta = convertView.findViewById(R.id.item_meta);
            convertView.setTag(holder);
        } else {
            holder = (Holder) convertView.getTag();
        }
        VaultRecord r = items.get(position);
        holder.name.setText(r.displayName());

        String subtitle = r.subtitle();
        holder.subtitle.setText(subtitle);
        holder.subtitle.setVisibility(subtitle.isEmpty() ? View.GONE : View.VISIBLE);

        String account = r.accountLine();
        holder.account.setText(account);
        holder.account.setVisibility(account.isEmpty() ? View.GONE : View.VISIBLE);

        StringBuilder meta = new StringBuilder();
        if (r.category != null && !r.category.trim().isEmpty()) {
            meta.append(r.category.trim());
        }
        String tags = r.tagsJoined();
        if (!tags.isEmpty()) {
            if (meta.length() > 0) {
                meta.append(" · ");
            }
            meta.append(tags);
        }
        holder.meta.setText(meta);
        holder.meta.setVisibility(meta.length() == 0 ? View.GONE : View.VISIBLE);
        return convertView;
    }
}
