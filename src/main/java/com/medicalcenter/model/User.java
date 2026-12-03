package com.medicalcenter.model;

import com.medicalcenter.util.Validation;

/** A person who logs in. The password is only stored as a salted hash. */
public class User {

    private final String username;
    private final String fullName;
    private final UserRole role;
    private final String passwordHash;

    public User(String username, String fullName, UserRole role, String passwordHash) {
        this.username = Validation.requireText(username, "Username").toLowerCase();
        this.fullName = Validation.requireText(fullName, "Full name");
        this.role = Validation.requireNonNull(role, "Role");
        this.passwordHash = Validation.requireText(passwordHash, "Password hash");
    }

    public String getUsername() {
        return username;
    }

    public String getFullName() {
        return fullName;
    }

    public UserRole getRole() {
        return role;
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    public boolean isSpecialist() {
        return role.specialty().isPresent();
    }

    @Override
    public String toString() {
        return fullName + " (" + role + ")";
    }
}
