package com.medicalcenter.service;

import com.medicalcenter.exception.InvalidInputException;
import com.medicalcenter.exception.PatientNotFoundException;
import com.medicalcenter.model.Patient;
import com.medicalcenter.model.RecordLock;
import com.medicalcenter.model.User;
import com.medicalcenter.model.UserRole;
import com.medicalcenter.repository.PatientRepository;
import com.medicalcenter.util.IdGenerator;
import com.medicalcenter.util.Validation;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;

/** Register, search, view and update patients. Edits go through the record lock. */
public class PatientService {

    private final PatientRepository patientRepository;
    private final LockService lockService;
    private final IdGenerator ids;
    private final Clock clock;

    public PatientService(PatientRepository patientRepository, LockService lockService, IdGenerator ids, Clock clock) {
        this.patientRepository = patientRepository;
        this.lockService = lockService;
        this.ids = ids;
        this.clock = clock;
    }

    public Patient register(User user, String firstName, String lastName, LocalDate dateOfBirth,
                            String phone, String email, String address, String emergencyContact, String medicalNotes) {
        Access.requireRole(user, "register patients", UserRole.RECEPTIONIST, UserRole.ADMIN);
        // Validate everything before taking an ID, so a rejected form does not use up a number.
        String first = Validation.requireText(firstName, "First name");
        String last = Validation.requireText(lastName, "Last name");
        Validation.requireNonNull(dateOfBirth, "Date of birth");
        Validation.requirePhone(phone);
        Validation.requireEmail(email);
        LocalDate today = LocalDate.now(clock);
        if (dateOfBirth.isAfter(today)) {
            throw new InvalidInputException("Date of birth cannot be in the future.");
        }
        for (Patient existing : patientRepository.findAll()) {
            if (existing.getFirstName().equalsIgnoreCase(first) && existing.getLastName().equalsIgnoreCase(last)
                    && existing.getDateOfBirth().equals(dateOfBirth)) {
                throw new InvalidInputException(existing.getFullName() + " born " + dateOfBirth
                        + " is already registered as " + existing.getId() + ".");
            }
        }
        Patient patient = new Patient(ids.next("PAT", 4), first, last, dateOfBirth, phone, email, today);
        patient.setAddress(address);
        patient.setEmergencyContact(emergencyContact);
        patient.setMedicalNotes(medicalNotes);
        return patientRepository.save(patient);
    }

    public Patient findById(String patientId) {
        return patientRepository.findById(Validation.optionalText(patientId).toUpperCase())
                .orElseThrow(() -> new PatientNotFoundException(patientId));
    }

    /** Matches the ID or any part of the name, ignoring case. A blank query returns everyone. */
    public List<Patient> search(String query) {
        String q = Validation.optionalText(query).toLowerCase(Locale.ROOT);
        return patientRepository.findAll().stream()
                .filter(p -> p.getId().toLowerCase(Locale.ROOT).contains(q)
                        || p.getFullName().toLowerCase(Locale.ROOT).contains(q))
                .toList();
    }

    public long count() {
        return patientRepository.count();
    }

    /** Starts an editing session: takes the lock for the configured timeout. */
    public RecordLock openForEditing(User user, String patientId) {
        Access.requireRole(user, "edit patient records",
                UserRole.RECEPTIONIST, UserRole.DENTIST, UserRole.PODIATRIST, UserRole.ADMIN);
        Patient patient = findById(patientId);
        return lockService.acquire(patient.getId(), user);
    }

    public void closeRecord(User user, String patientId) {
        lockService.release(findById(patientId).getId(), user);
    }

    public Patient updateDetails(User user, String patientId, String phone, String email,
                                 String address, String emergencyContact, String medicalNotes) {
        Access.requireRole(user, "edit patient records",
                UserRole.RECEPTIONIST, UserRole.DENTIST, UserRole.PODIATRIST, UserRole.ADMIN);
        Patient patient = findById(patientId);
        lockService.assertCanEdit(patient.getId(), user);
        patient.setPhone(phone);
        patient.setEmail(email);
        patient.setAddress(address);
        patient.setEmergencyContact(emergencyContact);
        patient.setMedicalNotes(medicalNotes);
        return patientRepository.save(patient);
    }
}
