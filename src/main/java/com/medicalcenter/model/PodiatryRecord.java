package com.medicalcenter.model;

import com.medicalcenter.util.Validation;

import java.time.LocalDate;

/** Podiatry clinical sheet (Appendix D). Adds the affected foot and gait / skin-and-nail assessments. */
public class PodiatryRecord extends ClinicalRecord {

    public enum Foot { LEFT, RIGHT, BOTH }

    private final Foot affectedFoot;
    private final String gaitAssessment;
    private final String skinAndNails;

    public PodiatryRecord(LocalDate visitDate, String diagnosis, String treatmentType, String observations,
                          String treatmentPlan, Foot affectedFoot, String gaitAssessment, String skinAndNails) {
        super(visitDate, diagnosis, treatmentType, observations, treatmentPlan);
        this.affectedFoot = Validation.requireNonNull(affectedFoot, "Affected foot");
        this.gaitAssessment = Validation.optionalText(gaitAssessment);
        this.skinAndNails = Validation.optionalText(skinAndNails);
    }

    public Foot getAffectedFoot() {
        return affectedFoot;
    }

    public String getGaitAssessment() {
        return gaitAssessment;
    }

    public String getSkinAndNails() {
        return skinAndNails;
    }

    @Override
    public Specialty specialty() {
        return Specialty.PODIATRY;
    }

    @Override
    public String specialtyDetails() {
        return "Affected foot: " + affectedFoot + " | Gait: " + gaitAssessment + " | Skin/nails: " + skinAndNails;
    }
}
