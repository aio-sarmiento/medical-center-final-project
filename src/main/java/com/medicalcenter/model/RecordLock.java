package com.medicalcenter.model;

import java.time.LocalDateTime;

/** One user's edit lock on a patient record, with a start time and an expiry (Appendix G). */
public record RecordLock(String patientId, String ownerUsername, String ownerName,
                         LocalDateTime start, LocalDateTime expiry) {

    /** A lock is expired from its expiry time onwards; then anyone may take it over. */
    public boolean isExpiredAt(LocalDateTime now) {
        return !now.isBefore(expiry);
    }
}
