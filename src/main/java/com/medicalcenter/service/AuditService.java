package com.medicalcenter.service;

import com.medicalcenter.exception.ExportFailedException;
import com.medicalcenter.model.AuditEntry;
import com.medicalcenter.model.User;
import com.medicalcenter.repository.AuditRepository;
import com.medicalcenter.util.IdGenerator;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.BufferedWriter;
import java.io.IOException;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;

/** Records who changed which cost, budget or approval, and when. Entries are only ever added, never edited. */
public class AuditService {

    private static final Logger log = LoggerFactory.getLogger(AuditService.class);

    private final AuditRepository auditRepository;
    private final IdGenerator ids;
    private final Clock clock;

    public AuditService(AuditRepository auditRepository, IdGenerator ids, Clock clock) {
        this.auditRepository = auditRepository;
        this.ids = ids;
        this.clock = clock;
    }

    public AuditEntry record(User user, String action, String target, Object oldValue, Object newValue) {
        AuditEntry entry = new AuditEntry(ids.next("AUD", 3), LocalDateTime.now(clock), user.getUsername(),
                action, target, String.valueOf(oldValue), String.valueOf(newValue));
        log.info("AUDIT {} {} {} {} -> {}", entry.username(), action, target, entry.oldValue(), entry.newValue());
        return auditRepository.save(entry);
    }

    public List<AuditEntry> findAll() {
        return auditRepository.findAll();
    }

    /** Writes the whole log as CSV. try-with-resources closes the file even if writing fails. */
    public Path exportCsv(Path file) {
        try (BufferedWriter writer = Files.newBufferedWriter(file)) {
            writeCsv(writer);
            return file.toAbsolutePath();
        } catch (IOException e) {
            log.error("Could not export the audit log to {}", file, e);
            throw new ExportFailedException("Could not write the audit log to " + file + ".");
        }
    }

    /** The CSV text itself: one header line, then one line per entry. Used by the file export and the web download. */
    public void writeCsv(Writer writer) throws IOException {
        writer.write("id,timestamp,user,action,target,old_value,new_value\n");
        for (AuditEntry e : auditRepository.findAll()) {
            writer.write(String.join(",", e.id(), e.timestamp().toString(), e.username(), e.action(),
                    e.target(), csv(e.oldValue()), csv(e.newValue())) + "\n");
        }
    }

    private static String csv(String value) {
        return "\"" + value.replace("\"", "\"\"") + "\"";
    }
}
