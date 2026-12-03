package com.medicalcenter.exception;

/** No record of the given type has the requested ID. */
public class NotFoundException extends MedicalCenterException {

    public NotFoundException(String type, String id) {
        super(type + " " + id + " was not found.", 404, "Not Found");
    }
}
