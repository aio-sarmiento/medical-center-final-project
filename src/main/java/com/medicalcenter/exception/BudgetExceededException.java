package com.medicalcenter.exception;

/** A proposed or actual cost goes over the approved budget. */
public class BudgetExceededException extends MedicalCenterException {

    public BudgetExceededException(String message) {
        super(message, 422, "Unprocessable Entity");
    }
}
