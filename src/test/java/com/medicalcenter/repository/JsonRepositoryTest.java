package com.medicalcenter.repository;

import com.medicalcenter.exception.DataStorageException;
import com.medicalcenter.model.Appointment;
import com.medicalcenter.model.AppointmentStatus;
import com.medicalcenter.model.AuditEntry;
import com.medicalcenter.model.CaseStatus;
import com.medicalcenter.model.DentalRecord;
import com.medicalcenter.model.MedicalCase;
import com.medicalcenter.model.Patient;
import com.medicalcenter.model.PodiatryRecord;
import com.medicalcenter.model.RecordLock;
import com.medicalcenter.model.Specialty;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** "Restarting" = creating a new repository on the same folder: it must find what the old one saved. */
class JsonRepositoryTest {

    @TempDir
    Path dataDir;

    private static Patient john() {
        Patient john = new Patient("PAT-0001", "John", "Smith", LocalDate.of(1985, 5, 15),
                "+34 600 000 000", "john@example.com", LocalDate.of(2026, 11, 17));
        john.setBudget(new BigDecimal("500.00"));
        john.setMedicalNotes("Allergic to penicillin");
        return john;
    }

    @Test
    void savedPatient_isStillThereAfterRestart() {
        new PatientRepository(dataDir).save(john());

        Patient loaded = new PatientRepository(dataDir).findById("PAT-0001").orElseThrow();

        assertEquals("John Smith", loaded.getFullName());
        assertEquals(LocalDate.of(1985, 5, 15), loaded.getDateOfBirth());
        assertEquals(new BigDecimal("500.00"), loaded.getBudget());
        assertEquals("Allergic to penicillin", loaded.getMedicalNotes());
        assertTrue(Files.exists(dataDir.resolve("patients.json")));
    }

    @Test
    void changesSavedAfterAnUpdate_areKept() {
        PatientRepository repository = new PatientRepository(dataDir);
        Patient john = repository.save(john());
        john.setEmail("new@example.com");
        repository.save(john);

        assertEquals("new@example.com", new PatientRepository(dataDir).findById("PAT-0001").orElseThrow().getEmail());
    }

    @Test
    void cases_keepTheirSpecialtyRecordType() {
        CaseRepository repository = new CaseRepository(dataDir);
        MedicalCase dental = new MedicalCase("DEN-001", "PAT-0001", "drbrown", new DentalRecord(LocalDate.of(2026, 11, 20),
                "Dental caries", "Restoration", "Two cavities", "Restoration", List.of(16, 17)), new BigDecimal("200"));
        dental.setStatus(CaseStatus.COMPLETED);
        dental.setApproved(true);
        repository.save(dental);
        repository.save(new MedicalCase("POD-001", "PAT-0001", "drwilson", new PodiatryRecord(LocalDate.of(2026, 11, 22),
                "Plantar fasciitis", "Therapy", "", "Therapy", PodiatryRecord.Foot.RIGHT, "Reduced", "Normal"),
                new BigDecimal("140")));

        CaseRepository reloaded = new CaseRepository(dataDir);
        MedicalCase den = reloaded.findById("DEN-001").orElseThrow();
        MedicalCase pod = reloaded.findById("POD-001").orElseThrow();

        DentalRecord record = assertInstanceOf(DentalRecord.class, den.getRecord());
        assertEquals(List.of(16, 17), record.getAffectedTeeth());
        assertTrue(den.isEligibleForPayment());
        assertEquals(Specialty.PODIATRY, pod.getSpecialty());
        assertEquals(PodiatryRecord.Foot.RIGHT, ((PodiatryRecord) pod.getRecord()).getAffectedFoot());
    }

    @Test
    void appointmentsAndRecords_keepTimesAndStatus() {
        LocalDateTime start = LocalDateTime.of(2026, 11, 20, 10, 30);
        Appointment appointment = new Appointment("APT-0001", "PAT-0001", "drbrown", Specialty.DENTISTRY, start, 45, "Check-up");
        appointment.setStatus(AppointmentStatus.CONFIRMED);
        new AppointmentRepository(dataDir).save(appointment);
        new AuditRepository(dataDir).save(new AuditEntry("AUD-001", start, "finance", "SET_BUDGET", "PAT-0001", "0", "500"));
        new LockRepository(dataDir).save(new RecordLock("PAT-0001", "drbrown", "Dr. Michael Brown", start, start.plusMinutes(15)));

        Appointment loaded = new AppointmentRepository(dataDir).findById("APT-0001").orElseThrow();
        assertEquals(start.plusMinutes(45), loaded.getEnd());
        assertEquals(AppointmentStatus.CONFIRMED, loaded.getStatus());
        assertEquals(start, new AuditRepository(dataDir).findById("AUD-001").orElseThrow().timestamp());
        assertEquals("drbrown", new LockRepository(dataDir).findById("PAT-0001").orElseThrow().ownerUsername());
    }

    @Test
    void deleteById_isKeptAfterRestart() {
        LockRepository locks = new LockRepository(dataDir);
        LocalDateTime now = LocalDateTime.of(2026, 11, 20, 10, 30);
        locks.save(new RecordLock("PAT-0001", "drbrown", "Dr. Michael Brown", now, now.plusMinutes(15)));
        locks.deleteById("PAT-0001");

        assertEquals(0, new LockRepository(dataDir).count());
    }

    @Test
    void memoryOnlyRepository_writesNoFile() throws Exception {
        new PatientRepository().save(john());

        try (var files = Files.list(dataDir)) {
            assertEquals(0, files.count());
        }
    }

    @Test
    void ids_listsEveryStoredId() {
        PatientRepository repository = new PatientRepository(dataDir);
        repository.save(john());

        assertEquals(java.util.Set.of("PAT-0001"), repository.ids());
    }

    @Test
    void brokenFile_givesClearStorageError() throws Exception {
        Files.writeString(dataDir.resolve("patients.json"), "{ not json");

        DataStorageException e = assertThrows(DataStorageException.class, () -> new PatientRepository(dataDir));
        assertTrue(e.getMessage().contains("patients.json"));
        assertFalse(e.getMessage().isBlank());
    }
}
