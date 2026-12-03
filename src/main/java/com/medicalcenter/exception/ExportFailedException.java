package com.medicalcenter.exception;

/** A report could not be written to disk. */
public class ExportFailedException extends MedicalCenterException {

    public ExportFailedException(String message) {
        super(message, 500, "Export Failed");
    }
}
