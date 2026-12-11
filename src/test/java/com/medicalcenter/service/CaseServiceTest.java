package com.medicalcenter.service;

import com.medicalcenter.exception.BudgetExceededException;
import com.medicalcenter.exception.CaseNotEligibleException;
import com.medicalcenter.exception.InvalidInputException;
import com.medicalcenter.exception.UnauthorizedActionException;
import com.medicalcenter.model.CaseStatus;
import com.medicalcenter.model.MedicalCase;
import com.medicalcenter.model.Specialty;
import com.medicalcenter.repository.CaseRepository;
import com.medicalcenter.repository.PatientRepository;
import com.medicalcenter.util.IdGenerator;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CaseServiceTest {

    @Mock
    CaseRepository caseRepository;
    @Mock
    PatientRepository patientRepository;
    @Mock
    LockService lockService;
    @Mock
    AuditService auditService;

    CaseService caseService;

    @BeforeEach
    void setUp() {
        caseService = new CaseService(caseRepository, patientRepository, lockService, auditService, new IdGenerator());
    }

    @Test
    void openCase_dentistOpensDentalCase_withDenIdAndAssignedToThem() {
        when(patientRepository.findById("PAT-0001")).thenReturn(Optional.of(TestData.john()));

        MedicalCase c = caseService.openCase(TestData.BROWN, "PAT-0001", TestData.dentalRecord(), new BigDecimal("200"));

        assertEquals("DEN-001", c.getId());
        assertEquals(Specialty.DENTISTRY, c.getSpecialty());
        assertEquals("drbrown", c.getSpecialistUsername());
        verify(lockService).assertCanEdit("PAT-0001", TestData.BROWN);
        verify(caseRepository).save(c);
    }

    @Test
    void openCase_podiatristCannotOpenDentalCase() {
        assertThrows(UnauthorizedActionException.class,
                () -> caseService.openCase(TestData.WILSON, "PAT-0001", TestData.dentalRecord(), new BigDecimal("200")));
        verify(caseRepository, never()).save(any());
    }

    @Test
    void recordActualCost_podiatristCannotEditDentalCase() {
        MedicalCase den = TestData.openDentalCase("DEN-001");
        den.setApprovedBudget(new BigDecimal("200"));
        when(caseRepository.findById("DEN-001")).thenReturn(Optional.of(den));

        assertThrows(UnauthorizedActionException.class,
                () -> caseService.recordActualCost(TestData.WILSON, "DEN-001", new BigDecimal("50")));
        assertEquals(BigDecimal.ZERO, den.getActualCost());
    }

    @Test
    void recordActualCost_withinApprovedBudget_updatesCostAndAudits() {
        MedicalCase den = TestData.openDentalCase("DEN-001");
        den.setApprovedBudget(new BigDecimal("200"));
        when(caseRepository.findById("DEN-001")).thenReturn(Optional.of(den));

        caseService.recordActualCost(TestData.BROWN, "DEN-001", new BigDecimal("180"));

        assertEquals(new BigDecimal("180"), den.getActualCost());
        verify(auditService).record(TestData.BROWN, "SET_ACTUAL_COST", "DEN-001", "€0.00", "€180.00");
    }

    @Test
    void recordActualCost_aboveApprovedBudget_throwsBudgetExceeded() {
        MedicalCase den = TestData.openDentalCase("DEN-001");
        den.setApprovedBudget(new BigDecimal("200"));
        when(caseRepository.findById("DEN-001")).thenReturn(Optional.of(den));

        assertThrows(BudgetExceededException.class,
                () -> caseService.recordActualCost(TestData.BROWN, "DEN-001", new BigDecimal("200.01")));
        assertEquals(BigDecimal.ZERO, den.getActualCost());
    }

    @Test
    void approveBudget_withinPatientBudget_isSavedAndAudited() {
        MedicalCase den = TestData.openDentalCase("DEN-001");
        MedicalCase pod = TestData.openCase("POD-001");
        pod.setApprovedBudget(new BigDecimal("140"));
        when(caseRepository.findById("DEN-001")).thenReturn(Optional.of(den));
        when(patientRepository.findById("PAT-0001")).thenReturn(Optional.of(TestData.john())); // budget 500
        when(caseRepository.findByPatientId("PAT-0001")).thenReturn(List.of(den, pod));

        caseService.approveBudget(TestData.FINANCE, "DEN-001", new BigDecimal("200")); // 140 + 200 = 340 <= 500

        assertEquals(new BigDecimal("200"), den.getApprovedBudget());
        verify(auditService).record(TestData.FINANCE, "APPROVE_BUDGET", "DEN-001", "€0.00", "€200.00");
    }

    @Test
    void approveBudget_exceedingPatientBudget_throwsBudgetExceeded() {
        MedicalCase den = TestData.openDentalCase("DEN-001");
        MedicalCase pod = TestData.openCase("POD-001");
        pod.setApprovedBudget(new BigDecimal("400"));
        when(caseRepository.findById("DEN-001")).thenReturn(Optional.of(den));
        when(patientRepository.findById("PAT-0001")).thenReturn(Optional.of(TestData.john()));
        when(caseRepository.findByPatientId("PAT-0001")).thenReturn(List.of(den, pod));

        // 400 already approved + 200 = 600 > 500 budget
        assertThrows(BudgetExceededException.class,
                () -> caseService.approveBudget(TestData.FINANCE, "DEN-001", new BigDecimal("200")));
    }

    @Test
    void completeCase_withoutActualCost_throwsInvalidInput() {
        when(caseRepository.findById("DEN-001")).thenReturn(Optional.of(TestData.openDentalCase("DEN-001")));

        assertThrows(InvalidInputException.class, () -> caseService.completeCase(TestData.BROWN, "DEN-001"));
    }

    @Test
    void completeCase_withActualCost_setsCompleted() {
        MedicalCase den = TestData.openDentalCase("DEN-001");
        den.setApprovedBudget(new BigDecimal("200"));
        den.setActualCost(new BigDecimal("180"));
        when(caseRepository.findById("DEN-001")).thenReturn(Optional.of(den));

        caseService.completeCase(TestData.BROWN, "DEN-001");

        assertEquals(CaseStatus.COMPLETED, den.getStatus());
    }

    @Test
    void approveCase_notCompleted_throwsCaseNotEligible() {
        when(caseRepository.findById("POD-001")).thenReturn(Optional.of(TestData.openCase("POD-001")));

        assertThrows(CaseNotEligibleException.class, () -> caseService.approveCase(TestData.FINANCE, "POD-001"));
    }

    @Test
    void approveCase_completed_becomesEligibleForPayment() {
        MedicalCase den = TestData.completedCase("DEN-001", new BigDecimal("180"));
        when(caseRepository.findById("DEN-001")).thenReturn(Optional.of(den));
        assertFalse(den.isEligibleForPayment());

        caseService.approveCase(TestData.FINANCE, "DEN-001");

        assertTrue(den.isEligibleForPayment());
    }

    @Test
    void approveCase_byReceptionist_isRejected() {
        assertThrows(UnauthorizedActionException.class, () -> caseService.approveCase(TestData.RECEPTION, "DEN-001"));
    }
}
