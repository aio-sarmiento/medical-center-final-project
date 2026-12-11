package com.medicalcenter.service;

import com.medicalcenter.exception.CaseNotEligibleException;
import com.medicalcenter.exception.InvalidPaymentRuleException;
import com.medicalcenter.exception.NotFoundException;
import com.medicalcenter.exception.UnauthorizedActionException;
import com.medicalcenter.model.MedicalCase;
import com.medicalcenter.model.PaymentLine;
import com.medicalcenter.repository.CaseRepository;
import com.medicalcenter.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PaymentServiceTest {

    @Mock
    CaseRepository caseRepository;
    @Mock
    UserRepository userRepository;
    @Mock
    AuditService auditService;
    @InjectMocks
    PaymentService paymentService;

    @Test
    void calculatePayment_appliesPercentageToActualCost() {
        // Arrange
        MedicalCase dental = TestData.completedApprovedCase("DEN-001", new BigDecimal("180"));
        when(caseRepository.findById("DEN-001")).thenReturn(Optional.of(dental));

        // Act
        BigDecimal payment = paymentService.calculatePayment("DEN-001", new PercentageRule(60));

        // Assert: Appendix F, 60% of €180 = €108
        assertEquals(new BigDecimal("108.00"), payment);
    }

    @Test
    void calculatePayment_appliesFixedFeeWhateverTheCost() {
        MedicalCase dental = TestData.completedApprovedCase("DEN-001", new BigDecimal("180"));
        when(caseRepository.findById("DEN-001")).thenReturn(Optional.of(dental));

        BigDecimal payment = paymentService.calculatePayment("DEN-001", new FixedFeeRule(new BigDecimal("50")));

        assertEquals(new BigDecimal("50.00"), payment);
    }

    @Test
    void calculatePayment_rejectsCaseThatIsNotCompleted() {
        MedicalCase open = TestData.openCase("POD-001");
        when(caseRepository.findById("POD-001")).thenReturn(Optional.of(open));

        assertThrows(CaseNotEligibleException.class,
                () -> paymentService.calculatePayment("POD-001", new PercentageRule(60)));
    }

    @Test
    void calculatePayment_excludesCasesNotApproved() {
        MedicalCase completedOnly = TestData.completedCase("DEN-002", new BigDecimal("180"));
        when(caseRepository.findById("DEN-002")).thenReturn(Optional.of(completedOnly));

        assertThrows(CaseNotEligibleException.class,
                () -> paymentService.calculatePayment("DEN-002", new PercentageRule(60)));
    }

    @Test
    void calculatePayment_unknownCase_throwsNotFound() {
        when(caseRepository.findById("DEN-999")).thenReturn(Optional.empty());

        assertThrows(NotFoundException.class, () -> paymentService.calculatePayment("DEN-999"));
    }

    @Test
    void paymentReport_listsOnlyEligibleCases_andMatchesAppendixF() {
        MedicalCase den = TestData.completedApprovedCase("DEN-001", new BigDecimal("180"));
        MedicalCase pod = TestData.completedApprovedCase("POD-001", new BigDecimal("120"));
        MedicalCase open = TestData.openDentalCase("DEN-002");
        when(caseRepository.findAll()).thenReturn(List.of(den, pod, open));
        when(userRepository.findById(anyString())).thenReturn(Optional.empty());

        List<PaymentLine> lines = paymentService.paymentReport();

        assertEquals(2, lines.size());
        assertEquals(new BigDecimal("108.00"), lines.get(0).payment());
        assertEquals(new BigDecimal("72.00"), lines.get(1).payment());
    }

    @Test
    void setRule_byFinance_changesRuleAndIsAudited() {
        paymentService.setRule(TestData.FINANCE, new PercentageRule(50));

        assertEquals("50% of actual cost", paymentService.getCurrentRule().describe());
        verify(auditService).record(eq(TestData.FINANCE), eq("SET_PAYMENT_RULE"), anyString(),
                eq("60% of actual cost"), eq("50% of actual cost"));
    }

    @Test
    void setRule_byDentist_isRejectedAndNothingChanges() {
        assertThrows(UnauthorizedActionException.class,
                () -> paymentService.setRule(TestData.BROWN, new PercentageRule(90)));

        assertEquals("60% of actual cost", paymentService.getCurrentRule().describe());
        verify(auditService, never()).record(any(), anyString(), anyString(), any(), any());
    }

    @Test
    void percentageRule_rejectsNegativeRate() {
        assertThrows(InvalidPaymentRuleException.class, () -> new PercentageRule(-5));
    }

    @Test
    void percentageRule_rejectsRateAbove100() {
        assertThrows(InvalidPaymentRuleException.class, () -> new PercentageRule(101));
    }

    @Test
    void percentageRule_roundsToTheNearestCent() {
        // 33.33% of €10 = €3.333, rounded to €3.33
        assertEquals(new BigDecimal("3.33"), new PercentageRule(new BigDecimal("33.33")).apply(new BigDecimal("10")));
    }

    @Test
    void fixedFeeRule_rejectsNegativeFee() {
        assertThrows(InvalidPaymentRuleException.class, () -> new FixedFeeRule(new BigDecimal("-1")));
    }
}
