package com.medicalcenter.service;

import com.medicalcenter.exception.InvalidInputException;
import com.medicalcenter.exception.PatientNotFoundException;
import com.medicalcenter.model.FinancialSummary;
import com.medicalcenter.model.MedicalCase;
import com.medicalcenter.model.Patient;
import com.medicalcenter.model.PatientPayment;
import com.medicalcenter.model.User;
import com.medicalcenter.model.UserRole;
import com.medicalcenter.repository.CaseRepository;
import com.medicalcenter.repository.PatientRepository;
import com.medicalcenter.repository.PaymentRepository;
import com.medicalcenter.util.IdGenerator;
import com.medicalcenter.util.Money;
import com.medicalcenter.util.Validation;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.function.Function;

/**
 * Patient budget, charges and payments (Appendix E). Budget, actual cost (what we charge) and
 * payments (what the patient paid) are separate numbers, combined only in the summary.
 */
public class BillingService {

    private final PatientRepository patientRepository;
    private final CaseRepository caseRepository;
    private final PaymentRepository paymentRepository;
    private final LockService lockService;
    private final AuditService auditService;
    private final IdGenerator ids;
    private final Clock clock;

    public BillingService(PatientRepository patientRepository, CaseRepository caseRepository,
                          PaymentRepository paymentRepository, LockService lockService,
                          AuditService auditService, IdGenerator ids, Clock clock) {
        this.patientRepository = patientRepository;
        this.caseRepository = caseRepository;
        this.paymentRepository = paymentRepository;
        this.lockService = lockService;
        this.auditService = auditService;
        this.ids = ids;
        this.clock = clock;
    }

    /** remaining budget = budget - actual costs; outstanding balance = actual costs - payments. */
    public FinancialSummary summary(String patientId) {
        Patient patient = findPatient(patientId);
        List<MedicalCase> cases = caseRepository.findByPatientId(patient.getId());
        BigDecimal estimated = sum(cases, MedicalCase::getEstimatedCost);
        BigDecimal actual = sum(cases, MedicalCase::getActualCost);
        BigDecimal paid = sum(paymentRepository.findByPatientId(patient.getId()), PatientPayment::amount);
        return new FinancialSummary(patient.getId(), Money.cents(patient.getBudget()), Money.cents(estimated),
                Money.cents(actual), Money.cents(patient.getBudget().subtract(actual)),
                Money.cents(paid), Money.cents(actual.subtract(paid)));
    }

    public Patient setBudget(User user, String patientId, BigDecimal amount) {
        Access.requireRole(user, "set patient budgets", UserRole.FINANCE, UserRole.ADMIN);
        Patient patient = findPatient(patientId);
        Validation.requireNonNegative(amount, "Budget");
        lockService.assertCanEdit(patient.getId(), user);
        BigDecimal old = patient.getBudget();
        patient.setBudget(amount);
        patientRepository.save(patient);
        auditService.record(user, "SET_BUDGET", patient.getId(), Money.format(old), Money.format(amount));
        return patient;
    }

    /** A payment must be positive and cannot be more than what the patient still owes. */
    public PatientPayment recordPayment(User user, String patientId, BigDecimal amount) {
        Access.requireRole(user, "record payments", UserRole.FINANCE, UserRole.ADMIN);
        Validation.requirePositive(amount, "Payment amount");
        FinancialSummary before = summary(patientId);
        if (amount.compareTo(before.outstanding()) > 0) {
            throw new InvalidInputException("Payment of " + Money.format(amount) + " is more than the outstanding balance of "
                    + Money.format(before.outstanding()) + ".");
        }
        PatientPayment payment = new PatientPayment(ids.next("PAY", 4), before.patientId(), Money.cents(amount),
                LocalDate.now(clock), user.getUsername());
        paymentRepository.save(payment);
        auditService.record(user, "RECORD_PAYMENT", before.patientId(),
                "outstanding " + Money.format(before.outstanding()),
                "paid " + Money.format(amount) + ", outstanding " + Money.format(before.outstanding().subtract(amount)));
        return payment;
    }

    public List<PatientPayment> paymentsFor(String patientId) {
        return paymentRepository.findByPatientId(findPatient(patientId).getId());
    }

    /** Patients whose actual costs, or estimates, are above their budget. */
    public List<FinancialSummary> budgetAlerts() {
        return patientRepository.findAll().stream()
                .map(p -> summary(p.getId()))
                .filter(s -> s.isOverBudget() || s.isEstimateOverBudget())
                .toList();
    }

    public BigDecimal totalOutstanding() {
        return sum(patientRepository.findAll().stream().map(p -> summary(p.getId())).toList(),
                FinancialSummary::outstanding);
    }

    private Patient findPatient(String patientId) {
        return patientRepository.findById(patientId == null ? "" : patientId.trim().toUpperCase())
                .orElseThrow(() -> new PatientNotFoundException(patientId));
    }

    private static <T> BigDecimal sum(List<T> items, Function<T, BigDecimal> amount) {
        return items.stream().map(amount).reduce(BigDecimal.ZERO, BigDecimal::add);
    }
}
