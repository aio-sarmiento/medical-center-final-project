package com.medicalcenter.repository;

import com.medicalcenter.model.RecordLock;

import java.nio.file.Path;

public class LockRepository extends JsonRepository<RecordLock> {

    /** Memory only: nothing is written to disk (used by tests). */
    public LockRepository() {
        super(RecordLock.class, null);
    }

    /** Loads and saves locks.json in the given data folder. */
    public LockRepository(Path dataDir) {
        super(RecordLock.class, dataDir.resolve("locks.json"));
    }

    @Override
    protected String idOf(RecordLock entity) {
        return entity.patientId();
    }
}
