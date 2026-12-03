package com.medicalcenter.model;

public enum AppointmentStatus {
    PENDING, CONFIRMED, COMPLETED, CANCELLED, MISSED;

    /** Only pending and confirmed appointments still block the specialist's calendar. */
    public boolean isActive() {
        return this == PENDING || this == CONFIRMED;
    }
}
