package com.medicalcenter.model;

/** The services the center offers. Each specialty has its own case-ID prefix (DEN-001, POD-001). */
public enum Specialty {
    DENTISTRY("DEN", "Dentistry"),
    PODIATRY("POD", "Podiatry");

    private final String casePrefix;
    private final String displayName;

    Specialty(String casePrefix, String displayName) {
        this.casePrefix = casePrefix;
        this.displayName = displayName;
    }

    public String getCasePrefix() {
        return casePrefix;
    }

    public String getDisplayName() {
        return displayName;
    }
}
