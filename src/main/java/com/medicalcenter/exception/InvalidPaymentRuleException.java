package com.medicalcenter.exception;

/** A payment rule is misconfigured, such as a negative rate or one above 100%. */
public class InvalidPaymentRuleException extends MedicalCenterException {

    public InvalidPaymentRuleException(String message) {
        super(message, 400, "Bad Request");
    }
}
