package com.localvault.importexport;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class ExportFileNameTest {

    @Test
    public void plainTextExportIsMarkedPlain() {
        assertEquals("vault-plain-20261229-2146.txt",
                VaultExporter.exportFileName(false, false, "20261229-2146"));
    }

    @Test
    public void encryptedJsonExportIsMarkedEnc() {
        assertEquals("vault-enc-20261229-2146.json",
                VaultExporter.exportFileName(true, true, "20261229-2146"));
    }

    @Test
    public void plainJsonAndEncryptedTxtKeepExtension() {
        assertEquals("vault-plain-20260101-0000.json",
                VaultExporter.exportFileName(true, false, "20260101-0000"));
        assertEquals("vault-enc-20260101-0000.txt",
                VaultExporter.exportFileName(false, true, "20260101-0000"));
    }
}
