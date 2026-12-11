package com.localvault.database;

import android.content.ContentValues;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;

import com.localvault.codec.RecordCodec;
import com.localvault.crypto.CryptoManager;
import com.localvault.crypto.VaultCryptoException;
import com.localvault.model.VaultRecord;
import com.localvault.util.Bytes;

import org.json.JSONException;

import java.security.GeneralSecurityException;
import java.util.ArrayList;
import java.util.List;

/**
 * 记录表读写。每条记录序列化为 JSON 后用 DEK 以 AES-256-GCM 加密，
 * AAD 绑定记录 UUID 与格式版本，防止密文被跨记录搬运。
 */
public final class RecordDao {

    private static final String AAD_PREFIX = "vault-record-v1|";

    public static final class LoadResult {
        public final List<VaultRecord> records = new ArrayList<>();
        public final List<String> corruptedIds = new ArrayList<>();
    }

    private RecordDao() {
    }

    public static void upsert(SQLiteDatabase db, VaultRecord record, byte[] dek)
            throws GeneralSecurityException {
        byte[] plain;
        try {
            plain = Bytes.utf8(RecordCodec.toJsonString(record));
        } catch (JSONException e) {
            throw new VaultCryptoException("Record serialization failed", e);
        }
        try {
            CryptoManager.Sealed sealed = CryptoManager.encrypt(dek, plain, aad(record.id));
            ContentValues values = new ContentValues();
            values.put("id", record.id);
            values.put("payload", sealed.ciphertext);
            values.put("nonce", sealed.nonce);
            values.put("created_at", record.createdAt);
            values.put("updated_at", record.updatedAt);
            db.insertWithOnConflict(VaultDatabase.TABLE_RECORDS, null, values,
                    SQLiteDatabase.CONFLICT_REPLACE);
        } finally {
            Bytes.zero(plain);
        }
    }

    public static boolean delete(SQLiteDatabase db, String id) {
        int rows = db.delete(VaultDatabase.TABLE_RECORDS, "id=?", new String[]{id});
        return rows > 0;
    }

    public static LoadResult loadAll(SQLiteDatabase db, byte[] dek) {
        LoadResult result = new LoadResult();
        Cursor c = db.rawQuery("SELECT id, payload, nonce FROM " + VaultDatabase.TABLE_RECORDS
                + " ORDER BY updated_at DESC", null);
        try {
            while (c.moveToNext()) {
                String id = c.getString(0);
                byte[] payload = c.getBlob(1);
                byte[] nonce = c.getBlob(2);
                try {
                    byte[] plain = CryptoManager.decrypt(dek, payload, nonce, aad(id));
                    try {
                        VaultRecord record = RecordCodec.fromJson(new org.json.JSONObject(
                                new String(plain, Bytes.UTF8)));
                        record.id = id;
                        result.records.add(record);
                    } finally {
                        Bytes.zero(plain);
                    }
                } catch (Exception e) {
                    // 单条记录损坏不影响其他记录，交由完整性检查报告。
                    result.corruptedIds.add(id);
                }
            }
        } finally {
            c.close();
        }
        return result;
    }

    public static VaultRecord loadById(SQLiteDatabase db, byte[] dek, String id)
            throws GeneralSecurityException, JSONException {
        Cursor c = db.rawQuery("SELECT payload, nonce FROM " + VaultDatabase.TABLE_RECORDS
                + " WHERE id=?", new String[]{id});
        try {
            if (!c.moveToFirst()) {
                return null;
            }
            byte[] plain = CryptoManager.decrypt(dek, c.getBlob(0), c.getBlob(1), aad(id));
            try {
                VaultRecord record = RecordCodec.fromJson(new org.json.JSONObject(
                        new String(plain, Bytes.UTF8)));
                record.id = id;
                return record;
            } finally {
                Bytes.zero(plain);
            }
        } finally {
            c.close();
        }
    }

    /** 完整解密校验（不保留明文），返回无法通过 GCM 认证的记录 ID。 */
    public static List<String> verifyAll(SQLiteDatabase db, byte[] dek) {
        List<String> bad = new ArrayList<>();
        Cursor c = db.rawQuery("SELECT id, payload, nonce FROM " + VaultDatabase.TABLE_RECORDS, null);
        try {
            while (c.moveToNext()) {
                String id = c.getString(0);
                try {
                    byte[] plain = CryptoManager.decrypt(dek, c.getBlob(1), c.getBlob(2), aad(id));
                    Bytes.zero(plain);
                } catch (GeneralSecurityException e) {
                    bad.add(id);
                }
            }
        } finally {
            c.close();
        }
        return bad;
    }

    public static int count(SQLiteDatabase db) {        Cursor c = db.rawQuery("SELECT COUNT(*) FROM " + VaultDatabase.TABLE_RECORDS, null);
        try {
            return c.moveToFirst() ? c.getInt(0) : 0;
        } finally {
            c.close();
        }
    }

    private static byte[] aad(String id) {
        return Bytes.utf8(AAD_PREFIX + id);
    }
}
