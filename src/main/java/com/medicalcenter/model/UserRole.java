package com.medicalcenter.model;

import java.util.Optional;

/** Who a user is. Specialist roles are linked to the specialty they are allowed to treat. */
public enum UserRole {
    RECEPTIONIST(null),
    DENTIST(Specialty.DENTISTRY),
    PODIATRIST(Specialty.PODIATRY),
    FINANCE(null),
    ADMIN(null);

    private final Specialty specialty;

    UserRole(Specialty specialty) {
        this.specialty = specialty;
    }

    /** The specialty this role treats, or empty for non-clinical roles. */
    public Optional<Specialty> specialty() {
        return Optional.ofNullable(specialty);
    }
}
