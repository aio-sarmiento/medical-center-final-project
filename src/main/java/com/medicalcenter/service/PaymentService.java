package com.medicalcenter.service;

import com.medicalcenter.exception.CaseNotEligibleException;
import com.medicalcenter.exception.NotFoundException;
import com.medicalcenter.model.MedicalCase;
import com.medicalcenter.model.PaymentLine;
import com.medicalcenter.model.User;
import com.medicalcenter.model.UserRole;
import com.medicalcenter.repository.CaseRepository;
import com.medicalcenter.repository.UserRepository;
import com.medicalcenter.util.Money;
import com.medicalcenter.util.Validation;

import java.math.BigDecimal;
import java.util.List;

/**
 * Specialist payments (Appendix F). The rule is pluggable (Strategy pattern) and only completed
 * AND approved cases are ever paid.
 */
public class PaymentService {

    private final CaseRepository caseRepository;
    private final UserRepository userRepository;
    private final AuditService auditService;
    private PaymentRule currentRule = new PercentageRule(60);

    public PaymentService(CaseRepository caseRepository, UserRepository userRepository, AuditService auditService) {
        this.caseRepository = caseRepository;
        this.userRepository = userRepository;
        this.auditService = auditService;
    }

    public BigDecimal calculatePayment(String caseId, PaymentRule rule) {
        MedicalCase medicalCase = caseRepository.findById(caseId)
                .orElseThrow(() -> new NotFoundException("Case", caseId));
        if (!medicalCase.isEligibleForPayment()) {
            throw new CaseNotEligibleException(medicalCase.getId() + " is " + medicalCase.getStatus()
                    + (medicalCase.isApproved() ? "" : " and not approved")
                    + "; only completed and approved cases are paid.");
        }
        return rule.apply(medicalCase.getActualCost());
    }

    public BigDecimal calculatePayment(String caseId) {
        return calculatePayment(caseId, currentRule);
    }

    /** One line per eligible case with the current rule; non-eligible cases are left out. */
    public List<PaymentLine> paymentReport() {
        return caseRepository.findAll().stream()
                .filter(MedicalCase::isEligibleForPayment)
                .map(c -> new PaymentLine(c.getId(), specialistName(c.getSpecialistUsername()),
                        Money.cents(c.getActualCost()), currentRule.describe(), currentRule.apply(c.getActualCost())))
                .toList();
    }

    /** Only finance or an administrator may change how specialists are paid. The change is audited. */
    public void setRule(User user, PaymentRule rule) {
        Access.requireRole(user, "configure payment rules", UserRole.FINANCE, UserRole.ADMIN);
        Validation.requireNonNull(rule, "Payment rule");
        auditService.record(user, "SET_PAYMENT_RULE", "payment-rule", currentRule.describe(), rule.describe());
        currentRule = rule;
    }

    public PaymentRule getCurrentRule() {
        return currentRule;
    }

    private String specialistName(String username) {
        return userRepository.findById(username).map(User::getFullName).orElse(username);
    }
}
