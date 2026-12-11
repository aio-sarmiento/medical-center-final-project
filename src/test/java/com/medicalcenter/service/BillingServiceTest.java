package com.medicalcenter.service;

import com.medicalcenter.exception.InvalidInputException;
import com.medicalcenter.exception.PatientNotFoundException;
import com.medicalcenter.exception.RecordLockedException;
import com.medicalcenter.exception.UnauthorizedActionException;
import com.medicalcenter.model.FinancialSummary;
import com.medicalcenter.model.MedicalCase;
import com.medicalcenter.model.Patient;
import com.medicalcenter.model.PatientPayment;
import com.medicalcenter.repository.CaseRepository;
import com.medicalcenter.repository.PatientRepository;
import com.medicalcenter.repository.PaymentRepository;
import com.medicalcenter.util.IdGenerator;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class BillingServiceTest {

    @Mock
    PatientRepository patientRepository;
    @Mock
    CaseRepository caseRepository;
    @Mock
    PaymentRepository paymentRepository;
    @Mock
    LockService lockService;
    @Mock
    AuditService auditService;

    BillingService billingService;
    Patient john;

    @BeforeEach
    void setUp() {
        Clock clock = Clock.fixed(Instant.parse("2026-11-25T10:00:00Z"), ZoneOffset.UTC);
        billingService = new BillingService(patientRepository, caseRepository, paymentRepository,
                lockService, auditService, new IdGenerator(), clock);
        john = TestData.john(); // budget €500
    }

    /** John with DEN-001 (estimate 200, actual 180), POD-001 (estimate 140, actual 120) and €250 paid. */
    private void givenAppendixEScenario() {
        MedicalCase den = TestData.completedApprovedCase("DEN-001", new BigDecimal("180"));
        MedicalCase pod = TestData.openCase("POD-001");
        pod.setActualCost(new BigDecimal("120"));
        when(patientRepository.findById("PAT-0001")).thenReturn(Optional.of(john));
        when(caseRepository.findByPatientId("PAT-0001")).thenReturn(List.of(den, pod));
        when(paymentRepository.findByPatientId("PAT-0001")).thenReturn(List.of(
                new PatientPayment("PAY-0001", "PAT-0001", new BigDecimal("250"), LocalDate.of(2026, 11, 24), "finance")));
    }

    @Test
    void summary_matchesAppendixE() {
        givenAppendixEScenario();

        FinancialSummary s = billingService.summary("PAT-0001");

        assertEquals(new BigDecimal("500.00"), s.budget());
        assertEquals(new BigDecimal("340.00"), s.totalEstimated());
        assertEquals(new BigDecimal("300.00"), s.totalActual());
        assertEquals(new BigDecimal("200.00"), s.remainingBudget());
        assertEquals(new BigDecimal("250.00"), s.totalPaid());
        assertEquals(new BigDecimal("50.00"), s.outstanding());
        assertFalse(s.isOverBudget());
    }

    @Test
    void summary_flagsOverBudget_whenActualCostsExceedBudget() {
        john.setBudget(new BigDecimal("250"));
        givenAppendixEScenario();

        FinancialSummary s = billingService.summary("PAT-0001");

        assertEquals(new BigDecimal("-50.00"), s.remainingBudget());
        assertTrue(s.isOverBudget());
    }

    @Test
    void summary_unknownPatient_throwsPatientNotFound() {
        when(patientRepository.findById("PAT-9999")).thenReturn(Optional.empty());

        assertThrows(PatientNotFoundException.class, () -> billingService.summary("PAT-9999"));
    }

    @Test
    void recordPayment_savesPaymentAndAuditsIt() {
        givenAppendixEScenario();

        PatientPayment payment = billingService.recordPayment(TestData.FINANCE, "PAT-0001", new BigDecimal("50"));

        assertEquals(new BigDecimal("50.00"), payment.amount());
        assertEquals("PAY-0001", payment.id());
        verify(paymentRepository).save(payment);
        verify(auditService).record(eq(TestData.FINANCE), eq("RECORD_PAYMENT"), eq("PAT-0001"), any(), any());
    }

    @Test
    void recordPayment_rejectsAmountAboveOutstandingBalance() {
        givenAppendixEScenario(); // €50 outstanding

        assertThrows(InvalidInputException.class,
                () -> billingService.recordPayment(TestData.FINANCE, "PAT-0001", new BigDecimal("50.01")));
        verify(paymentRepository, never()).save(any());
    }

    @Test
    void recordPayment_rejectsZeroOrNegativeAmount() {
        assertThrows(InvalidInputException.class,
                () -> billingService.recordPayment(TestData.FINANCE, "PAT-0001", new BigDecimal("-10")));
    }

    @Test
    void recordPayment_byDentist_isRejected() {
        assertThrows(UnauthorizedActionException.class,
                () -> billingService.recordPayment(TestData.BROWN, "PAT-0001", new BigDecimal("10")));
    }

    @Test
    void setBudget_updatesBudgetAndAuditsOldAndNewValue() {
        when(patientRepository.findById("PAT-0001")).thenReturn(Optional.of(john));

        billingService.setBudget(TestData.FINANCE, "PAT-0001", new BigDecimal("600"));

        assertEquals(new BigDecimal("600"), john.getBudget());
        verify(auditService).record(TestData.FINANCE, "SET_BUDGET", "PAT-0001", "€500.00", "€600.00");
    }

    @Test
    void setBudget_whileAnotherUserEditsTheRecord_throwsRecordLocked() {
        when(patientRepository.findById("PAT-0001")).thenReturn(Optional.of(john));
        doThrow(new RecordLockedException("locked by Dr. Brown"))
                .when(lockService).assertCanEdit("PAT-0001", TestData.FINANCE);

        assertThrows(RecordLockedException.class,
                () -> billingService.setBudget(TestData.FINANCE, "PAT-0001", new BigDecimal("600")));
        assertEquals(new BigDecimal("500"), john.getBudget());
        verify(auditService, never()).record(any(), anyString(), anyString(), any(), any());
    }
}
