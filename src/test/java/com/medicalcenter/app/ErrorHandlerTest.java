package com.medicalcenter.app;

import com.medicalcenter.exception.RecordLockedException;
import org.junit.jupiter.api.Test;

import java.time.Clock;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

class ErrorHandlerTest {

    private final ErrorHandler handler = new ErrorHandler(Clock.systemUTC());

    @Test
    void handle_businessException_keepsItsStatusAndMessage() {
        ErrorHandler.ErrorResponse response = handler.handle(new RecordLockedException("Locked by Dr. Brown"), "Open record");

        assertEquals(409, response.status());
        assertEquals("Conflict", response.error());
        assertEquals("Locked by Dr. Brown", response.message());
        assertEquals("Open record", response.path());
    }

    @Test
    void handle_unexpectedException_returns500WithoutInternalDetails() {
        ErrorHandler.ErrorResponse response = handler.handle(new NullPointerException("secret internal detail"), "Book");

        assertEquals(500, response.status());
        assertFalse(response.message().contains("secret internal detail"));
    }
}
