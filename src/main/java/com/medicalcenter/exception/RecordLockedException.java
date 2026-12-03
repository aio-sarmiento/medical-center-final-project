package com.medicalcenter.exception;

/** Another user holds the edit lock on the patient record. */
public class RecordLockedException extends MedicalCenterException {

    public RecordLockedException(String message) {
        super(message, 409, "Conflict");
    }
}
