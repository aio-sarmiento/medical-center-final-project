package com.medicalcenter.exception;

/** A user acts outside their role, or the login is wrong. */
public class UnauthorizedActionException extends MedicalCenterException {

    public UnauthorizedActionException(String message) {
        super(message, 403, "Forbidden");
    }
}
