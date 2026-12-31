package com.localvault.repository;

import android.content.Context;
import android.database.sqlite.SQLiteDatabase;

import com.localvault.crypto.VaultCryptoException;
import com.localvault.crypto.VaultKeyManager;
import com.localvault.database.RecordDao;
import com.localvault.database.VaultDatabase;
import com.localvault.database.VaultMetaDao;
import com.localvault.model.VaultMeta;
import com.localvault.model.VaultRecord;
import com.localvault.search.SearchManager;
import com.localvault.util.Bytes;

import java.security.GeneralSecurityException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 会话级仓库：持有解锁后的 DEK、解密后的记录缓存和内存索引。
 * 锁定后所有明文数据与密钥都会被清理。
 */
public final class VaultRepository {

    public static final class VaultLockedException extends Exception {
        public VaultLockedException() {
            super("Vault is locked");
        }
    }

    /**
     * 未设置主密码时使用的默认密码。
     *
     * <p>密码库仍然按正常流程派生 KEK、包装 DEK，只是密码由程序内置，
     * 因此加密逻辑与格式完全不变；用户可在设置页随时替换为自己的密码。</p>
     */
    public static final String DEFAULT_MASTER_PASSWORD = "6666";

    private static final Comparator<VaultRecord> SORT = new Comparator<VaultRecord>() {
        @Override
        public int compare(VaultRecord a, VaultRecord b) {
            if (a.updatedAt != b.updatedAt) {
                return a.updatedAt > b.updatedAt ? -1 : 1;
            }
            return a.displayName().compareToIgnoreCase(b.displayName());
        }
    };

    private final Context context;
    private VaultDatabase database;
    private VaultMeta meta;
    private byte[] dek;
    private boolean unlocked;

    private final Map<String, VaultRecord> cache = new LinkedHashMap<>();
    private final List<VaultRecord> ordered = new ArrayList<>();
    private final SearchManager search = new SearchManager();
    private final List<String> corruptedIds = new ArrayList<>();

    public VaultRepository(Context context) {
        this.context = context.getApplicationContext();
    }

    private SQLiteDatabase db() {
        if (database == null) {
            database = new VaultDatabase(context);
        }
        return database.getWritableDatabase();
    }

    public synchronized boolean hasVault() {
        return VaultMetaDao.exists(db());
    }

    public synchronized boolean isUnlocked() {
        return unlocked && dek != null;
    }

    public synchronized VaultMeta getMeta() {
        if (meta == null) {
            meta = VaultMetaDao.load(db());
        }
        return meta;
    }

    public synchronized void createVault(char[] masterPassword) throws GeneralSecurityException {
        if (hasVault()) {
            throw new IllegalStateException("Vault already exists");
        }
        VaultKeyManager.CreatedVault created = VaultKeyManager.createVault(masterPassword);
        SQLiteDatabase db = db();
        db.beginTransaction();
        try {
            VaultMetaDao.save(db, created.meta);
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
        meta = created.meta;
        clearCache();
        dek = created.dek;
        unlocked = true;
    }

    public synchronized void unlock(char[] masterPassword) throws GeneralSecurityException {
        VaultMeta m = getMeta();
        if (m == null) {
            throw new VaultCryptoException("Vault does not exist");
        }
        byte[] d = VaultKeyManager.unlock(m, masterPassword);
        if (VaultKeyManager.needsRewrap(m)) {
            // 旧库迭代次数过高：用当前默认参数重包装 DEK，下次解锁只需约 1 秒。
            // 迁移失败不影响本次解锁，下次成功解锁时会再次尝试。
            try {
                VaultKeyManager.rewrap(m, d, masterPassword);
                SQLiteDatabase database = db();
                database.beginTransaction();
                try {
                    VaultMetaDao.save(database, m);
                    database.setTransactionSuccessful();
                } finally {
                    database.endTransaction();
                }
                meta = m;
            } catch (GeneralSecurityException ignored) {
                // 保留旧参数，本次仍可正常解锁
            }
        }
        loadInto(d);
    }

    /** 指纹路径：已通过 Keystore 认证解出 DEK 后调用。 */
    public synchronized void unlockWithDek(byte[] dekFromKeystore) throws GeneralSecurityException {
        VaultMeta m = getMeta();
        if (m == null || !VaultKeyManager.verifyDek(dekFromKeystore, m)) {
            Bytes.zero(dekFromKeystore);
            throw new VaultCryptoException("DEK verification failed");
        }
        loadInto(dekFromKeystore);
    }

    private void loadInto(byte[] newDek) {
        RecordDao.LoadResult result = RecordDao.loadAll(db(), newDek);
        Bytes.zero(dek);
        dek = newDek;
        cache.clear();
        corruptedIds.clear();
        corruptedIds.addAll(result.corruptedIds);
        for (VaultRecord r : result.records) {
            cache.put(r.id, r);
        }
        ordered.clear();
        ordered.addAll(cache.values());
        Collections.sort(ordered, SORT);
        search.rebuild(ordered);
        unlocked = true;
    }

    public synchronized void lock() {
        Bytes.zero(dek);
        dek = null;
        unlocked = false;
        clearCache();
        if (database != null) {
            database.close();
            database = null;
        }
    }

    private void clearCache() {
        cache.clear();
        ordered.clear();
        search.clear();
        corruptedIds.clear();
    }

    public synchronized List<VaultRecord> listRecords() {
        return new ArrayList<>(ordered);
    }

    public synchronized VaultRecord getRecord(String id) {
        return cache.get(id);
    }

    public synchronized int recordCount() {
        return ordered.size();
    }

    public synchronized List<String> getCorruptedIds() {
        return new ArrayList<>(corruptedIds);
    }

    private void requireUnlocked() throws VaultLockedException {
        if (!isUnlocked()) {
            throw new VaultLockedException();
        }
    }

    public synchronized void saveRecord(VaultRecord record)
            throws GeneralSecurityException, VaultLockedException {
        requireUnlocked();
        VaultRecord existing = cache.get(record.id);
        if (existing != null) {
            record.createdAt = existing.createdAt;
        } else if (record.createdAt <= 0) {
            record.createdAt = System.currentTimeMillis();
        }
        record.updatedAt = System.currentTimeMillis();
        SQLiteDatabase db = db();
        db.beginTransaction();
        try {
            RecordDao.upsert(db, record, dek);
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
        cache.put(record.id, record);
        resort();
        search.put(record);
    }

    public synchronized void deleteRecord(String id) throws VaultLockedException {
        requireUnlocked();
        RecordDao.delete(db(), id);
        cache.remove(id);
        resort();
        search.remove(id);
    }

    /**
     * 手动排序：把记录在列表里上挪 / 下挪一位。
     *
     * <p>列表按 updatedAt 倒序，所以只把这一条记录的 updatedAt 改成相邻记录的前 / 后
     * 1 毫秒后落库重排，不新增排序字段，也不改动相邻记录。</p>
     */
    public synchronized void moveRecord(String id, boolean up)
            throws GeneralSecurityException, VaultLockedException {
        requireUnlocked();
        int index = -1;
        for (int i = 0; i < ordered.size(); i++) {
            if (ordered.get(i).id.equals(id)) {
                index = i;
                break;
            }
        }
        int target = up ? index - 1 : index + 1;
        if (index < 0 || target < 0 || target >= ordered.size()) {
            return;
        }
        VaultRecord record = ordered.get(index);
        long anchor = ordered.get(target).updatedAt;
        record.updatedAt = up ? anchor + 1 : Math.max(anchor, 1) - 1;
        SQLiteDatabase db = db();
        db.beginTransaction();
        try {
            RecordDao.upsert(db, record, dek);
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
        resort();
    }

    /** 导入批量写入：单事务，失败全部回滚。 */
    public synchronized void saveImported(List<VaultRecord> records)
            throws GeneralSecurityException, VaultLockedException {
        requireUnlocked();
        SQLiteDatabase db = db();
        db.beginTransaction();
        try {
            for (VaultRecord r : records) {
                RecordDao.upsert(db, r, dek);
            }
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
        for (VaultRecord r : records) {
            cache.put(r.id, r);
        }
        resort();
        for (VaultRecord r : records) {
            search.put(r);
        }
    }

    private void resort() {
        ordered.clear();
        ordered.addAll(cache.values());
        Collections.sort(ordered, SORT);
    }

    public synchronized List<String> listCategories() {
        List<String> categories = new ArrayList<>();
        List<String> seen = new ArrayList<>();
        for (VaultRecord r : ordered) {
            String c = r.category == null ? "" : r.category.trim();
            if (!c.isEmpty() && !seen.contains(c)) {
                seen.add(c);
                categories.add(c);
            }
        }
        Collections.sort(categories, String.CASE_INSENSITIVE_ORDER);
        return categories;
    }

    public synchronized List<String> listTags() {
        List<String> tags = new ArrayList<>();
        for (VaultRecord r : ordered) {
            if (r.tags == null) {
                continue;
            }
            for (String tag : r.tags) {
                String t = tag == null ? "" : tag.trim();
                if (!t.isEmpty() && !tags.contains(t)) {
                    tags.add(t);
                }
            }
        }
        Collections.sort(tags, String.CASE_INSENSITIVE_ORDER);
        return tags;
    }

    public synchronized List<String> searchIds(String query) {
        List<String> ids = search.search(query, ordered);
        if (query == null || query.trim().isEmpty()) {
            return ids;
        }
        // 搜索不返回损坏记录（其内容无法解密，从未进入缓存）
        return ids;
    }

    public synchronized List<VaultRecord> search(String query) {
        List<VaultRecord> result = new ArrayList<>();
        for (String id : search.search(query, ordered)) {
            VaultRecord r = cache.get(id);
            if (r != null) {
                result.add(r);
            }
        }
        return result;
    }

    public synchronized byte[] copyDek() {
        return dek == null ? null : dek.clone();
    }

    /** 校验所有记录能否通过 GCM 认证，返回损坏记录 ID。 */
    public synchronized List<String> verifyIntegrity() throws VaultLockedException {
        requireUnlocked();
        List<String> bad = RecordDao.verifyAll(db(), dek);
        corruptedIds.clear();
        corruptedIds.addAll(bad);
        return new ArrayList<>(bad);
    }

    /** 校验输入的主密码是否正确（供导出时使用主密码加密等场景）。 */
    public synchronized boolean verifyMasterPassword(char[] password) throws GeneralSecurityException {
        VaultMeta m = getMeta();
        if (m == null || dek == null) {
            return false;
        }
        byte[] check = VaultKeyManager.unlock(m, password);
        boolean matches = Bytes.constantTimeEquals(check, dek);
        Bytes.zero(check);
        return matches;
    }

    public synchronized void changeMasterPassword(char[] oldPassword, char[] newPassword)            throws GeneralSecurityException, VaultLockedException {
        requireUnlocked();
        VaultMeta m = getMeta();
        byte[] check = VaultKeyManager.unlock(m, oldPassword);
        boolean matches = Bytes.constantTimeEquals(check, dek);
        Bytes.zero(check);
        if (!matches) {
            throw new VaultCryptoException("Current master password is incorrect");
        }
        VaultKeyManager.changeMasterPassword(m, dek, newPassword);
        SQLiteDatabase db = db();
        db.beginTransaction();
        try {
            VaultMetaDao.save(db, m);
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
    }

    /** 默认密码模式下设置主密码：旧密码无需用户输入，DEK 已在当前会话中。 */
    public synchronized void setMasterPassword(char[] newPassword)
            throws GeneralSecurityException, VaultLockedException {
        requireUnlocked();
        VaultMeta m = getMeta();
        VaultKeyManager.changeMasterPassword(m, dek, newPassword);
        SQLiteDatabase db = db();
        db.beginTransaction();
        try {
            VaultMetaDao.save(db, m);
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
    }
}
