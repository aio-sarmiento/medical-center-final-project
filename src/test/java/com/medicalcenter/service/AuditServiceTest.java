package com.medicalcenter.service;

import com.medicalcenter.exception.ExportFailedException;
import com.medicalcenter.model.AuditEntry;
import com.medicalcenter.repository.AuditRepository;
import com.medicalcenter.util.IdGenerator;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.StringWriter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AuditServiceTest {

    private AuditService auditService;

    @BeforeEach
    void setUp() {
        Clock clock = Clock.fixed(Instant.parse("2026-11-20T10:30:00Z"), ZoneOffset.UTC);
        auditService = new AuditService(new AuditRepository(), new IdGenerator(), clock);
    }

    @Test
    void record_storesWhoWhatAndWhen() {
        AuditEntry entry = auditService.record(TestData.FINANCE, "SET_BUDGET", "PAT-0001", 0, 500);

        assertEquals("AUD-001", entry.id());
        assertEquals("finance", entry.username());
        assertEquals(LocalDateTime.of(2026, 11, 20, 10, 30), entry.timestamp());
        assertEquals("0", entry.oldValue());
        assertEquals("500", entry.newValue());
        assertEquals(1, auditService.findAll().size());
    }

    @Test
    void writeCsv_hasHeaderAndQuotesValues() throws Exception {
        auditService.record(TestData.BROWN, "RECORD_COST", "DEN-001", "say \"hi\"", 180);
        StringWriter out = new StringWriter();

        auditService.writeCsv(out);

        String[] lines = out.toString().split("\n");
        assertEquals("id,timestamp,user,action,target,old_value,new_value", lines[0]);
        assertTrue(lines[1].endsWith("\"say \"\"hi\"\"\",\"180\""));
    }

    @Test
    void exportCsv_writesFile(@TempDir Path dir) throws Exception {
        auditService.record(TestData.FINANCE, "SET_BUDGET", "PAT-0001", 0, 500);

        Path file = auditService.exportCsv(dir.resolve("audit.csv"));

        assertEquals(2, Files.readAllLines(file).size());
    }

    @Test
    void exportCsv_toMissingFolder_throwsExportFailed(@TempDir Path dir) {
        assertThrows(ExportFailedException.class, () -> auditService.exportCsv(dir.resolve("no/such/folder/audit.csv")));
    }
}
