package com.medicalcenter.app;

import com.medicalcenter.exception.DataStorageException;
import com.medicalcenter.notification.ConsoleNotificationSender;
import com.medicalcenter.repository.AppointmentRepository;
import com.medicalcenter.repository.AuditRepository;
import com.medicalcenter.repository.CaseRepository;
import com.medicalcenter.repository.JsonRepository;
import com.medicalcenter.repository.LockRepository;
import com.medicalcenter.repository.PatientRepository;
import com.medicalcenter.repository.PaymentRepository;
import com.medicalcenter.repository.UserRepository;
import com.medicalcenter.service.AppointmentService;
import com.medicalcenter.service.AuditService;
import com.medicalcenter.service.BillingService;
import com.medicalcenter.service.CaseService;
import com.medicalcenter.service.LockService;
import com.medicalcenter.service.PatientService;
import com.medicalcenter.service.PaymentService;
import com.medicalcenter.service.UserService;
import com.medicalcenter.util.IdGenerator;
import com.medicalcenter.web.Clinic;
import com.medicalcenter.web.WebApp;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.net.BindException;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import java.util.Scanner;

/**
 * Entry point. Creates every repository and service once, wires them together by hand
 * (this is what Spring's @Autowired would do for us), loads the saved data from data/*.json (or the
 * sample data on the first run) and starts the
 * web app on http://localhost:8080, or the text menu with --console. Both use the same services.
 */
public class Main {

    private static final Logger log = LoggerFactory.getLogger(Main.class);

    /** A damaged data file stops the start with a clear message, never a stack trace on screen. */
    public static void main(String[] args) {
        try {
            start(args);
        } catch (DataStorageException e) {
            log.error("Could not start because of the saved data", e);
            System.out.println(e.getMessage());
            System.out.println("Fix that file, or delete the data folder to start again with the sample data.");
        }
    }

    private static void start(String[] args) {
        Clock clock = Clock.systemDefaultZone();
        // Lock timeout in minutes; e.g. "java -Dlock.minutes=1 -jar Group2_MedicalCenter.jar" to show expiry in a demo.
        Duration lockTimeout = Duration.ofMinutes(Long.getLong("lock.minutes", 15));
        IdGenerator ids = new IdGenerator();

        // Every repository loads and saves its own JSON file in this folder, so data survives a restart.
        // Change it with e.g. "java -Ddata.dir=/some/folder -jar Group2_MedicalCenter.jar".
        Path dataDir = Path.of(System.getProperty("data.dir", "data"));
        UserRepository userRepository = new UserRepository(dataDir);
        PatientRepository patientRepository = new PatientRepository(dataDir);
        AppointmentRepository appointmentRepository = new AppointmentRepository(dataDir);
        CaseRepository caseRepository = new CaseRepository(dataDir);
        PaymentRepository paymentRepository = new PaymentRepository(dataDir);
        LockRepository lockRepository = new LockRepository(dataDir);
        AuditRepository auditRepository = new AuditRepository(dataDir);

        // Tell the ID generator which IDs were loaded from disk, so new ones (PAT-0004, ...) never clash with them.
        for (JsonRepository<?> repository : List.of(userRepository, patientRepository, appointmentRepository,
                caseRepository, paymentRepository, lockRepository, auditRepository)) {
            repository.ids().forEach(ids::remember);
        }

        AuditService audit = new AuditService(auditRepository, ids, clock);
        LockService locks = new LockService(lockRepository, clock, lockTimeout);
        UserService users = new UserService(userRepository);
        PatientService patients = new PatientService(patientRepository, locks, ids, clock);
        AppointmentService appointments = new AppointmentService(appointmentRepository, patientRepository,
                userRepository, new ConsoleNotificationSender(System.out), ids);
        CaseService cases = new CaseService(caseRepository, patientRepository, locks, audit, ids);
        BillingService billing = new BillingService(patientRepository, caseRepository, paymentRepository,
                locks, audit, ids, clock);
        PaymentService payments = new PaymentService(caseRepository, userRepository, audit);

        // Sample data only on the very first run (no saved users yet); later runs keep what was saved.
        if (userRepository.count() == 0) {
            DataLoader.load(userRepository, patients, appointments, cases, billing, LocalDate.now(clock));
        }

        if (Arrays.asList(args).contains("--console")) {
            new ConsoleApp(new Scanner(System.in), System.out, clock, new ErrorHandler(clock),
                    users, patients, appointments, cases, billing, payments, audit, locks).run();
            return;
        }
        int port = Integer.getInteger("port", 8080);
        Clinic clinic = new Clinic(users, patients, appointments, cases, billing, payments, audit, locks, clock);
        try {
            WebApp.start(clinic, new ErrorHandler(clock), port);
        } catch (BindException e) {
            System.out.println("Port " + port + " is already in use. Start with another port, e.g. java -Dport=8081 -jar Group2_MedicalCenter.jar");
            return;
        } catch (IOException e) {
            System.out.println("The web server could not start: " + e.getMessage());
            return;
        }
        System.out.println("Medical Center is running. Open http://localhost:" + port + " in your browser.");
        System.out.println("Sample logins: reception, drbrown, drwilson, finance, admin (password " + DataLoader.DEMO_PASSWORD + ").");
        System.out.println("Press Ctrl+C to stop. For the text version: java -jar Group2_MedicalCenter.jar --console");
    }
}
