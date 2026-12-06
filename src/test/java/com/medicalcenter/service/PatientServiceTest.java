package com.medicalcenter.service;

import com.medicalcenter.exception.InvalidInputException;
import com.medicalcenter.exception.PatientNotFoundException;
import com.medicalcenter.exception.RecordLockedException;
import com.medicalcenter.exception.UnauthorizedActionException;
import com.medicalcenter.model.Patient;
import com.medicalcenter.repository.PatientRepository;
import com.medicalcenter.util.IdGenerator;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PatientServiceTest {

    private static final LocalDate DOB = LocalDate.of(1985, 5, 15);

    @Mock
    PatientRepository patientRepository;
    @Mock
    LockService lockService;

    PatientService patientService;

    @BeforeEach
    void setUp() {
        Clock clock = Clock.fixed(Instant.parse("2026-11-17T09:00:00Z"), ZoneOffset.UTC);
        patientService = new PatientService(patientRepository, lockService, new IdGenerator(), clock);
    }

    private Patient register(String first, String last, String email) {
        return patientService.register(TestData.RECEPTION, first, last, DOB, "+34 600 000 000", email,
                "Madrid, Spain", "Jane Smith", "");
    }

    @Test
    void register_assignsSequentialPatientIds() {
        when(patientRepository.findAll()).thenReturn(List.of());
        when(patientRepository.save(any())).thenAnswer(call -> call.getArgument(0));

        Patient first = register("John", "Smith", "john@example.com");
        Patient second = register("Mary", "Jones", "mary@example.com");

        assertEquals("PAT-0001", first.getId());
        assertEquals("PAT-0002", second.getId());
        assertEquals(LocalDate.of(2026, 11, 17), first.getRegistrationDate());
    }

    @Test
    void register_blankFirstName_throwsInvalidInput() {
        assertThrows(InvalidInputException.class, () -> register("  ", "Smith", "john@example.com"));
        verify(patientRepository, never()).save(any());
    }

    @Test
    void register_badEmail_throwsInvalidInput() {
        assertThrows(InvalidInputException.class, () -> register("John", "Smith", "john-at-example"));
    }

    @Test
    void register_dateOfBirthInTheFuture_throwsInvalidInput() {
        assertThrows(InvalidInputException.class, () -> patientService.register(TestData.RECEPTION, "Baby", "Future",
                LocalDate.of(2030, 1, 1), "+34 600 000 000", "b@example.com", "", "", ""));
    }

    @Test
    void register_samePersonTwice_throwsInvalidInput() {
        when(patientRepository.findAll()).thenReturn(List.of(TestData.john()));

        assertThrows(InvalidInputException.class, () -> register("john", "SMITH", "other@example.com"));
    }

    @Test
    void register_byDentist_isRejected() {
        assertThrows(UnauthorizedActionException.class, () -> patientService.register(TestData.BROWN,
                "John", "Smith", DOB, "+34 600 000 000", "john@example.com", "", "", ""));
    }

    @Test
    void findById_unknownId_throwsPatientNotFound() {
        when(patientRepository.findById("PAT-9999")).thenReturn(Optional.empty());

        assertThrows(PatientNotFoundException.class, () -> patientService.findById("PAT-9999"));
    }

    @Test
    void search_matchesNameIgnoringCase() {
        when(patientRepository.findAll()).thenReturn(List.of(TestData.john()));

        assertEquals(1, patientService.search("smi").size());
        assertEquals(0, patientService.search("jones").size());
    }

    @Test
    void updateDetails_whileAnotherUserHoldsTheLock_throwsRecordLocked() {
        Patient john = TestData.john();
        when(patientRepository.findById("PAT-0001")).thenReturn(Optional.of(john));
        doThrow(new RecordLockedException("locked")).when(lockService).assertCanEdit("PAT-0001", TestData.RECEPTION);

        assertThrows(RecordLockedException.class, () -> patientService.updateDetails(TestData.RECEPTION, "PAT-0001",
                "+34 611 111 111", "new@example.com", "", "", ""));
        assertEquals("john@example.com", john.getEmail());
    }

    @Test
    void openForEditing_takesTheLock() {
        when(patientRepository.findById("PAT-0001")).thenReturn(Optional.of(TestData.john()));

        patientService.openForEditing(TestData.BROWN, "PAT-0001");

        verify(lockService).acquire("PAT-0001", TestData.BROWN);
    }
}
