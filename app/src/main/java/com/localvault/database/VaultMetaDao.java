package com.localvault.database;

import android.content.ContentValues;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;

import com.localvault.crypto.KdfParams;
import com.localvault.model.VaultMeta;

/** vault_meta 表读写（仅一行）。 */
public final class VaultMetaDao {

    private VaultMetaDao() {
    }

    public static boolean exists(SQLiteDatabase db) {
        Cursor c = db.rawQuery("SELECT 1 FROM " + VaultDatabase.TABLE_META + " WHERE id=1", null);
        try {
            return c.moveToFirst();
        } finally {
            c.close();
        }
    }

    public static VaultMeta load(SQLiteDatabase db) {
        Cursor c = db.rawQuery("SELECT format_version, kdf_algorithm, kdf_iterations, kdf_salt,"
                + " encrypted_dek, dek_nonce, dek_check, dek_check_nonce, vault_uuid, created_at"
                + " FROM " + VaultDatabase.TABLE_META + " WHERE id=1", null);
        try {
            if (!c.moveToFirst()) {
                return null;
            }
            VaultMeta meta = new VaultMeta();
            meta.formatVersion = c.getInt(0);
            meta.kdf = new KdfParams(c.getString(1), c.getInt(2), c.getBlob(3));
            meta.encryptedDek = c.getBlob(4);
            meta.dekNonce = c.getBlob(5);
            meta.dekCheckCipher = c.getBlob(6);
            meta.dekCheckNonce = c.getBlob(7);
            meta.vaultUuid = c.getString(8);
            meta.createdAt = c.getLong(9);
            return meta;
        } finally {
            c.close();
        }
    }

    public static void save(SQLiteDatabase db, VaultMeta meta) {
        ContentValues values = new ContentValues();
        values.put("id", 1);
        values.put("format_version", meta.formatVersion);
        values.put("kdf_algorithm", meta.kdf.algorithm);
        values.put("kdf_iterations", meta.kdf.iterations);
        values.put("kdf_salt", meta.kdf.salt);
        values.put("encrypted_dek", meta.encryptedDek);
        values.put("dek_nonce", meta.dekNonce);
        values.put("dek_check", meta.dekCheckCipher);
        values.put("dek_check_nonce", meta.dekCheckNonce);
        values.put("vault_uuid", meta.vaultUuid);
        values.put("created_at", meta.createdAt);
        db.insertWithOnConflict(VaultDatabase.TABLE_META, null, values, SQLiteDatabase.CONFLICT_REPLACE);
    }
}
