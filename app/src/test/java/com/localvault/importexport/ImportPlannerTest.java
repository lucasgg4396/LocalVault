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

    private VaultRecord record(String name, String website, String username, String email, String phone) {
        VaultRecord r = new VaultRecord();
        r.name = name;
        r.website = website;
        r.username = username;
        r.email = email;
        r.phone = phone;
        return r;
    }

    @Test
    public void detectsDuplicateByEmailPhoneAndNameSite() {
        VaultRecord existing = record("Google", "google.com", "user", "User@Gmail.com", "13800001234");
        assertTrue(ImportPlanner.isDuplicate(
                record("Other", "", "", "user@gmail.com", ""), existing));
        assertTrue(ImportPlanner.isDuplicate(
                record("X", "", "", "", "+86 138-0000-1234"), existing));
        assertTrue(ImportPlanner.isDuplicate(
                record("google", "https://www.google.com/login", "someone", "", ""), existing));
        assertTrue(ImportPlanner.isDuplicate(
                record("Google", "", "user", "", ""), existing));
        assertFalse(ImportPlanner.isDuplicate(
                record("Other", "other.com", "other", "other@example.com", "13900000000"), existing));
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
        VaultRecord existing = record("A", "", "", "a@b.com", "");
        List<VaultRecord> existingList = new ArrayList<>();
        existingList.add(existing);
        List<VaultRecord> incoming = new ArrayList<>();
        incoming.add(record("A", "", "", "a@b.com", ""));

        ImportPlanner.Plan plan = ImportPlanner.build(incoming, existingList,
                ImportPlanner.Strategy.SKIP_DUPLICATES, null);
        assertEquals(0, plan.toWrite.size());
        assertEquals(1, plan.skipped);
    }

    @Test
    public void overwriteKeepsExistingId() {
        VaultRecord existing = record("A", "", "", "a@b.com", "");
        existing.id = "id-existing";
        List<VaultRecord> existingList = new ArrayList<>();
        existingList.add(existing);
        VaultRecord in = record("A", "", "", "a@b.com", "");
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
        VaultRecord existing = record("A", "", "", "a@b.com", "");
        List<VaultRecord> existingList = new ArrayList<>();
        existingList.add(existing);
        List<VaultRecord> incoming = new ArrayList<>();
        incoming.add(record("A", "", "", "a@b.com", ""));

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
