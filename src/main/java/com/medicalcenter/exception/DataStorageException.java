package com.medicalcenter.exception;

/** A data file could not be read or written. */
public class DataStorageException extends MedicalCenterException {

    public DataStorageException(String message) {
        super(message, 500, "Data Storage Failed");
    }
}
