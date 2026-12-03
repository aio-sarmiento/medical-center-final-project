package com.medicalcenter.model;

import com.medicalcenter.exception.InvalidInputException;
import com.medicalcenter.util.Validation;

import java.time.LocalDateTime;

/** A booked time slot between one patient and one specialist (Appendix B). */
public class Appointment {

    private final String id;
    private final String patientId;
    private final String specialistUsername;
    private final Specialty department;
    private final String type;
    private LocalDateTime start;
    private int durationMinutes;
    private AppointmentStatus status = AppointmentStatus.PENDING;

    public Appointment(String id, String patientId, String specialistUsername, Specialty department,
                       LocalDateTime start, int durationMinutes, String type) {
        this.id = Validation.requireText(id, "Appointment ID");
        this.patientId = Validation.requireText(patientId, "Patient ID");
        this.specialistUsername = Validation.requireText(specialistUsername, "Specialist");
        this.department = Validation.requireNonNull(department, "Department");
        this.type = Validation.requireText(type, "Appointment type");
        reschedule(start, durationMinutes);
    }

    /** Moves the appointment. Duration must be between 5 minutes and 8 hours. */
    public void reschedule(LocalDateTime newStart, int newDurationMinutes) {
        Validation.requireNonNull(newStart, "Start time");
        if (newDurationMinutes < 5 || newDurationMinutes > 480) {
            throw new InvalidInputException("Duration must be between 5 and 480 minutes.");
        }
        this.start = newStart;
        this.durationMinutes = newDurationMinutes;
    }

    /**
     * Two time ranges overlap when each one starts before the other ends.
     * Back-to-back slots (10:00-10:45 and 10:45-11:30) do not overlap.
     */
    public boolean overlaps(LocalDateTime otherStart, LocalDateTime otherEnd) {
        return start.isBefore(otherEnd) && otherStart.isBefore(getEnd());
    }

    public String getId() {
        return id;
    }

    public String getPatientId() {
        return patientId;
    }

    public String getSpecialistUsername() {
        return specialistUsername;
    }

    public Specialty getDepartment() {
        return department;
    }

    public String getType() {
        return type;
    }

    public LocalDateTime getStart() {
        return start;
    }

    public LocalDateTime getEnd() {
        return start.plusMinutes(durationMinutes);
    }

    public int getDurationMinutes() {
        return durationMinutes;
    }

    public AppointmentStatus getStatus() {
        return status;
    }

    public void setStatus(AppointmentStatus status) {
        this.status = Validation.requireNonNull(status, "Status");
    }
}
