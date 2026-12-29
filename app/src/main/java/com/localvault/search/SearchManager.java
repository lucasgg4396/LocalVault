package com.localvault.search;

import com.localvault.model.CustomField;
import com.localvault.model.VaultRecord;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 内存搜索引擎。解锁时构建，锁定时由仓库清空。
 * 密码字段和类型为 password 的自定义字段永远不会进入索引。
 */
public final class SearchManager {

    private static final class Entry {
        final String text;
        final String compact;

        Entry(String text, String compact) {
            this.text = text;
            this.compact = compact;
        }
    }

    private final Map<String, Entry> entries = new HashMap<>();

    public void clear() {
        entries.clear();
    }

    public void remove(String id) {
        entries.remove(id);
    }

    public void put(VaultRecord record) {
        if (record == null || record.id == null) {
            return;
        }
        String text = buildText(record);
        entries.put(record.id, new Entry(text, compact(text)));
    }

    public void rebuild(List<VaultRecord> records) {
        entries.clear();
        for (VaultRecord r : records) {
            put(r);
        }
    }

    public int size() {
        return entries.size();
    }

    /**
     * AND 搜索；按传入列表顺序返回匹配的记录 ID。
     * 空查询返回全部 ID。
     */
    public List<String> search(String query, List<VaultRecord> orderedRecords) {
        List<String> result = new ArrayList<>();
        if (orderedRecords == null) {
            return result;
        }
        if (query == null || query.trim().isEmpty()) {
            for (VaultRecord r : orderedRecords) {
                result.add(r.id);
            }
            return result;
        }
        String normalized = normalize(query);
        String[] tokens = normalized.split("\\s+");
        for (VaultRecord r : orderedRecords) {
            Entry e = entries.get(r.id);
            if (e == null) {
                continue;
            }
            boolean all = true;
            for (String token : tokens) {
                if (token.isEmpty()) {
                    continue;
                }
                if (!matches(e, token)) {
                    all = false;
                    break;
                }
            }
            if (all) {
                result.add(r.id);
            }
        }
        return result;
    }

    private boolean matches(Entry e, String token) {
        if (e.text.contains(token)) {
            return true;
        }
        String compactToken = compact(token);
        if (!compactToken.isEmpty() && e.compact.contains(compactToken)) {
            return true;
        }
        return false;
    }

    private static String buildText(VaultRecord r) {
        StringBuilder sb = new StringBuilder(256);
        append(sb, r.topic);
        append(sb, r.app);
        append(sb, r.website);
        append(sb, r.loginName);
        append(sb, r.phone);
        append(sb, r.email);
        append(sb, r.recoveryEmail);
        append(sb, r.recoveryPhone);
        append(sb, r.securityQuestion);
        append(sb, r.securityAnswer);
        append(sb, r.twoFactor);
        append(sb, r.registeredAt);
        append(sb, r.notes);
        append(sb, r.category);
        if (r.tags != null) {
            for (String tag : r.tags) {
                append(sb, tag);
            }
        }
        if (r.customFields != null) {
            for (CustomField f : r.customFields) {
                if (f.isPassword()) {
                    // 密码类自定义字段不参与搜索
                    continue;
                }
                append(sb, f.name);
                append(sb, f.value);
            }
        }
        // 记录本身的主密码、密钥与两步验证密钥字段从不加入。
        return normalize(sb.toString());
    }

    private static void append(StringBuilder sb, String value) {
        if (value != null && !value.isEmpty()) {
            sb.append(value).append('\n');
        }
    }

    /** 小写 + 全角转半角。 */
    static String normalize(String s) {
        StringBuilder sb = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '\u3000') {
                sb.append(' ');
            } else if (c >= '\uFF01' && c <= '\uFF5E') {
                sb.append((char) (c - 0xFEE0));
            } else {
                sb.append(c);
            }
        }
        return sb.toString().toLowerCase(Locale.ROOT);
    }

    /** 移除常见分隔符，便于手机号/邮箱/网址部分匹配。 */
    static String compact(String s) {
        StringBuilder sb = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case ' ':
                case '\t':
                case '\n':
                case '\r':
                case '-':
                case '_':
                case '.':
                case ',':
                case ';':
                case ':':
                case '+':
                case '(':
                case ')':
                case '[':
                case ']':
                case '{':
                case '}':
                case '/':
                case '\\':
                case '@':
                case '\'':
                case '"':
                case '·':
                    break;
                default:
                    sb.append(c);
            }
        }
        return sb.toString();
    }
}
