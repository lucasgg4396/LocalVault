package com.localvault.importexport;

import com.localvault.model.CustomField;
import com.localvault.model.VaultRecord;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

/** 导入冲突检测与处理策略。 */
public final class ImportPlanner {

    public enum Strategy {
        ADD_ALL,
        SKIP_DUPLICATES,
        OVERWRITE,
        MERGE,
        ASK
    }

    public static final class Plan {
        public final List<VaultRecord> toWrite = new ArrayList<>();
        public int skipped;
        public int duplicated;
    }

    private ImportPlanner() {
    }

    /**
     * @param decisions ASK 策略下：key 为 incoming 下标，value=true 表示使用导入记录覆盖，
     *                  false 表示保留现有。其他策略可为 null。
     */
    public static Plan build(List<VaultRecord> incoming, List<VaultRecord> existing,
                             Strategy strategy, java.util.Map<Integer, Boolean> decisions) {
        Plan plan = new Plan();
        Set<String> existingIds = new HashSet<>();
        for (VaultRecord r : existing) {
            existingIds.add(r.id);
        }
        for (int i = 0; i < incoming.size(); i++) {
            VaultRecord in = incoming.get(i);
            int dup = findDuplicate(in, existing);
            if (dup < 0) {
                if (existingIds.contains(in.id)) {
                    in.id = UUID.randomUUID().toString();
                }
                plan.toWrite.add(in);
                existing.add(in);
                existingIds.add(in.id);
                continue;
            }
            plan.duplicated++;
            VaultRecord target = existing.get(dup);
            switch (strategy) {
                case ADD_ALL:
                    if (existingIds.contains(in.id)) {
                        in.id = UUID.randomUUID().toString();
                    }
                    plan.toWrite.add(in);
                    existing.add(in);
                    existingIds.add(in.id);
                    break;
                case SKIP_DUPLICATES:
                    plan.skipped++;
                    break;
                case OVERWRITE:
                    in.id = target.id;
                    in.createdAt = target.createdAt;
                    in.updatedAt = System.currentTimeMillis();
                    plan.toWrite.add(in);
                    existing.set(dup, in);
                    break;
                case MERGE:
                    VaultRecord merged = merge(target, in);
                    plan.toWrite.add(merged);
                    existing.set(dup, merged);
                    break;
                case ASK:
                default:
                    Boolean useIncoming = decisions == null ? null : decisions.get(i);
                    if (useIncoming == null) {
                        useIncoming = Boolean.FALSE;
                    }
                    if (useIncoming) {
                        in.id = target.id;
                        in.createdAt = target.createdAt;
                        in.updatedAt = System.currentTimeMillis();
                        plan.toWrite.add(in);
                        existing.set(dup, in);
                    } else {
                        plan.skipped++;
                    }
                    break;
            }
        }
        return plan;
    }

    /** 返回重复记录在 existing 中的下标，找不到返回 -1。 */
    public static int findDuplicate(VaultRecord in, List<VaultRecord> existing) {
        for (int i = 0; i < existing.size(); i++) {
            if (isDuplicate(in, existing.get(i))) {
                return i;
            }
        }
        return -1;
    }

    public static boolean isDuplicate(VaultRecord a, VaultRecord b) {
        if (intersect(splitValues(a.email), splitValues(b.email))) {
            return true;
        }
        String phoneA = phoneDigits(a.phone);
        String phoneB = phoneDigits(b.phone);
        if (phoneA.length() >= 6 && phoneA.equals(phoneB)) {
            return true;
        }
        String nameA = norm(a.name);
        String nameB = norm(b.name);
        if (!nameA.isEmpty() && nameA.equals(nameB)) {
            String siteA = normSite(a.website);
            String siteB = normSite(b.website);
            if (!siteA.isEmpty() && siteA.equals(siteB)) {
                return true;
            }
            String userA = norm(a.username);
            String userB = norm(b.username);
            if (!userA.isEmpty() && userA.equals(userB)) {
                return true;
            }
        }
        return false;
    }

    private static VaultRecord merge(VaultRecord target, VaultRecord incoming) {
        VaultRecord m = target.shallowCopyWithNewId();
        m.id = target.id;
        m.createdAt = target.createdAt;
        m.updatedAt = System.currentTimeMillis();
        m.name = prefer(target.name, incoming.name);
        m.category = prefer(target.category, incoming.category);
        m.app = prefer(target.app, incoming.app);
        m.website = prefer(target.website, incoming.website);
        m.username = prefer(target.username, incoming.username);
        m.password = prefer(target.password, incoming.password);
        m.secret = prefer(target.secret, incoming.secret);
        m.phone = prefer(target.phone, incoming.phone);
        m.email = prefer(target.email, incoming.email);
        m.recoveryEmail = prefer(target.recoveryEmail, incoming.recoveryEmail);
        m.recoveryPhone = prefer(target.recoveryPhone, incoming.recoveryPhone);
        m.securityQuestion = prefer(target.securityQuestion, incoming.securityQuestion);
        m.securityAnswer = prefer(target.securityAnswer, incoming.securityAnswer);
        m.twoFactor = prefer(target.twoFactor, incoming.twoFactor);
        m.twoFactorSecret = prefer(target.twoFactorSecret, incoming.twoFactorSecret);
        m.twoFactorRecovery = prefer(target.twoFactorRecovery, incoming.twoFactorRecovery);
        m.status = prefer(target.status, incoming.status);
        m.registeredAt = prefer(target.registeredAt, incoming.registeredAt);
        m.notes = prefer(target.notes, incoming.notes);
        Set<String> tags = new HashSet<>(m.tags);
        for (String tag : incoming.tags) {
            if (!tag.trim().isEmpty()) {
                tags.add(tag.trim());
            }
        }
        m.tags = new ArrayList<>(tags);
        Set<String> cfNames = new HashSet<>();
        for (CustomField f : m.customFields) {
            cfNames.add(norm(f.name));
        }
        for (CustomField f : incoming.customFields) {
            if (!cfNames.contains(norm(f.name))) {
                m.customFields.add(f.copy());
            }
        }
        return m;
    }

    private static String prefer(String existing, String incoming) {
        if (existing != null && !existing.trim().isEmpty()) {
            return existing;
        }
        return incoming == null ? "" : incoming;
    }

    private static boolean intersect(Set<String> a, Set<String> b) {
        if (a.isEmpty() || b.isEmpty()) {
            return false;
        }
        for (String v : a) {
            if (b.contains(v)) {
                return true;
            }
        }
        return false;
    }

    private static Set<String> splitValues(String raw) {
        Set<String> values = new HashSet<>();
        if (raw == null) {
            return values;
        }
        for (String part : raw.split("[,，;；\\n\\s]+")) {
            String v = normalizeValue(part);
            if (!v.isEmpty()) {
                values.add(v);
            }
        }
        return values;
    }

    private static String digits(String s) {
        return s == null ? "" : s.replaceAll("[^0-9]", "");
    }

    /** 去除非数字并移除中国区号前缀，便于 +86 138-0000-1234 与 13800001234 比对。 */
    private static String phoneDigits(String s) {
        String d = digits(s);
        if (d.startsWith("0086")) {
            d = d.substring(4);
        } else if (d.startsWith("86") && d.length() > 11) {
            d = d.substring(2);
        }
        if (d.startsWith("0") && d.length() == 12) {
            d = d.substring(1);
        }
        return d;
    }

    private static String normalizeValue(String v) {
        String s = v.trim().toLowerCase(Locale.ROOT);
        if (s.contains("@")) {
            return s;
        }
        // 手机号只保留数字，便于 +86 138-0000-0000 与 13800000000 判定重复
        String digits = s.replaceAll("[^0-9]", "");
        return digits.length() >= 6 ? digits : s;
    }

    private static String norm(String s) {
        return s == null ? "" : s.trim().toLowerCase(Locale.ROOT);
    }

    private static String normSite(String site) {
        if (site == null) {
            return "";
        }
        String s = site.trim().toLowerCase(Locale.ROOT);
        s = s.replaceFirst("^https?://", "");
        s = s.replaceFirst("^www\\.", "");
        int slash = s.indexOf('/');
        if (slash >= 0) {
            s = s.substring(0, slash);
        }
        return s;
    }
}
