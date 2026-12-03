package com.medicalcenter.exception;

/**
 * Base class for every business-rule error in the system.
 * Each subclass carries an HTTP-style status code so the central ErrorHandler
 * can turn any of them into the same consistent error message.
 */
public abstract class MedicalCenterException extends RuntimeException {

    private final int status;
    private final String error;

    protected MedicalCenterException(String message, int status, String error) {
        super(message);
        this.status = status;
        this.error = error;
    }

    public int getStatus() {
        return status;
    }

    public String getError() {
        return error;
    }
}
