package com.localvault.database;

import android.content.Context;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

/**
 * 原生 SQLite。所有敏感内容以加密 BLOB 存储。
 *
 * <p>安全策略：开启 secure_delete（删除/覆盖时清零页面），
 * 使用 DELETE 回滚日志而不是 WAL，减少历史数据在磁盘上的残留面。</p>
 */
public final class VaultDatabase extends SQLiteOpenHelper {

    public static final String DB_NAME = "vault.db";
    public static final int DB_VERSION = 1;

    public static final String TABLE_RECORDS = "records";
    public static final String TABLE_META = "vault_meta";

    public VaultDatabase(Context context) {
        super(context.getApplicationContext(), DB_NAME, null, DB_VERSION);
    }

    @Override
    public void onConfigure(SQLiteDatabase db) {
        super.onConfigure(db);
        execPragma(db, "PRAGMA secure_delete=ON");
        execPragma(db, "PRAGMA foreign_keys=ON");
        execPragma(db, "PRAGMA journal_mode=DELETE");
    }

    /** PRAGMA 大多会返回一行结果，必须用 rawQuery 执行。 */
    private static void execPragma(SQLiteDatabase db, String sql) {
        android.database.Cursor c = db.rawQuery(sql, null);
        try {
            if (c.moveToFirst()) {
                c.getString(0);
            }
        } finally {
            c.close();
        }
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE " + TABLE_META + " ("
                + "id INTEGER PRIMARY KEY CHECK (id = 1),"
                + "format_version INTEGER NOT NULL,"
                + "kdf_algorithm TEXT NOT NULL,"
                + "kdf_iterations INTEGER NOT NULL,"
                + "kdf_salt BLOB NOT NULL,"
                + "encrypted_dek BLOB NOT NULL,"
                + "dek_nonce BLOB NOT NULL,"
                + "dek_check BLOB NOT NULL,"
                + "dek_check_nonce BLOB NOT NULL,"
                + "vault_uuid TEXT NOT NULL,"
                + "created_at INTEGER NOT NULL)");

        db.execSQL("CREATE TABLE " + TABLE_RECORDS + " ("
                + "id TEXT PRIMARY KEY NOT NULL,"
                + "payload BLOB NOT NULL,"
                + "nonce BLOB NOT NULL,"
                + "created_at INTEGER NOT NULL,"
                + "updated_at INTEGER NOT NULL)");

        db.execSQL("CREATE INDEX idx_records_updated ON " + TABLE_RECORDS + "(updated_at DESC)");
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        // 格式版本升级时在此逐步迁移；当前只有版本 1。
        if (oldVersion < 1) {
            onCreate(db);
        }
    }
}
