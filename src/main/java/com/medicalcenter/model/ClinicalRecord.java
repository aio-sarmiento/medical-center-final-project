package com.medicalcenter.model;

import com.medicalcenter.util.Validation;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Fields every specialty shares (Appendices C and D). Each specialty extends this class with its own fields,
 * so a new specialty is a new subclass: no existing class has to change.
 */
public abstract class ClinicalRecord {

    private final LocalDate visitDate;
    private final String diagnosis;
    private final String treatmentType;
    private final String observations;
    private final String treatmentPlan;
    private final List<String> attachments = new ArrayList<>();

    protected ClinicalRecord(LocalDate visitDate, String diagnosis, String treatmentType,
                             String observations, String treatmentPlan) {
        this.visitDate = Validation.requireNonNull(visitDate, "Visit date");
        this.diagnosis = Validation.requireText(diagnosis, "Diagnosis");
        this.treatmentType = Validation.requireText(treatmentType, "Treatment type");
        this.observations = Validation.optionalText(observations);
        this.treatmentPlan = Validation.requireText(treatmentPlan, "Treatment plan");
    }

    /** Which specialty this record belongs to. Decided by the subclass. */
    public abstract Specialty specialty();

    /** The specialty-only fields as one line of text, for display. */
    public abstract String specialtyDetails();

    public void addAttachment(String fileName) {
        attachments.add(Validation.requireText(fileName, "Attachment name"));
    }

    public List<String> getAttachments() {
        return Collections.unmodifiableList(attachments);
    }

    public LocalDate getVisitDate() {
        return visitDate;
    }

    public String getDiagnosis() {
        return diagnosis;
    }

    public String getTreatmentType() {
        return treatmentType;
    }

    public String getObservations() {
        return observations;
    }

    public String getTreatmentPlan() {
        return treatmentPlan;
    }
}
