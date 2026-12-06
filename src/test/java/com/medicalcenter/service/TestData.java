package com.medicalcenter.service;

import com.medicalcenter.model.CaseStatus;
import com.medicalcenter.model.DentalRecord;
import com.medicalcenter.model.MedicalCase;
import com.medicalcenter.model.Patient;
import com.medicalcenter.model.PodiatryRecord;
import com.medicalcenter.model.User;
import com.medicalcenter.model.UserRole;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** Ready-made objects for tests, so each test only shows what matters to it. */
final class TestData {

    static final User RECEPTION = new User("reception", "Laura Garcia", UserRole.RECEPTIONIST, "salt:hash");
    static final User BROWN = new User("drbrown", "Dr. Michael Brown", UserRole.DENTIST, "salt:hash");
    static final User WILSON = new User("drwilson", "Dr. Sarah Wilson", UserRole.PODIATRIST, "salt:hash");
    static final User FINANCE = new User("finance", "Anna Lopez", UserRole.FINANCE, "salt:hash");
    static final User ADMIN = new User("admin", "Sam Taylor", UserRole.ADMIN, "salt:hash");

    private TestData() {
    }

    static Patient john() {
        Patient john = new Patient("PAT-0001", "John", "Smith", LocalDate.of(1985, 5, 15),
                "+34 600 000 000", "john@example.com", LocalDate.of(2026, 11, 17));
        john.setBudget(new BigDecimal("500"));
        return john;
    }

    static DentalRecord dentalRecord() {
        return new DentalRecord(LocalDate.of(2026, 11, 20), "Dental caries", "Restoration",
                "Two cavities", "X-ray; restoration", List.of(16, 17));
    }

    static PodiatryRecord podiatryRecord() {
        return new PodiatryRecord(LocalDate.of(2026, 11, 22), "Plantar fasciitis", "Physical therapy",
                "Heel pain", "Therapy", PodiatryRecord.Foot.RIGHT, "Reduced heel strike", "Normal");
    }

    static MedicalCase openDentalCase(String id) {
        return new MedicalCase(id, "PAT-0001", "drbrown", dentalRecord(), new BigDecimal("200"));
    }

    static MedicalCase openCase(String id) {
        return new MedicalCase(id, "PAT-0001", "drwilson", podiatryRecord(), new BigDecimal("140"));
    }

    static MedicalCase completedCase(String id, BigDecimal actualCost) {
        MedicalCase c = openDentalCase(id);
        c.setApprovedBudget(new BigDecimal("200"));
        c.setActualCost(actualCost);
        c.setStatus(CaseStatus.COMPLETED);
        return c;
    }

    static MedicalCase completedApprovedCase(String id, BigDecimal actualCost) {
        MedicalCase c = completedCase(id, actualCost);
        c.setApproved(true);
        return c;
    }
}
