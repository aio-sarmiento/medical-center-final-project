package com.medicalcenter.model;

import java.time.LocalDateTime;

/** One line of the audit log: who changed what, from which value to which, and when. */
public record AuditEntry(String id, LocalDateTime timestamp, String username, String action,
                         String target, String oldValue, String newValue) {
}
