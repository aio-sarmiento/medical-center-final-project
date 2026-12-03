package com.medicalcenter.model;

import java.math.BigDecimal;
import java.time.LocalDate;

/** Money a patient has actually paid. Kept separate from budget, estimate and actual cost. */
public record PatientPayment(String id, String patientId, BigDecimal amount, LocalDate date, String recordedBy) {
}
