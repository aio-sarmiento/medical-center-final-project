package com.medicalcenter.repository;

import com.medicalcenter.model.Appointment;

import java.nio.file.Path;
import java.util.List;

public class AppointmentRepository extends JsonRepository<Appointment> {

    /** Memory only: nothing is written to disk (used by tests). */
    public AppointmentRepository() {
        super(Appointment.class, null);
    }

    /** Loads and saves appointments.json in the given data folder. */
    public AppointmentRepository(Path dataDir) {
        super(Appointment.class, dataDir.resolve("appointments.json"));
    }

    @Override
    protected String idOf(Appointment entity) {
        return entity.getId();
    }

    public List<Appointment> findBySpecialist(String username) {
        return findAll().stream().filter(a -> a.getSpecialistUsername().equals(username)).toList();
    }

    public List<Appointment> findByPatientId(String patientId) {
        return findAll().stream().filter(a -> a.getPatientId().equals(patientId)).toList();
    }
}
