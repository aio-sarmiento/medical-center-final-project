package com.medicalcenter.service;

import com.medicalcenter.exception.BudgetExceededException;
import com.medicalcenter.exception.CaseNotEligibleException;
import com.medicalcenter.exception.InvalidInputException;
import com.medicalcenter.exception.NotFoundException;
import com.medicalcenter.exception.PatientNotFoundException;
import com.medicalcenter.exception.UnauthorizedActionException;
import com.medicalcenter.model.CaseStatus;
import com.medicalcenter.model.ClinicalRecord;
import com.medicalcenter.model.MedicalCase;
import com.medicalcenter.model.Patient;
import com.medicalcenter.model.Specialty;
import com.medicalcenter.model.User;
import com.medicalcenter.model.UserRole;
import com.medicalcenter.repository.CaseRepository;
import com.medicalcenter.repository.PatientRepository;
import com.medicalcenter.util.IdGenerator;
import com.medicalcenter.util.Money;
import com.medicalcenter.util.Validation;

import java.math.BigDecimal;
import java.util.List;

/**
 * The life of a case: a specialist opens it, finance approves a budget, the specialist records the
 * actual cost and completes it, finance approves it for payment. Every money change is audited.
 */
public class CaseService {

    private final CaseRepository caseRepository;
    private final PatientRepository patientRepository;
    private final LockService lockService;
    private final AuditService auditService;
    private final IdGenerator ids;

    public CaseService(CaseRepository caseRepository, PatientRepository patientRepository,
                       LockService lockService, AuditService auditService, IdGenerator ids) {
        this.caseRepository = caseRepository;
        this.patientRepository = patientRepository;
        this.lockService = lockService;
        this.auditService = auditService;
        this.ids = ids;
    }

    /** A specialist opens a case in their own specialty. The record type decides the specialty (DEN / POD). */
    public MedicalCase openCase(User user, String patientId, ClinicalRecord record, BigDecimal estimatedCost) {
        Access.requireRole(user, "open clinical cases", UserRole.DENTIST, UserRole.PODIATRIST);
        Validation.requireNonNull(record, "Clinical record");
        if (user.getRole().specialty().orElse(null) != record.specialty()) {
            throw new UnauthorizedActionException("A " + user.getRole().name().toLowerCase()
                    + " cannot open a " + record.specialty().getDisplayName() + " case.");
        }
        Validation.requireNonNegative(estimatedCost, "Estimated cost");
        Patient patient = patientRepository.findById(patientId == null ? "" : patientId.trim().toUpperCase())
                .orElseThrow(() -> new PatientNotFoundException(patientId));
        lockService.assertCanEdit(patient.getId(), user);
        MedicalCase medicalCase = new MedicalCase(ids.next(record.specialty().getCasePrefix(), 3),
                patient.getId(), user.getUsername(), record, estimatedCost);
        caseRepository.save(medicalCase);
        auditService.record(user, "OPEN_CASE", medicalCase.getId(), "-", "estimate " + Money.format(estimatedCost));
        return medicalCase;
    }

    /** Finance approves how much may be spent on a case. All approved budgets together must fit the patient's budget. */
    public MedicalCase approveBudget(User user, String caseId, BigDecimal amount) {
        Access.requireRole(user, "approve case budgets", UserRole.FINANCE, UserRole.ADMIN);
        MedicalCase medicalCase = findById(caseId);
        requireOpen(medicalCase);
        Validation.requireNonNegative(amount, "Approved budget");
        Patient patient = patientRepository.findById(medicalCase.getPatientId())
                .orElseThrow(() -> new PatientNotFoundException(medicalCase.getPatientId()));
        lockService.assertCanEdit(patient.getId(), user);
        BigDecimal otherApproved = caseRepository.findByPatientId(patient.getId()).stream()
                .filter(c -> !c.getId().equals(medicalCase.getId()))
                .map(MedicalCase::getApprovedBudget)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal newTotal = otherApproved.add(amount);
        if (newTotal.compareTo(patient.getBudget()) > 0) {
            throw new BudgetExceededException("Approving " + Money.format(amount) + " for " + medicalCase.getId()
                    + " would bring approved budgets to " + Money.format(newTotal) + ", above "
                    + patient.getFullName() + "'s budget of " + Money.format(patient.getBudget()) + ".");
        }
        BigDecimal old = medicalCase.getApprovedBudget();
        medicalCase.setApprovedBudget(amount);
        caseRepository.save(medicalCase);
        auditService.record(user, "APPROVE_BUDGET", medicalCase.getId(), Money.format(old), Money.format(amount));
        return medicalCase;
    }

    /** The responsible specialist records what the treatment really cost. It may not go over the approved budget. */
    public MedicalCase recordActualCost(User user, String caseId, BigDecimal amount) {
        MedicalCase medicalCase = findById(caseId);
        requireResponsibleSpecialist(user, medicalCase);
        requireOpen(medicalCase);
        Validation.requireNonNegative(amount, "Actual cost");
        lockService.assertCanEdit(medicalCase.getPatientId(), user);
        if (amount.compareTo(medicalCase.getApprovedBudget()) > 0) {
            throw new BudgetExceededException("Actual cost " + Money.format(amount) + " exceeds the approved budget of "
                    + Money.format(medicalCase.getApprovedBudget()) + " for " + medicalCase.getId()
                    + ". Ask finance to review the budget first.");
        }
        BigDecimal old = medicalCase.getActualCost();
        medicalCase.setActualCost(amount);
        caseRepository.save(medicalCase);
        auditService.record(user, "SET_ACTUAL_COST", medicalCase.getId(), Money.format(old), Money.format(amount));
        return medicalCase;
    }

    public MedicalCase completeCase(User user, String caseId) {
        MedicalCase medicalCase = findById(caseId);
        requireResponsibleSpecialist(user, medicalCase);
        requireOpen(medicalCase);
        if (medicalCase.getActualCost().signum() == 0) {
            throw new InvalidInputException("Record the actual cost of " + medicalCase.getId() + " before completing it.");
        }
        lockService.assertCanEdit(medicalCase.getPatientId(), user);
        medicalCase.setStatus(CaseStatus.COMPLETED);
        caseRepository.save(medicalCase);
        auditService.record(user, "COMPLETE_CASE", medicalCase.getId(), CaseStatus.OPEN, CaseStatus.COMPLETED);
        return medicalCase;
    }

    /** Finance signs off a completed case. Only then can the specialist be paid for it. */
    public MedicalCase approveCase(User user, String caseId) {
        Access.requireRole(user, "approve cases for payment", UserRole.FINANCE, UserRole.ADMIN);
        MedicalCase medicalCase = findById(caseId);
        if (medicalCase.getStatus() != CaseStatus.COMPLETED) {
            throw new CaseNotEligibleException(medicalCase.getId() + " is still " + medicalCase.getStatus()
                    + "; only completed cases can be approved for payment.");
        }
        if (medicalCase.isApproved()) {
            throw new InvalidInputException(medicalCase.getId() + " is already approved.");
        }
        lockService.assertCanEdit(medicalCase.getPatientId(), user);
        medicalCase.setApproved(true);
        caseRepository.save(medicalCase);
        auditService.record(user, "APPROVE_CASE", medicalCase.getId(), "not approved", "approved");
        return medicalCase;
    }

    public MedicalCase findById(String caseId) {
        return caseRepository.findById(caseId == null ? "" : caseId.trim().toUpperCase())
                .orElseThrow(() -> new NotFoundException("Case", caseId));
    }

    public List<MedicalCase> findByPatient(String patientId) {
        return caseRepository.findByPatientId(patientId);
    }

    public List<MedicalCase> findBySpecialist(String username) {
        return caseRepository.findBySpecialist(username);
    }

    public long countOpen() {
        return caseRepository.findAll().stream().filter(c -> c.getStatus() == CaseStatus.OPEN).count();
    }

    /** A specialist may only edit cases of their own specialty that are assigned to them. */
    private static void requireResponsibleSpecialist(User user, MedicalCase medicalCase) {
        Specialty own = user.getRole().specialty().orElse(null);
        if (own != medicalCase.getSpecialty()) {
            throw new UnauthorizedActionException(user.getFullName() + " (" + user.getRole() + ") cannot edit "
                    + medicalCase.getSpecialty().getDisplayName() + " case " + medicalCase.getId() + ".");
        }
        if (!medicalCase.getSpecialistUsername().equals(user.getUsername())) {
            throw new UnauthorizedActionException("Only the responsible specialist can edit case " + medicalCase.getId() + ".");
        }
    }

    private static void requireOpen(MedicalCase medicalCase) {
        if (medicalCase.getStatus() != CaseStatus.OPEN) {
            throw new InvalidInputException(medicalCase.getId() + " is already " + medicalCase.getStatus()
                    + " and can no longer be changed.");
        }
    }
}
