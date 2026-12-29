package com.localvault.search;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.localvault.model.CustomField;
import com.localvault.model.VaultRecord;

import org.junit.Before;
import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public class SearchManagerTest {

    private final List<VaultRecord> records = new ArrayList<>();
    private final SearchManager search = new SearchManager();

    private VaultRecord add(String name) {
        VaultRecord r = new VaultRecord();
        r.topic = name;
        records.add(r);
        return r;
    }

    @Before
    public void setUp() {
        VaultRecord google = add("Google");
        google.category = "邮箱";
        google.app = "Gmail";
        google.website = "https://mail.google.com";
        google.loginName = "user@gmail.com";
        google.password = "S3cretP@ss";
        google.email = "user@gmail.com";
        google.recoveryEmail = "backup@example.com";
        google.phone = "138 0000 1234";
        google.notes = "主账号，用于工作";

        VaultRecord github = add("GitHub");
        github.loginName = "dev-user";
        github.password = "abcdef";
        github.tags.add("开发");
        CustomField field = new CustomField("工单编号", "OPS-9981", CustomField.TYPE_TEXT);
        github.customFields.add(field);
        CustomField secret = new CustomField("PIN", "778899", CustomField.TYPE_PASSWORD);
        github.customFields.add(secret);

        VaultRecord bank = add("招商银行");
        bank.loginName = "6222 0000 1111";
        bank.notes = "工资卡\n备用金";
        bank.password = "pwd-bank";

        search.rebuild(records);
    }

    private List<String> ids(List<VaultRecord> matched) {
        List<String> out = new ArrayList<>();
        for (VaultRecord r : matched) {
            out.add(r.id);
        }
        return out;
    }

    private List<VaultRecord> run(String query) {
        List<String> ids = search.search(query, records);
        List<VaultRecord> out = new ArrayList<>();
        for (String id : ids) {
            for (VaultRecord r : records) {
                if (r.id.equals(id)) {
                    out.add(r);
                    break;
                }
            }
        }
        return out;
    }

    @Test
    public void emptyQueryReturnsAll() {
        assertEquals(3, search.search("", records).size());
        assertEquals(3, search.search("   ", records).size());
    }

    @Test
    public void matchesCaseInsensitively() {
        assertEquals(1, run("GOOGLE").size());
        assertEquals(1, run("gItHuB").size());
    }

    @Test
    public void matchesChinesePartial() {
        assertEquals(1, run("招商").size());
        assertEquals(1, run("银行").size());
        assertEquals(1, run("工作").size());
    }

    @Test
    public void matchesMultipleKeywordsWithAnd() {
        VaultRecord r = run("google gmail").get(0);
        assertEquals("Google", r.topic);
        assertEquals(0, run("google 银行").size());
    }

    @Test
    public void matchesPhoneWithSeparatorsAndPartial() {
        assertEquals(1, run("1380000").size());
        assertEquals(1, run("0000 1234").size());
    }

    @Test
    public void matchesEmailAndRecoveryEmail() {
        assertEquals(1, run("backup@example.com").size());
        assertEquals(1, run("example.com").size());
    }

    @Test
    public void matchesWebsitePartial() {
        assertEquals(1, run("mail.google").size());
    }

    @Test
    public void matchesNotesAndCustomFields() {
        assertEquals(1, run("备用金").size());
        assertEquals(1, run("OPS-9981").size());
        assertEquals(1, run("工单").size());
    }

    @Test
    public void matchesTags() {
        assertEquals(1, run("开发").size());
    }

    @Test
    public void neverMatchesMainPassword() {
        assertTrue(run("S3cretP@ss").isEmpty());
        assertTrue(run("pwd-bank").isEmpty());
        assertTrue(run("abcdef").isEmpty());
    }

    @Test
    public void neverMatchesPasswordTypedCustomField() {
        assertTrue(run("778899").isEmpty());
    }

    @Test
    public void fullWidthInputIsNormalized() {
        assertEquals(1, run("ＧＯＯＧＬＥ").size());
        assertEquals(1, run("１３８００００").size());
    }

    @Test
    public void updateAndRemoveKeepIndexConsistent() {
        VaultRecord r = records.get(2); // 招商银行
        r.topic = "Outlook";
        search.put(r);
        assertTrue(run("招商").isEmpty());
        assertEquals(1, run("Outlook").size());

        search.remove(r.id);
        assertTrue(search.search("Outlook", records).isEmpty());
    }
}
