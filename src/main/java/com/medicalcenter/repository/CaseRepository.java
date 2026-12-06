package com.medicalcenter.repository;

import com.medicalcenter.model.MedicalCase;

import java.nio.file.Path;
import java.util.List;

public class CaseRepository extends JsonRepository<MedicalCase> {

    /** Memory only: nothing is written to disk (used by tests). */
    public CaseRepository() {
        super(MedicalCase.class, null);
    }

    /** Loads and saves cases.json in the given data folder. */
    public CaseRepository(Path dataDir) {
        super(MedicalCase.class, dataDir.resolve("cases.json"));
    }

    @Override
    protected String idOf(MedicalCase entity) {
        return entity.getId();
    }

    public List<MedicalCase> findByPatientId(String patientId) {
        return findAll().stream().filter(c -> c.getPatientId().equals(patientId)).toList();
    }

    public List<MedicalCase> findBySpecialist(String username) {
        return findAll().stream().filter(c -> c.getSpecialistUsername().equals(username)).toList();
    }
}
