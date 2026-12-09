package com.medicalcenter.app;

import com.medicalcenter.exception.MedicalCenterException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Clock;
import java.time.LocalDateTime;

/**
 * The one place where errors become messages for the user (the console version of @RestControllerAdvice).
 * Business errors keep their own status and message. Anything unexpected is logged with its stack trace
 * to medical-center.log, and the user only sees a short, safe message.
 */
public class ErrorHandler {

    private static final Logger log = LoggerFactory.getLogger(ErrorHandler.class);

    /** Same shape as the JSON error body the guide asks for: timestamp, status, error, message, path. */
    public record ErrorResponse(LocalDateTime timestamp, int status, String error, String message, String path) {
    }

    private final Clock clock;

    public ErrorHandler(Clock clock) {
        this.clock = clock;
    }

    public ErrorResponse handle(RuntimeException exception, String path) {
        LocalDateTime now = LocalDateTime.now(clock);
        if (exception instanceof MedicalCenterException e) {
            log.warn("{} {} at '{}': {}", e.getStatus(), e.getError(), path, e.getMessage());
            return new ErrorResponse(now, e.getStatus(), e.getError(), e.getMessage(), path);
        }
        log.error("Unexpected error at '{}'", path, exception);
        return new ErrorResponse(now, 500, "Internal Error",
                "Something went wrong. The details were written to medical-center.log.", path);
    }
}
