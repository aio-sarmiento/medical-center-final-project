package com.medicalcenter.app;

import com.medicalcenter.model.Appointment;
import com.medicalcenter.model.AppointmentStatus;
import com.medicalcenter.model.DentalRecord;
import com.medicalcenter.model.MedicalCase;
import com.medicalcenter.model.Patient;
import com.medicalcenter.model.PodiatryRecord;
import com.medicalcenter.model.User;
import com.medicalcenter.model.UserRole;
import com.medicalcenter.repository.UserRepository;
import com.medicalcenter.service.AppointmentService;
import com.medicalcenter.service.BillingService;
import com.medicalcenter.service.CaseService;
import com.medicalcenter.service.PatientService;
import com.medicalcenter.util.PasswordHasher;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Invented sample data, loaded at startup through the real services, so it obeys every business rule.
 * It reproduces the John Smith scenario from the brief: two specialties, one patient with several cases,
 * and the exact numbers of Appendices E (budget) and F (specialist payments).
 */
public final class DataLoader {

    /** Demo-only password for every sample account. Real accounts are created by the admin with their own password. */
    public static final String DEMO_PASSWORD = "demo123";

    private DataLoader() {
    }

    public static void load(UserRepository userRepository, PatientService patients, AppointmentService appointments,
                            CaseService cases, BillingService billing, LocalDate today) {
        User reception = user(userRepository, "reception", "Laura Garcia", UserRole.RECEPTIONIST);
        User brown = user(userRepository, "drbrown", "Dr. Michael Brown", UserRole.DENTIST);
        User wilson = user(userRepository, "drwilson", "Dr. Sarah Wilson", UserRole.PODIATRIST);
        User finance = user(userRepository, "finance", "Anna Lopez", UserRole.FINANCE);
        user(userRepository, "admin", "Sam Taylor", UserRole.ADMIN);

        Patient john = patients.register(reception, "John", "Smith", LocalDate.of(1985, 5, 15), "+34 600 000 000",
                "john.smith@mail.test", "Madrid, Spain", "Jane Smith", "No known allergies (sample data)");
        Patient mary = patients.register(reception, "Mary", "Jones", LocalDate.of(1990, 3, 2), "+34 600 111 222",
                "mary.jones@mail.test", "Barcelona, Spain", "Tom Jones", "Allergic to penicillin (sample data)");
        Patient peter = patients.register(reception, "Peter", "White", LocalDate.of(1978, 9, 21), "+34 600 333 444",
                "peter.white@mail.test", "Valencia, Spain", "Ann White", "");

        billing.setBudget(finance, john.getId(), new BigDecimal("500"));
        billing.setBudget(finance, mary.getId(), new BigDecimal("300"));
        billing.setBudget(finance, peter.getId(), new BigDecimal("150"));

        // Today's calendar (Appendix H) plus one appointment tomorrow.
        confirm(appointments, reception, appointments.book(reception, john.getId(), "drbrown", today.atTime(9, 0), 45, "Follow-up"));
        confirm(appointments, reception, appointments.book(reception, mary.getId(), "drwilson", today.atTime(10, 30), 45, "Initial consultation"));
        appointments.book(reception, peter.getId(), "drbrown", today.atTime(11, 30), 30, "Initial consultation");
        confirm(appointments, reception, appointments.book(reception, john.getId(), "drwilson", today.plusDays(1).atTime(10, 0), 45, "Therapy session"));

        // John Smith, dental case DEN-001 (Appendix C): estimate 200, approved 200, actual 180, completed and approved.
        DentalRecord dental = new DentalRecord(LocalDate.of(2026, 11, 20), "Dental caries (illustrative)",
                "Dental restoration", "Two cavities detected (sample note)",
                "Examination/X-ray; restoration; follow-up", List.of(16, 17));
        dental.addAttachment("xray-teeth-16-17.png");
        dental.addAttachment("before-after-photos.jpg");
        MedicalCase den = cases.openCase(brown, john.getId(), dental, new BigDecimal("200"));
        cases.approveBudget(finance, den.getId(), new BigDecimal("200"));
        cases.recordActualCost(brown, den.getId(), new BigDecimal("180"));
        cases.completeCase(brown, den.getId());
        cases.approveCase(finance, den.getId());

        // John Smith, podiatry case POD-001 (Appendix D): estimate 140, approved 140, actual 120, completed and approved.
        PodiatryRecord podiatry = new PodiatryRecord(LocalDate.of(2026, 11, 22), "Plantar fasciitis (illustrative)",
                "Physical therapy", "Heel pain during walking (sample note)", "Initial assessment; therapy; follow-up",
                PodiatryRecord.Foot.RIGHT, "Reduced heel strike on the right side", "Normal");
        podiatry.addAttachment("foot-assessment-right.png");
        MedicalCase pod = cases.openCase(wilson, john.getId(), podiatry, new BigDecimal("140"));
        cases.approveBudget(finance, pod.getId(), new BigDecimal("140"));
        cases.recordActualCost(wilson, pod.getId(), new BigDecimal("120"));
        cases.completeCase(wilson, pod.getId());
        cases.approveCase(finance, pod.getId());

        // John paid 250 of the 300 charged, so 50 is outstanding and 200 of budget remains (Appendix E).
        billing.recordPayment(finance, john.getId(), new BigDecimal("250"));

        // Mary Jones: an open dental case, not completed, so it is NOT in the payment report.
        cases.openCase(brown, mary.getId(), new DentalRecord(today, "Gingivitis (illustrative)", "Deep cleaning",
                "Bleeding gums (sample note)", "Scaling; review in 4 weeks", List.of(31, 41)), new BigDecimal("90"));
    }

    private static User user(UserRepository repository, String username, String fullName, UserRole role) {
        return repository.save(new User(username, fullName, role, PasswordHasher.hash(DEMO_PASSWORD)));
    }

    private static void confirm(AppointmentService appointments, User user, Appointment appointment) {
        appointments.changeStatus(user, appointment.getId(), AppointmentStatus.CONFIRMED);
    }
}
