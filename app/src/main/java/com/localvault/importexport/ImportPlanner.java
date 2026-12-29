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

    /**
     * 仅按账号标识判重：主题（name）与登录名（username）都相同才算重复。
     * 任一方未填登录名时无法确认是同一账号，不判重；站点、应用、邮箱、电话均不参与判重。
     */
    public static boolean isDuplicate(VaultRecord a, VaultRecord b) {
        String userA = norm(a.loginName);
        if (userA.isEmpty() || !userA.equals(norm(b.loginName))) {
            return false;
        }
        String topicA = norm(a.topic);
        return !topicA.isEmpty() && topicA.equals(norm(b.topic));
    }

    private static VaultRecord merge(VaultRecord target, VaultRecord incoming) {
        VaultRecord m = target.shallowCopyWithNewId();
        m.id = target.id;
        m.createdAt = target.createdAt;
        m.updatedAt = System.currentTimeMillis();
        m.topic = prefer(target.topic, incoming.topic);
        m.category = prefer(target.category, incoming.category);
        m.app = prefer(target.app, incoming.app);
        m.website = prefer(target.website, incoming.website);
        m.loginName = prefer(target.loginName, incoming.loginName);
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

    private static String norm(String s) {
        return s == null ? "" : s.trim().toLowerCase(Locale.ROOT);
    }
}
