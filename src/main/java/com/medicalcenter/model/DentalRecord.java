package com.medicalcenter.model;

import com.medicalcenter.exception.InvalidInputException;

import java.time.LocalDate;
import java.util.List;
import java.util.stream.Collectors;

/** Dental clinical sheet (Appendix C). Adds the affected teeth, in FDI numbering (11-18, 21-28, 31-38, 41-48). */
public class DentalRecord extends ClinicalRecord {

    private final List<Integer> affectedTeeth;

    public DentalRecord(LocalDate visitDate, String diagnosis, String treatmentType, String observations,
                        String treatmentPlan, List<Integer> affectedTeeth) {
        super(visitDate, diagnosis, treatmentType, observations, treatmentPlan);
        if (affectedTeeth == null || affectedTeeth.isEmpty()) {
            throw new InvalidInputException("At least one affected tooth is required.");
        }
        for (int tooth : affectedTeeth) {
            if (!isValidTooth(tooth)) {
                throw new InvalidInputException("Tooth " + tooth + " is not a valid FDI tooth number.");
            }
        }
        this.affectedTeeth = List.copyOf(affectedTeeth);
    }

    /** FDI numbering: first digit is the quadrant (1-4), second is the tooth (1-8). */
    private static boolean isValidTooth(int tooth) {
        int quadrant = tooth / 10;
        int position = tooth % 10;
        return quadrant >= 1 && quadrant <= 4 && position >= 1 && position <= 8;
    }

    public List<Integer> getAffectedTeeth() {
        return affectedTeeth;
    }

    @Override
    public Specialty specialty() {
        return Specialty.DENTISTRY;
    }

    @Override
    public String specialtyDetails() {
        return "Affected teeth: " + affectedTeeth.stream().map(String::valueOf).collect(Collectors.joining(", "));
    }
}
