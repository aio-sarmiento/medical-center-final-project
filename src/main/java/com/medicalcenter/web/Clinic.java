package com.medicalcenter.web;

import com.medicalcenter.service.AppointmentService;
import com.medicalcenter.service.AuditService;
import com.medicalcenter.service.BillingService;
import com.medicalcenter.service.CaseService;
import com.medicalcenter.service.LockService;
import com.medicalcenter.service.PatientService;
import com.medicalcenter.service.PaymentService;
import com.medicalcenter.service.UserService;

import java.time.Clock;

/** The services the web pages use, passed around as one value instead of nine constructor arguments. */
public record Clinic(UserService users, PatientService patients, AppointmentService appointments, CaseService cases,
                     BillingService billing, PaymentService payments, AuditService audit, LockService locks, Clock clock) {

    /** Patient name for an ID, or the ID itself if the patient is unknown. */
    public String patientName(String patientId) {
        return patients.search(patientId).stream().filter(p -> p.getId().equals(patientId)).findFirst()
                .map(p -> p.getFullName()).orElse(patientId);
    }

    /** Staff name for a username, or the username itself. */
    public String staffName(String username) {
        return users.findSpecialists().stream().filter(u -> u.getUsername().equals(username)).findFirst()
                .map(u -> u.getFullName()).orElse(username);
    }
}
