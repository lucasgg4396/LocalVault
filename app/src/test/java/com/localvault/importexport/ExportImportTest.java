package com.localvault.importexport;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import com.localvault.model.CustomField;
import com.localvault.model.VaultRecord;
import com.localvault.settings.FieldPolicy;

import org.json.JSONObject;
import org.junit.Before;
import org.junit.Test;

import java.io.StringReader;
import java.io.StringWriter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public class ExportImportTest {

    private List<VaultRecord> records;

    @Before
    public void setUp() {
        records = new ArrayList<>();
        VaultRecord google = new VaultRecord();
        google.topic = "Google 账号";
        google.category = "邮箱";
        google.app = "Gmail";
        google.website = "https://google.com";
        google.loginName = "user@gmail.com";
        google.password = "S3cretP@ss!中文";
        google.secret = "任意格式 key/中文 原样保留";
        google.phone = "138 0000 1234";
        google.email = "user@gmail.com";
        google.recoveryEmail = "backup@example.com";
        google.twoFactor = "Google Authenticator";
        google.twoFactorSecret = "JBSWY3DPEHPK3PXP";
        google.twoFactorRecovery = "1111-2222-3333";
        google.registeredAt = "2020-05-01";
        google.notes = "第一行备注\n第二行 \"quoted\" 备注";
        google.tags = new ArrayList<>(Arrays.asList("工作", "重要"));
        CustomField field = new CustomField("密保提示", "母亲的生日", CustomField.TYPE_TEXT);
        google.customFields.add(field);
        records.add(google);

        VaultRecord simple = new VaultRecord();
        simple.topic = "GitHub";
        simple.loginName = "dev";
        simple.password = "abc123";
        simple.status = VaultRecord.STATUS_DELETED;
        records.add(simple);
    }

    @Test
    public void jsonExportKeepsUrlReadableAfterRoundTrip() throws Exception {
        StringWriter out = new StringWriter();
        VaultExporter.exportJson(out, records, VaultExporter.FieldMode.PLAINTEXT,
                FieldPolicy.allPlaintext(), null);
        String json = out.toString();

        assertTrue(json.contains("https://google.com"));
        assertFalse(json.contains("\\/"));

        VaultImporter.ParseResult parsed = VaultImporter.parse(json);
        assertEquals("json", parsed.format);
        parsed.decrypt(null);
        assertEquals(0, parsed.errors.size());
        assertEquals("https://google.com", parsed.records.get(0).website);
        assertEquals("任意格式 key/中文 原样保留", parsed.records.get(0).secret);
    }

    @Test
    public void txtPlaintextRoundTrip() throws Exception {
        StringWriter out = new StringWriter();
        VaultExporter.exportTxt(out, records, VaultExporter.FieldMode.PLAINTEXT,
                FieldPolicy.allPlaintext(), null);

        assertFalse(out.toString().contains("\"enc\":true"));

        VaultImporter.ParseResult parsed = VaultImporter.parse(out.toString());
        assertEquals("txt", parsed.format);
        assertFalse(parsed.requiresPassword());
        parsed.decrypt(null);

        assertEquals(2, parsed.records.size());
        assertEquals(0, parsed.errors.size());
        VaultRecord first = parsed.records.get(0);
        assertEquals(records.get(0).id, first.id);
        assertEquals("Google 账号", first.topic);
        assertEquals("S3cretP@ss!中文", first.password);
        assertEquals("任意格式 key/中文 原样保留", first.secret);
        assertEquals("Google Authenticator", first.twoFactor);
        assertEquals("JBSWY3DPEHPK3PXP", first.twoFactorSecret);
        assertEquals("1111-2222-3333", first.twoFactorRecovery);
        assertEquals("2020-05-01", first.registeredAt);
        assertEquals(VaultRecord.STATUS_NORMAL, first.status);
        assertEquals(VaultRecord.STATUS_DELETED, parsed.records.get(1).status);
        assertEquals("第一行备注\n第二行 \"quoted\" 备注", first.notes);
        assertEquals(2, first.tags.size());
        assertEquals("母亲的生日", first.customFields.get(0).value);
    }

    @Test
    public void txtEncryptedRoundTripAndWrongPassword() throws Exception {
        char[] password = "backup-pass-123".toCharArray();
        FieldPolicy policy = FieldPolicy.defaults();
        StringWriter out = new StringWriter();
        VaultExporter.exportTxt(out, records, VaultExporter.FieldMode.POLICY, policy, password);

        assertTrue(out.toString().contains("\"enc\":true"));
        assertFalse(out.toString().contains("S3cretP@ss"));
        assertFalse(out.toString().contains("backup@example.com"));
        assertFalse(out.toString().contains("138 0000 1234"));

        VaultImporter.ParseResult parsed = VaultImporter.parse(out.toString());
        assertTrue(parsed.requiresPassword());
        try {
            parsed.decrypt("wrong-password".toCharArray());
            fail("wrong password must fail");
        } catch (Exception expected) {
            // ok
        }

        parsed.decrypt(password);
        assertEquals(2, parsed.records.size());
        assertEquals("S3cretP@ss!中文", parsed.records.get(0).password);
        assertEquals("backup@example.com", parsed.records.get(0).recoveryEmail);
        // 邮箱在默认策略下为加密字段，明文不应出现
        assertEquals("user@gmail.com", parsed.records.get(0).email);
    }

    @Test
    public void jsonEncryptedRoundTrip() throws Exception {
        char[] password = "backup-pass".toCharArray();
        StringWriter out = new StringWriter();
        VaultExporter.exportJson(out, records, VaultExporter.FieldMode.SENSITIVE,
                FieldPolicy.defaults(), password);

        VaultImporter.ParseResult parsed = VaultImporter.parse(out.toString());
        assertEquals("json", parsed.format);
        parsed.decrypt(password);
        assertEquals(2, parsed.records.size());
        assertEquals("S3cretP@ss!中文", parsed.records.get(0).password);
        assertEquals("母亲的生日", parsed.records.get(0).customFields.get(0).value);
    }

    @Test
    public void tamperedFieldIsRejected() throws Exception {
        char[] password = "backup-pass".toCharArray();
        StringWriter out = new StringWriter();
        VaultExporter.exportJson(out, records, VaultExporter.FieldMode.POLICY,
                FieldPolicy.defaults(), password);

        JSONObject root = new JSONObject(out.toString());
        JSONObject rec = root.getJSONArray("records").getJSONObject(0);
        JSONObject pwd = rec.getJSONObject("password");
        String c = pwd.getString("c");
        // 翻转一个 base64 字符，破坏 GCM 认证
        char first = c.charAt(0) == 'A' ? 'B' : 'A';
        pwd.put("c", first + c.substring(1));

        VaultImporter.ParseResult parsed = VaultImporter.parse(root.toString());
        parsed.decrypt(password);
        assertEquals(1, parsed.records.size());
        assertFalse(parsed.errors.isEmpty());
    }

    @Test
    public void fieldSwapIsRejectedByAad() throws Exception {
        char[] password = "backup-pass".toCharArray();
        StringWriter out = new StringWriter();
        VaultExporter.exportJson(out, records, VaultExporter.FieldMode.POLICY,
                FieldPolicy.defaults(), password);

        JSONObject root = new JSONObject(out.toString());
        JSONObject rec = root.getJSONArray("records").getJSONObject(0);
        rec.put("loginName", rec.getJSONObject("password"));

        VaultImporter.ParseResult parsed = VaultImporter.parse(root.toString());
        parsed.decrypt(password);
        assertEquals(1, parsed.records.size());
        assertEquals(1, parsed.errors.size());
    }

    @Test
    public void unsupportedVersionIsRejected() throws Exception {
        String json = "{\"format\":\"vault\",\"version\":99,\"records\":[]}";
        try {
            VaultImporter.parse(json);
            fail("future version must be rejected");
        } catch (VaultImporter.UnsupportedFormatException expected) {
            // ok
        }
    }

    @Test
    public void illegalLinesAreReportedButOthersImported() throws Exception {
        String txt = "{\"topic\":\"A\"}\nnot-json\n{\"topic\":\"B\"}\n";
        VaultImporter.ParseResult parsed = VaultImporter.parse(txt);
        parsed.decrypt(null);
        assertEquals(2, parsed.records.size());
        assertEquals(1, parsed.errors.size());
        assertNotNull(parsed.records.get(0).id);
    }

    @Test
    public void plaintextExportDoesNotRequirePassword() throws Exception {
        assertFalse(VaultExporter.requiresEncryption(VaultExporter.FieldMode.PLAINTEXT,
                FieldPolicy.defaults(), records));
        assertTrue(VaultExporter.requiresEncryption(VaultExporter.FieldMode.SENSITIVE,
                FieldPolicy.defaults(), records));
        try {
            StringWriter out = new StringWriter();
            VaultExporter.exportJson(out, records, VaultExporter.FieldMode.SENSITIVE,
                    FieldPolicy.defaults(), null);
            fail("encrypted export without password must fail");
        } catch (Exception expected) {
            // ok
        }
    }

    @Test
    public void prettyPrintedJsonWithoutRecordsReportsSingleError() throws Exception {
        String json = "{\n  \"version\": 3,\n  \"artifactType\": {\n"
                + "    \"type\": \"APK\"\n  }\n}";
        VaultImporter.ParseResult parsed = VaultImporter.parse(json);
        assertEquals(0, parsed.total());
        assertEquals(1, parsed.errors.size());
        parsed.decrypt(null);
        assertTrue(parsed.records.isEmpty());
    }

    @Test
    public void prettyPrintedVaultJsonStillImports() throws Exception {
        String json = "{\n  \"format\": \"vault\",\n  \"version\": 1,\n  \"records\": [\n"
                + "    {\"id\": \"r1\", \"topic\": \"示例\"}\n  ]\n}";
        VaultImporter.ParseResult parsed = VaultImporter.parse(json);
        parsed.decrypt(null);
        assertEquals(1, parsed.total());
        assertEquals(1, parsed.records.size());
        assertTrue(parsed.errors.isEmpty());
        assertEquals("示例", parsed.records.get(0).topic);
    }
}
