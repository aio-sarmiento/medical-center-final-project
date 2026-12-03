package com.medicalcenter.exception;

/** A payment or approval is requested for a case that is not ready for it. */
public class CaseNotEligibleException extends MedicalCenterException {

    public CaseNotEligibleException(String message) {
        super(message, 422, "Unprocessable Entity");
    }
}
