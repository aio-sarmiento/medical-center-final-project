package com.medicalcenter.repository;

import com.medicalcenter.model.Patient;

import java.nio.file.Path;

public class PatientRepository extends JsonRepository<Patient> {

    /** Memory only: nothing is written to disk (used by tests). */
    public PatientRepository() {
        super(Patient.class, null);
    }

    /** Loads and saves patients.json in the given data folder. */
    public PatientRepository(Path dataDir) {
        super(Patient.class, dataDir.resolve("patients.json"));
    }

    @Override
    protected String idOf(Patient entity) {
        return entity.getId();
    }
}
