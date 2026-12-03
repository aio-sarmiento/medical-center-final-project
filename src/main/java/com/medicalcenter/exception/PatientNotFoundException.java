package com.medicalcenter.exception;

/** No patient has the requested ID. */
public class PatientNotFoundException extends NotFoundException {

    public PatientNotFoundException(String patientId) {
        super("Patient", patientId);
    }
}
