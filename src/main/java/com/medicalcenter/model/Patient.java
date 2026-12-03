package com.medicalcenter.model;

import com.medicalcenter.exception.InvalidInputException;
import com.medicalcenter.util.Validation;

import java.math.BigDecimal;
import java.time.LocalDate;

/** The shared patient record (Appendix A). Every field is private and changed only through validated setters. */
public class Patient {

    private final String id;
    private final String firstName;
    private final String lastName;
    private final LocalDate dateOfBirth;
    private final LocalDate registrationDate;
    private String phone;
    private String email;
    private String address;
    private String emergencyContact;
    private String medicalNotes;
    private BigDecimal budget = BigDecimal.ZERO;

    public Patient(String id, String firstName, String lastName, LocalDate dateOfBirth,
                   String phone, String email, LocalDate registrationDate) {
        this.id = Validation.requireText(id, "Patient ID");
        this.firstName = Validation.requireText(firstName, "First name");
        this.lastName = Validation.requireText(lastName, "Last name");
        this.dateOfBirth = Validation.requireNonNull(dateOfBirth, "Date of birth");
        this.registrationDate = Validation.requireNonNull(registrationDate, "Registration date");
        if (dateOfBirth.isAfter(registrationDate)) {
            throw new InvalidInputException("Date of birth cannot be in the future.");
        }
        setPhone(phone);
        setEmail(email);
        this.address = "";
        this.emergencyContact = "";
        this.medicalNotes = "";
    }

    public String getId() {
        return id;
    }

    public String getFirstName() {
        return firstName;
    }

    public String getLastName() {
        return lastName;
    }

    public String getFullName() {
        return firstName + " " + lastName;
    }

    public LocalDate getDateOfBirth() {
        return dateOfBirth;
    }

    public LocalDate getRegistrationDate() {
        return registrationDate;
    }

    public String getPhone() {
        return phone;
    }

    public void setPhone(String phone) {
        this.phone = Validation.requirePhone(phone);
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = Validation.requireEmail(email);
    }

    public String getAddress() {
        return address;
    }

    public void setAddress(String address) {
        this.address = Validation.optionalText(address);
    }

    public String getEmergencyContact() {
        return emergencyContact;
    }

    public void setEmergencyContact(String emergencyContact) {
        this.emergencyContact = Validation.optionalText(emergencyContact);
    }

    public String getMedicalNotes() {
        return medicalNotes;
    }

    public void setMedicalNotes(String medicalNotes) {
        this.medicalNotes = Validation.optionalText(medicalNotes);
    }

    public BigDecimal getBudget() {
        return budget;
    }

    public void setBudget(BigDecimal budget) {
        this.budget = Validation.requireNonNegative(budget, "Budget");
    }

    @Override
    public String toString() {
        return getFullName() + " (" + id + ")";
    }
}
