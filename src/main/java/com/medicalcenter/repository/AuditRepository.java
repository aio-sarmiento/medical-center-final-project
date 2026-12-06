package com.medicalcenter.repository;

import com.medicalcenter.model.AuditEntry;

import java.nio.file.Path;

public class AuditRepository extends JsonRepository<AuditEntry> {

    /** Memory only: nothing is written to disk (used by tests). */
    public AuditRepository() {
        super(AuditEntry.class, null);
    }

    /** Loads and saves audit.json in the given data folder. */
    public AuditRepository(Path dataDir) {
        super(AuditEntry.class, dataDir.resolve("audit.json"));
    }

    @Override
    protected String idOf(AuditEntry entity) {
        return entity.id();
    }
}
