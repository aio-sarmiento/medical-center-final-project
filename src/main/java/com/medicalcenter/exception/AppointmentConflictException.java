package com.medicalcenter.exception;

/** The specialist already has an overlapping appointment. */
public class AppointmentConflictException extends MedicalCenterException {

    public AppointmentConflictException(String message) {
        super(message, 409, "Conflict");
    }
}
