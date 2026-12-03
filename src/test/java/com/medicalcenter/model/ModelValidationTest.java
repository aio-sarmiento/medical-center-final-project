package com.medicalcenter.model;

import com.medicalcenter.exception.InvalidInputException;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** The model protects itself: an invalid object cannot be created, whoever calls the constructor. */
class ModelValidationTest {

    @Test
    void dentalRecord_rejectsInvalidToothNumber() {
        assertThrows(InvalidInputException.class, () -> new DentalRecord(LocalDate.of(2026, 11, 20),
                "Caries", "Restoration", "", "Plan", List.of(16, 99)));
    }

    @Test
    void medicalCase_specialtyComesFromItsRecord() {
        MedicalCase c = new MedicalCase("POD-001", "PAT-0001", "drwilson", new PodiatryRecord(LocalDate.of(2026, 11, 22),
                "Plantar fasciitis", "Therapy", "", "Plan", PodiatryRecord.Foot.RIGHT, "", ""), BigDecimal.TEN);

        assertEquals(Specialty.PODIATRY, c.getSpecialty());
    }

    @Test
    void medicalCase_rejectsNegativeActualCost() {
        MedicalCase c = new MedicalCase("DEN-001", "PAT-0001", "drbrown", new DentalRecord(LocalDate.of(2026, 11, 20),
                "Caries", "Restoration", "", "Plan", List.of(16)), BigDecimal.TEN);

        assertThrows(InvalidInputException.class, () -> c.setActualCost(new BigDecimal("-1")));
    }

    @Test
    void appointment_rejectsZeroDuration() {
        assertThrows(InvalidInputException.class, () -> new Appointment("APT-0001", "PAT-0001", "drbrown",
                Specialty.DENTISTRY, LocalDateTime.of(2026, 11, 20, 10, 30), 0, "Consultation"));
    }
}
