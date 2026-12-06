package com.medicalcenter.repository;

import com.medicalcenter.model.PatientPayment;

import java.nio.file.Path;
import java.util.List;

public class PaymentRepository extends JsonRepository<PatientPayment> {

    /** Memory only: nothing is written to disk (used by tests). */
    public PaymentRepository() {
        super(PatientPayment.class, null);
    }

    /** Loads and saves payments.json in the given data folder. */
    public PaymentRepository(Path dataDir) {
        super(PatientPayment.class, dataDir.resolve("payments.json"));
    }

    @Override
    protected String idOf(PatientPayment entity) {
        return entity.id();
    }

    public List<PatientPayment> findByPatientId(String patientId) {
        return findAll().stream().filter(p -> p.patientId().equals(patientId)).toList();
    }
}
