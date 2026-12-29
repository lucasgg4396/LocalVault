package com.localvault.database;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;

import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import com.localvault.crypto.VaultCryptoException;
import com.localvault.model.VaultRecord;
import com.localvault.repository.VaultRepository;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.File;
import java.io.FileInputStream;
import java.security.GeneralSecurityException;
import java.util.List;

@RunWith(AndroidJUnit4.class)
public class VaultRepositoryTest {

    private Context context;
    private VaultRepository repository;

    @Before
    public void setUp() {
        context = ApplicationProvider.getApplicationContext();
        context.deleteDatabase(VaultDatabase.DB_NAME);
        repository = new VaultRepository(context);
    }

    @After
    public void tearDown() {
        if (repository.isUnlocked()) {
            repository.lock();
        }
        context.deleteDatabase(VaultDatabase.DB_NAME);
    }

    @Test
    public void createUnlockWrongPasswordAndCrud() throws Exception {
        assertFalse(repository.hasVault());
        repository.createVault("master-password".toCharArray());
        assertTrue(repository.isUnlocked());

        VaultRecord record = new VaultRecord();
        record.topic = "测试账号";
        record.category = "邮箱";
        record.email = "secret@example.com";
        record.password = "TopSecret123";
        record.notes = "多行\n备注";
        repository.saveRecord(record);

        assertEquals(1, repository.recordCount());
        assertNotNull(repository.getRecord(record.id));

        repository.lock();
        assertFalse(repository.isUnlocked());

        try {
            repository.unlock("wrong-password".toCharArray());
            fail("wrong password must fail");
        } catch (GeneralSecurityException expected) {
            // ok
        }

        repository.unlock("master-password".toCharArray());
        VaultRecord loaded = repository.getRecord(record.id);
        assertNotNull(loaded);
        assertEquals("测试账号", loaded.topic);
        assertEquals("TopSecret123", loaded.password);
        assertEquals("多行\n备注", loaded.notes);
        assertTrue(repository.verifyIntegrity().isEmpty());
        assertEquals(1, repository.search("secret@example.com").size());
        assertEquals(0, repository.search("TopSecret123").size());
    }

    @Test
    public void databaseFileContainsNoPlaintext() throws Exception {
        repository.createVault("master-password".toCharArray());
        VaultRecord record = new VaultRecord();
        record.topic = "明文检测";
        record.email = "secret@example.com";
        record.password = "TopSecret123";
        record.notes = "普通备注内容";
        repository.saveRecord(record);
        repository.lock();

        File dbFile = context.getDatabasePath(VaultDatabase.DB_NAME);
        assertTrue(dbFile.exists());
        byte[] content = new byte[(int) dbFile.length()];
        FileInputStream in = new FileInputStream(dbFile);
        try {
            int read = in.read(content);
            assertEquals(content.length, read);
        } finally {
            in.close();
        }
        String raw = new String(content, "ISO-8859-1");
        assertFalse(raw.contains("secret@example.com"));
        assertFalse(raw.contains("TopSecret123"));
        assertFalse(raw.contains("明文检测"));
        assertFalse(raw.contains("普通备注内容"));

        // 直接检查 payload BLOB 也不含明文
        SQLiteDatabase db = SQLiteDatabase.openDatabase(dbFile.getAbsolutePath(), null,
                SQLiteDatabase.OPEN_READONLY);
        try {
            Cursor c = db.rawQuery("SELECT payload FROM records", null);
            while (c.moveToNext()) {
                String payload = new String(c.getBlob(0), "ISO-8859-1");
                assertFalse(payload.contains("secret@example.com"));
                assertFalse(payload.contains("TopSecret123"));
            }
            c.close();
        } finally {
            db.close();
        }
    }

    @Test
    public void changeMasterPasswordKeepsData() throws Exception {
        repository.createVault("old-password".toCharArray());
        VaultRecord record = new VaultRecord();
        record.topic = "Keep";
        record.loginName = "keep-user";
        repository.saveRecord(record);

        repository.changeMasterPassword("old-password".toCharArray(), "new-password".toCharArray());
        repository.lock();

        try {
            repository.unlock("old-password".toCharArray());
            fail("old password must fail");
        } catch (GeneralSecurityException expected) {
            // ok
        }
        repository.unlock("new-password".toCharArray());
        assertNotNull(repository.getRecord(record.id));
        assertEquals("keep-user", repository.getRecord(record.id).loginName);
    }

    @Test
    public void tamperedRecordIsDetectedButOthersSurvive() throws Exception {
        repository.createVault("master-password".toCharArray());
        VaultRecord a = new VaultRecord();
        a.topic = "A";
        repository.saveRecord(a);
        VaultRecord b = new VaultRecord();
        b.topic = "B";
        repository.saveRecord(b);
        repository.lock();

        File dbFile = context.getDatabasePath(VaultDatabase.DB_NAME);
        SQLiteDatabase db = SQLiteDatabase.openDatabase(dbFile.getAbsolutePath(), null,
                SQLiteDatabase.OPEN_READWRITE);
        try {
            Cursor c = db.rawQuery("SELECT id, payload FROM records WHERE id=?", new String[]{a.id});
            assertTrue(c.moveToFirst());
            byte[] payload = c.getBlob(1);
            payload[0] ^= 0x01;
            c.close();
            ContentValues values = new ContentValues();
            values.put("payload", payload);
            db.update("records", values, "id=?", new String[]{a.id});
        } finally {
            db.close();
        }

        repository.unlock("master-password".toCharArray());
        List<VaultRecord> records = repository.listRecords();
        assertEquals(1, records.size());
        assertEquals("B", records.get(0).topic);
        assertEquals(1, repository.getCorruptedIds().size());
        assertEquals(1, repository.verifyIntegrity().size());
    }

    @Test
    public void importTransactionSavesAllRecords() throws Exception {
        repository.createVault("master-password".toCharArray());
        java.util.List<VaultRecord> list = new java.util.ArrayList<>();
        for (int i = 0; i < 50; i++) {
            VaultRecord r = new VaultRecord();
            r.topic = "批量" + i;
            r.loginName = "user" + i;
            list.add(r);
        }
        repository.saveImported(list);
        assertEquals(50, repository.recordCount());
        assertEquals(1, repository.search("user42").size());
    }
}
