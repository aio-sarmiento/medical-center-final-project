package com.medicalcenter.service;

import com.medicalcenter.exception.AppointmentConflictException;
import com.medicalcenter.exception.InvalidInputException;
import com.medicalcenter.exception.NotFoundException;
import com.medicalcenter.exception.PatientNotFoundException;
import com.medicalcenter.exception.UnauthorizedActionException;
import com.medicalcenter.model.Appointment;
import com.medicalcenter.model.AppointmentStatus;
import com.medicalcenter.model.Patient;
import com.medicalcenter.model.Specialty;
import com.medicalcenter.model.User;
import com.medicalcenter.model.UserRole;
import com.medicalcenter.notification.NotificationSender;
import com.medicalcenter.repository.AppointmentRepository;
import com.medicalcenter.repository.PatientRepository;
import com.medicalcenter.repository.UserRepository;
import com.medicalcenter.util.IdGenerator;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.List;

/** Create, reschedule, cancel and track appointments. Rejects overlapping bookings for the same specialist. */
public class AppointmentService {

    private static final DateTimeFormatter WHEN = DateTimeFormatter.ofPattern("dd/MM/yyyy 'at' HH:mm");
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final AppointmentRepository appointmentRepository;
    private final PatientRepository patientRepository;
    private final UserRepository userRepository;
    private final NotificationSender notificationSender;
    private final IdGenerator ids;

    public AppointmentService(AppointmentRepository appointmentRepository, PatientRepository patientRepository,
                              UserRepository userRepository, NotificationSender notificationSender, IdGenerator ids) {
        this.appointmentRepository = appointmentRepository;
        this.patientRepository = patientRepository;
        this.userRepository = userRepository;
        this.notificationSender = notificationSender;
        this.ids = ids;
    }

    public Appointment book(User user, String patientId, String specialistUsername,
                            LocalDateTime start, int durationMinutes, String type) {
        Access.requireRole(user, "book appointments", UserRole.RECEPTIONIST, UserRole.ADMIN);
        Patient patient = patientRepository.findById(patientId == null ? "" : patientId.trim().toUpperCase())
                .orElseThrow(() -> new PatientNotFoundException(patientId));
        User specialist = findSpecialist(specialistUsername);
        Specialty department = specialist.getRole().specialty()
                .orElseThrow(() -> new InvalidInputException(specialist.getFullName() + " is not a specialist."));
        // Validate the slot first (the constructor checks the duration), then check the calendar, then take an ID.
        Appointment probe = new Appointment("NEW", patient.getId(), specialist.getUsername(), department,
                start, durationMinutes, type);
        checkNoConflict(specialist.getUsername(), probe.getStart(), probe.getEnd(), null);
        Appointment appointment = new Appointment(ids.next("APT", 4), patient.getId(), specialist.getUsername(),
                department, start, durationMinutes, type);
        appointmentRepository.save(appointment);
        return appointment;
    }

    public Appointment reschedule(User user, String appointmentId, LocalDateTime newStart, int newDurationMinutes) {
        Access.requireRole(user, "reschedule appointments", UserRole.RECEPTIONIST, UserRole.ADMIN);
        Appointment appointment = findById(appointmentId);
        requireActive(appointment);
        // The appointment's own old slot must not count as a clash, so it is excluded by ID.
        checkNoConflict(appointment.getSpecialistUsername(), newStart,
                newStart.plusMinutes(newDurationMinutes), appointment.getId());
        appointment.reschedule(newStart, newDurationMinutes);
        appointmentRepository.save(appointment);
        return appointment;
    }

    public Appointment cancel(User user, String appointmentId) {
        return changeStatus(user, appointmentId, AppointmentStatus.CANCELLED);
    }

    /** Reception and admins can change any appointment; a specialist only their own. Finished appointments are final. */
    public Appointment changeStatus(User user, String appointmentId, AppointmentStatus newStatus) {
        Access.requireRole(user, "change appointment status",
                UserRole.RECEPTIONIST, UserRole.ADMIN, UserRole.DENTIST, UserRole.PODIATRIST);
        Appointment appointment = findById(appointmentId);
        if (user.isSpecialist() && !appointment.getSpecialistUsername().equals(user.getUsername())) {
            throw new UnauthorizedActionException("You can only update your own appointments.");
        }
        requireActive(appointment);
        appointment.setStatus(newStatus);
        appointmentRepository.save(appointment);
        return appointment;
    }

    /** Sends a reminder through whatever NotificationSender was plugged in (console in this version). */
    public String sendReminder(String appointmentId) {
        Appointment appointment = findById(appointmentId);
        requireActive(appointment);
        Patient patient = patientRepository.findById(appointment.getPatientId())
                .orElseThrow(() -> new PatientNotFoundException(appointment.getPatientId()));
        User specialist = findSpecialist(appointment.getSpecialistUsername());
        String message = "Reminder: " + patient.getFullName() + ", you have an appointment with "
                + specialist.getFullName() + " (" + appointment.getDepartment().getDisplayName() + ") on "
                + WHEN.format(appointment.getStart()) + ".";
        notificationSender.send(patient.getEmail(), message);
        return message;
    }

    public Appointment findById(String appointmentId) {
        return appointmentRepository.findById(appointmentId == null ? "" : appointmentId.trim().toUpperCase())
                .orElseThrow(() -> new NotFoundException("Appointment", appointmentId));
    }

    public List<Appointment> findForDay(LocalDate day) {
        return appointmentRepository.findAll().stream()
                .filter(a -> a.getStart().toLocalDate().equals(day))
                .sorted(Comparator.comparing(Appointment::getStart))
                .toList();
    }

    public List<Appointment> findBySpecialist(String username) {
        return appointmentRepository.findBySpecialist(username).stream()
                .sorted(Comparator.comparing(Appointment::getStart)).toList();
    }

    public List<Appointment> findByPatient(String patientId) {
        return appointmentRepository.findByPatientId(patientId).stream()
                .sorted(Comparator.comparing(Appointment::getStart)).toList();
    }

    private void checkNoConflict(String specialistUsername, LocalDateTime start, LocalDateTime end, String ignoreId) {
        for (Appointment other : appointmentRepository.findBySpecialist(specialistUsername)) {
            if (other.getStatus().isActive() && !other.getId().equals(ignoreId) && other.overlaps(start, end)) {
                throw new AppointmentConflictException("The specialist already has " + other.getId() + " from "
                        + other.getStart().toLocalTime() + " to " + other.getEnd().toLocalTime()
                        + " on " + DAY.format(other.getStart()) + ".");
            }
        }
    }

    private User findSpecialist(String username) {
        return userRepository.findById(username == null ? "" : username.trim().toLowerCase())
                .orElseThrow(() -> new NotFoundException("Specialist", username));
    }

    private static void requireActive(Appointment appointment) {
        if (!appointment.getStatus().isActive()) {
            throw new InvalidInputException(appointment.getId() + " is already " + appointment.getStatus()
                    + " and can no longer be changed.");
        }
    }
}
