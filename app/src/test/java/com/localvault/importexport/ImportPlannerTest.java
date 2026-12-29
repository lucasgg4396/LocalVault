package com.localvault.importexport;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.localvault.model.CustomField;
import com.localvault.model.VaultRecord;

import org.junit.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class ImportPlannerTest {

    private VaultRecord record(String topic, String website, String loginName, String email, String phone) {
        VaultRecord r = new VaultRecord();
        r.topic = topic;
        r.website = website;
        r.loginName = loginName;
        r.email = email;
        r.phone = phone;
        return r;
    }

    @Test
    public void detectsDuplicateByTopicAndUsername() {
        VaultRecord existing = record("淘宝", "taobao.com", "lucas", "lucas@qq.com", "13800001234");
        // 主题 + 登录名相同即重复，站点不同也判重
        assertTrue(ImportPlanner.isDuplicate(
                record("淘宝", "m.taobao.com", "Lucas", "", ""), existing));
        assertTrue(ImportPlanner.isDuplicate(
                record("淘宝", "", "lucas", "", ""), existing));
    }

    @Test
    public void differentTopicOrUsernameIsNotDuplicate() {
        VaultRecord existing = record("淘宝", "taobao.com", "lucas", "lucas@qq.com", "13800001234");
        // 主题不同：同一站内账号但主题不同
        assertFalse(ImportPlanner.isDuplicate(
                record("淘宝小号", "taobao.com", "lucas", "", ""), existing));
        // 登录名不同
        assertFalse(ImportPlanner.isDuplicate(
                record("淘宝", "taobao.com", "other", "", ""), existing));
        // 任一方未填登录名
        assertFalse(ImportPlanner.isDuplicate(
                record("淘宝", "taobao.com", "", "", ""), existing));
        // 仅联系方式相同
        assertFalse(ImportPlanner.isDuplicate(
                record("淘宝", "taobao.com", "", "lucas@qq.com", "13800001234"), existing));
        // 应用名相同不参与判重
        VaultRecord wechat = record("微信", "", "wx_lucas", "", "");
        wechat.app = "WeChat";
        VaultRecord other = record("另一个主题", "", "WX_LUCAS", "", "");
        other.app = "wechat";
        assertFalse(ImportPlanner.isDuplicate(other, wechat));
    }

    @Test
    public void addAllRegeneratesIdCollision() {
        VaultRecord existing = record("A", "", "", "", "");
        VaultRecord incoming = record("B", "", "", "", "");
        incoming.id = existing.id;
        List<VaultRecord> existingList = new ArrayList<>();
        existingList.add(existing);
        List<VaultRecord> incomingList = new ArrayList<>();
        incomingList.add(incoming);

        ImportPlanner.Plan plan = ImportPlanner.build(incomingList, existingList,
                ImportPlanner.Strategy.ADD_ALL, null);
        assertEquals(1, plan.toWrite.size());
        assertFalse(existing.id.equals(plan.toWrite.get(0).id));
    }

    @Test
    public void skipDuplicatesSkips() {
        VaultRecord existing = record("A", "", "user", "", "");
        List<VaultRecord> existingList = new ArrayList<>();
        existingList.add(existing);
        List<VaultRecord> incoming = new ArrayList<>();
        incoming.add(record("A", "", "user", "", ""));

        ImportPlanner.Plan plan = ImportPlanner.build(incoming, existingList,
                ImportPlanner.Strategy.SKIP_DUPLICATES, null);
        assertEquals(0, plan.toWrite.size());
        assertEquals(1, plan.skipped);
    }

    @Test
    public void overwriteKeepsExistingId() {
        VaultRecord existing = record("A", "", "user", "", "");
        existing.id = "id-existing";
        List<VaultRecord> existingList = new ArrayList<>();
        existingList.add(existing);
        VaultRecord in = record("A", "", "user", "", "");
        in.password = "new-pass";
        List<VaultRecord> incoming = new ArrayList<>();
        incoming.add(in);

        ImportPlanner.Plan plan = ImportPlanner.build(incoming, existingList,
                ImportPlanner.Strategy.OVERWRITE, null);
        assertEquals(1, plan.toWrite.size());
        assertEquals("id-existing", plan.toWrite.get(0).id);
        assertEquals("new-pass", plan.toWrite.get(0).password);
    }

    @Test
    public void mergeKeepsExistingValuesAndAddsNew() {
        VaultRecord existing = record("A", "", "user", "a@b.com", "");
        existing.notes = "old";
        existing.tags = new ArrayList<>();
        existing.tags.add("t1");
        existing.customFields = new ArrayList<>();
        existing.customFields.add(new CustomField("field1", "v1", CustomField.TYPE_TEXT));
        List<VaultRecord> existingList = new ArrayList<>();
        existingList.add(existing);

        VaultRecord in = record("A", "", "user", "a@b.com", "");
        in.notes = "new";
        in.password = "added";
        in.tags = new ArrayList<>();
        in.tags.add("t2");
        in.customFields.add(new CustomField("field2", "v2", CustomField.TYPE_TEXT));
        List<VaultRecord> incoming = new ArrayList<>();
        incoming.add(in);

        ImportPlanner.Plan plan = ImportPlanner.build(incoming, existingList,
                ImportPlanner.Strategy.MERGE, null);
        VaultRecord merged = plan.toWrite.get(0);
        assertEquals("old", merged.notes);
        assertEquals("added", merged.password);
        assertEquals(2, merged.tags.size());
        assertEquals(2, merged.customFields.size());
    }

    @Test
    public void askStrategyUsesDecisions() {
        VaultRecord existing = record("A", "", "user", "", "");
        List<VaultRecord> existingList = new ArrayList<>();
        existingList.add(existing);
        List<VaultRecord> incoming = new ArrayList<>();
        incoming.add(record("A", "", "user", "", ""));

        Map<Integer, Boolean> keep = new HashMap<>();
        keep.put(0, Boolean.FALSE);
        ImportPlanner.Plan plan = ImportPlanner.build(incoming, existingList,
                ImportPlanner.Strategy.ASK, keep);
        assertEquals(0, plan.toWrite.size());
        assertEquals(1, plan.skipped);

        Map<Integer, Boolean> replace = new HashMap<>();
        replace.put(0, Boolean.TRUE);
        plan = ImportPlanner.build(incoming, new ArrayList<>(existingList),
                ImportPlanner.Strategy.ASK, replace);
        assertEquals(1, plan.toWrite.size());
    }
}
