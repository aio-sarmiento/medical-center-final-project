package com.medicalcenter.exception;

/** Input that breaks a validation rule: blank name, bad email, negative amount... */
public class InvalidInputException extends MedicalCenterException {

    public InvalidInputException(String message) {
        super(message, 400, "Bad Request");
    }
}
