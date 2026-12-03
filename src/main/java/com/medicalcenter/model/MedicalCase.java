package com.medicalcenter.model;

import com.medicalcenter.util.Validation;

import java.math.BigDecimal;

/**
 * One treatment case: one patient, one specialty, one responsible specialist.
 * Estimate, approved budget and actual cost are kept as three separate amounts.
 */
public class MedicalCase {

    private final String id;
    private final String patientId;
    private final String specialistUsername;
    private final ClinicalRecord record;
    private final BigDecimal estimatedCost;
    private BigDecimal approvedBudget = BigDecimal.ZERO;
    private BigDecimal actualCost = BigDecimal.ZERO;
    private CaseStatus status = CaseStatus.OPEN;
    private boolean approved;

    public MedicalCase(String id, String patientId, String specialistUsername,
                       ClinicalRecord record, BigDecimal estimatedCost) {
        this.id = Validation.requireText(id, "Case ID");
        this.patientId = Validation.requireText(patientId, "Patient ID");
        this.specialistUsername = Validation.requireText(specialistUsername, "Specialist");
        this.record = Validation.requireNonNull(record, "Clinical record");
        this.estimatedCost = Validation.requireNonNegative(estimatedCost, "Estimated cost");
    }

    /** The specialty comes from the record type, so a case can never disagree with its own form. */
    public Specialty getSpecialty() {
        return record.specialty();
    }

    /** Specialist payment rule: only completed AND approved cases are paid. */
    public boolean isEligibleForPayment() {
        return status == CaseStatus.COMPLETED && approved;
    }

    public String getId() {
        return id;
    }

    public String getPatientId() {
        return patientId;
    }

    public String getSpecialistUsername() {
        return specialistUsername;
    }

    public ClinicalRecord getRecord() {
        return record;
    }

    public BigDecimal getEstimatedCost() {
        return estimatedCost;
    }

    public BigDecimal getApprovedBudget() {
        return approvedBudget;
    }

    public void setApprovedBudget(BigDecimal approvedBudget) {
        this.approvedBudget = Validation.requireNonNegative(approvedBudget, "Approved budget");
    }

    public BigDecimal getActualCost() {
        return actualCost;
    }

    public void setActualCost(BigDecimal actualCost) {
        this.actualCost = Validation.requireNonNegative(actualCost, "Actual cost");
    }

    public CaseStatus getStatus() {
        return status;
    }

    public void setStatus(CaseStatus status) {
        this.status = Validation.requireNonNull(status, "Case status");
    }

    public boolean isApproved() {
        return approved;
    }

    public void setApproved(boolean approved) {
        this.approved = approved;
    }
}
