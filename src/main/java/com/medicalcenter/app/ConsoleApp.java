package com.medicalcenter.app;

import com.medicalcenter.exception.InvalidInputException;
import com.medicalcenter.model.Appointment;
import com.medicalcenter.model.AppointmentStatus;
import com.medicalcenter.model.AuditEntry;
import com.medicalcenter.model.ClinicalRecord;
import com.medicalcenter.model.DentalRecord;
import com.medicalcenter.model.FinancialSummary;
import com.medicalcenter.model.MedicalCase;
import com.medicalcenter.model.Patient;
import com.medicalcenter.model.PaymentLine;
import com.medicalcenter.model.PodiatryRecord;
import com.medicalcenter.model.RecordLock;
import com.medicalcenter.model.User;
import com.medicalcenter.model.UserRole;
import com.medicalcenter.service.AppointmentService;
import com.medicalcenter.service.AuditService;
import com.medicalcenter.service.BillingService;
import com.medicalcenter.service.CaseService;
import com.medicalcenter.service.FixedFeeRule;
import com.medicalcenter.service.LockService;
import com.medicalcenter.service.PatientService;
import com.medicalcenter.service.PaymentService;
import com.medicalcenter.service.PercentageRule;
import com.medicalcenter.service.UserService;
import com.medicalcenter.util.Money;

import java.io.Console;
import java.io.PrintStream;
import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.Scanner;
import java.util.Set;

/**
 * The text menu. It only reads input, calls a service and prints the result: no business rule lives here.
 * Each menu entry lists the roles that see it; the services check roles again, so hiding a menu entry
 * is a convenience, not the security.
 */
public class ConsoleApp {

    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm");

    private static final Set<UserRole> EVERYONE = EnumSet.allOf(UserRole.class);
    private static final Set<UserRole> FRONT_DESK = EnumSet.of(UserRole.RECEPTIONIST, UserRole.ADMIN);
    private static final Set<UserRole> SPECIALISTS = EnumSet.of(UserRole.DENTIST, UserRole.PODIATRIST);
    private static final Set<UserRole> RECORD_EDITORS =
            EnumSet.of(UserRole.RECEPTIONIST, UserRole.DENTIST, UserRole.PODIATRIST, UserRole.ADMIN);
    private static final Set<UserRole> MONEY = EnumSet.of(UserRole.FINANCE, UserRole.ADMIN);

    /** One menu entry: its label, who sees it, and what it does. */
    private record MenuAction(String label, Set<UserRole> roles, Runnable action) {
    }

    /** Thrown when the input stream ends (for example a piped demo script), so the app exits cleanly. */
    private static class EndOfInput extends RuntimeException {
    }

    private final Scanner in;
    private final PrintStream out;
    private final Clock clock;
    private final ErrorHandler errorHandler;
    private final UserService users;
    private final PatientService patients;
    private final AppointmentService appointments;
    private final CaseService cases;
    private final BillingService billing;
    private final PaymentService payments;
    private final AuditService audit;
    private final LockService locks;
    private User current;

    public ConsoleApp(Scanner in, PrintStream out, Clock clock, ErrorHandler errorHandler, UserService users,
                      PatientService patients, AppointmentService appointments, CaseService cases,
                      BillingService billing, PaymentService payments, AuditService audit, LockService locks) {
        this.in = in;
        this.out = out;
        this.clock = clock;
        this.errorHandler = errorHandler;
        this.users = users;
        this.patients = patients;
        this.appointments = appointments;
        this.cases = cases;
        this.billing = billing;
        this.payments = payments;
        this.audit = audit;
        this.locks = locks;
    }

    public void run() {
        out.println("==============================================");
        out.println("   MEDICAL CENTER MANAGEMENT SYSTEM");
        out.println("==============================================");
        out.println("Sample logins (password " + DataLoader.DEMO_PASSWORD + "): reception, drbrown, drwilson, finance, admin");
        try {
            while (login()) {
                mainMenu();
            }
        } catch (EndOfInput e) {
            out.println();
        }
        out.println("Goodbye.");
    }

    // ---------------------------------------------------------------- login and menu

    private boolean login() {
        out.println();
        out.println("=== Log in (type 'quit' as username to exit) ===");
        while (true) {
            String username = ask("Username");
            if (username.equalsIgnoreCase("quit")) {
                return false;
            }
            String password = askPassword();
            try {
                current = users.login(username, password);
                out.println("Welcome, " + current.getFullName() + " (" + current.getRole() + ").");
                return true;
            } catch (RuntimeException e) {
                show(errorHandler.handle(e, "Log in"));
            }
        }
    }

    private void mainMenu() {
        List<MenuAction> available = actions().stream().filter(a -> a.roles().contains(current.getRole())).toList();
        while (true) {
            out.println();
            out.println("=== Main menu: " + current.getFullName() + " (" + current.getRole() + ") ===");
            for (int i = 0; i < available.size(); i++) {
                out.printf("%3d. %s%n", i + 1, available.get(i).label());
            }
            out.println("  0. Log out");
            String choice = ask("Choose");
            if (choice.equals("0")) {
                out.println("Logged out. Any record you opened stays locked until you close it or it expires.");
                current = null;
                return;
            }
            Optional<MenuAction> action = parseChoice(choice, available.size()).map(i -> available.get(i - 1));
            if (action.isEmpty()) {
                out.println("Please type a number from the menu.");
                continue;
            }
            runSafely(action.get());
        }
    }

    /** Central error handling for every menu action: no stack trace ever reaches the screen. */
    private void runSafely(MenuAction action) {
        out.println("--- " + action.label() + " ---");
        try {
            action.action().run();
        } catch (EndOfInput e) {
            throw e;
        } catch (RuntimeException e) {
            show(errorHandler.handle(e, action.label()));
        }
    }

    private List<MenuAction> actions() {
        List<MenuAction> list = new ArrayList<>();
        list.add(new MenuAction("Dashboard", EnumSet.of(UserRole.RECEPTIONIST, UserRole.FINANCE, UserRole.ADMIN), this::dashboard));
        list.add(new MenuAction("Register patient", FRONT_DESK, this::registerPatient));
        list.add(new MenuAction("Search patients", EVERYONE, this::searchPatients));
        list.add(new MenuAction("View patient record (read-only)", EVERYONE, this::viewPatient));
        list.add(new MenuAction("Open patient record for editing (lock)", RECORD_EDITORS, this::openForEditing));
        list.add(new MenuAction("Close patient record (release lock)", RECORD_EDITORS, this::closeRecord));
        list.add(new MenuAction("Update patient details", RECORD_EDITORS, this::updatePatient));
        list.add(new MenuAction("Book appointment", FRONT_DESK, this::bookAppointment));
        list.add(new MenuAction("Reschedule appointment", FRONT_DESK, this::rescheduleAppointment));
        list.add(new MenuAction("Change appointment status / cancel", RECORD_EDITORS, this::changeAppointmentStatus));
        list.add(new MenuAction("Send appointment reminder", FRONT_DESK, this::sendReminder));
        list.add(new MenuAction("Appointments for a day", FRONT_DESK, this::appointmentsForDay));
        list.add(new MenuAction("My appointments", SPECIALISTS, this::myAppointments));
        list.add(new MenuAction("Open new case (specialty form)", SPECIALISTS, this::openCase));
        list.add(new MenuAction("My cases", SPECIALISTS, this::myCases));
        list.add(new MenuAction("Record actual cost of a case", SPECIALISTS, this::recordActualCost));
        list.add(new MenuAction("Complete a case", SPECIALISTS, this::completeCase));
        list.add(new MenuAction("Patient financial summary", EnumSet.of(UserRole.RECEPTIONIST, UserRole.FINANCE, UserRole.ADMIN), this::financialSummary));
        list.add(new MenuAction("Set patient budget", MONEY, this::setBudget));
        list.add(new MenuAction("Approve case budget", MONEY, this::approveBudget));
        list.add(new MenuAction("Approve completed case for payment", MONEY, this::approveCase));
        list.add(new MenuAction("Record patient payment", MONEY, this::recordPayment));
        list.add(new MenuAction("Configure specialist payment rule", MONEY, this::configurePaymentRule));
        list.add(new MenuAction("Specialist payment report", MONEY, this::paymentReport));
        list.add(new MenuAction("View audit log", MONEY, this::viewAuditLog));
        list.add(new MenuAction("Export audit log to CSV", MONEY, this::exportAuditLog));
        list.add(new MenuAction("Create user account", EnumSet.of(UserRole.ADMIN), this::createUser));
        list.add(new MenuAction("List user accounts", EnumSet.of(UserRole.ADMIN), this::listUsers));
        return list;
    }

    // ---------------------------------------------------------------- dashboard and patients

    private void dashboard() {
        LocalDate today = LocalDate.now(clock);
        List<Appointment> todays = appointments.findForDay(today);
        out.println("Registered patients:   " + patients.count());
        out.println("Today's appointments:  " + todays.size());
        out.println("Open cases:            " + cases.countOpen());
        out.println("Outstanding payments:  " + Money.format(billing.totalOutstanding()));
        out.println();
        out.println("Today's schedule (" + DATE.format(today) + "):");
        todays.forEach(this::printAppointment);
        List<FinancialSummary> alerts = billing.budgetAlerts();
        out.println();
        out.println(alerts.isEmpty() ? "Budget alerts: none." : "Budget alerts:");
        alerts.forEach(s -> out.println("  !! " + patients.findById(s.patientId()) + ": budget " + Money.format(s.budget())
                + ", estimated " + Money.format(s.totalEstimated()) + ", actual " + Money.format(s.totalActual())));
    }

    private void registerPatient() {
        Patient patient = patients.register(current, ask("First name"), ask("Last name"),
                askDate("Date of birth (dd/MM/yyyy)"), ask("Phone (e.g. +34 600 000 000)"), ask("Email"),
                ask("Address"), ask("Emergency contact"), ask("Medical history / allergies / notes"));
        out.println("Registered " + patient.getFullName() + " with ID " + patient.getId() + ".");
    }

    private void searchPatients() {
        List<Patient> found = patients.search(ask("Name or ID (blank = all)"));
        if (found.isEmpty()) {
            out.println("No patients match.");
        }
        found.forEach(p -> out.printf("  %-9s %-20s born %s  %s%n", p.getId(), p.getFullName(),
                DATE.format(p.getDateOfBirth()), p.getPhone()));
    }

    private void viewPatient() {
        Patient p = patients.findById(ask("Patient ID"));
        Optional<RecordLock> lock = locks.activeLock(p.getId());
        if (lock.isPresent()) {
            boolean mine = lock.get().ownerUsername().equals(current.getUsername());
            out.println(mine ? "[You are editing this record; your lock lasts until " + TIME.format(lock.get().expiry()) + "]"
                    : "[LOCKED: being edited by " + lock.get().ownerName() + " until " + TIME.format(lock.get().expiry())
                    + ". You are viewing it read-only.]");
        }
        out.println(p.getFullName() + " (" + p.getId() + "), registered " + DATE.format(p.getRegistrationDate()));
        out.println("  Born " + DATE.format(p.getDateOfBirth()) + " | " + p.getPhone() + " | " + p.getEmail());
        out.println("  Address: " + p.getAddress() + " | Emergency contact: " + p.getEmergencyContact());
        out.println("  Notes: " + p.getMedicalNotes());
        out.println("Appointments:");
        appointments.findByPatient(p.getId()).forEach(this::printAppointment);
        out.println("Cases:");
        cases.findByPatient(p.getId()).forEach(this::printCase);
        if (current.getRole() == UserRole.FINANCE || current.getRole() == UserRole.ADMIN
                || current.getRole() == UserRole.RECEPTIONIST) {
            printSummary(billing.summary(p.getId()));
        }
    }

    private void openForEditing() {
        RecordLock lock = patients.openForEditing(current, ask("Patient ID"));
        out.println("Record " + lock.patientId() + " is now locked for you until " + TIME.format(lock.expiry())
                + ". Others can still view it read-only. Close it when you are done.");
    }

    private void closeRecord() {
        String id = ask("Patient ID");
        patients.closeRecord(current, id);
        out.println("Record " + id.toUpperCase() + " released.");
    }

    private void updatePatient() {
        Patient p = patients.findById(ask("Patient ID"));
        out.println("Press Enter to keep the current value.");
        patients.updateDetails(current, p.getId(),
                askOr("Phone", p.getPhone()), askOr("Email", p.getEmail()), askOr("Address", p.getAddress()),
                askOr("Emergency contact", p.getEmergencyContact()), askOr("Medical notes", p.getMedicalNotes()));
        out.println("Patient " + p.getId() + " updated.");
    }

    // ---------------------------------------------------------------- appointments

    private void bookAppointment() {
        String patientId = patients.findById(ask("Patient ID")).getId();
        out.println("Specialists:");
        users.findSpecialists().forEach(s -> out.println("  " + s.getUsername() + " - " + s.getFullName()
                + " (" + s.getRole().specialty().map(sp -> sp.getDisplayName()).orElse("") + ")"));
        Appointment a = appointments.book(current, patientId, ask("Specialist username"),
                askDateTime("Date and time (dd/MM/yyyy HH:mm)"), askInt("Duration in minutes"),
                askOr("Appointment type", "Initial consultation"));
        out.println("Booked " + a.getId() + ", status " + a.getStatus() + ".");
    }

    private void rescheduleAppointment() {
        Appointment a = appointments.reschedule(current, ask("Appointment ID"),
                askDateTime("New date and time (dd/MM/yyyy HH:mm)"), askInt("Duration in minutes"));
        out.println(a.getId() + " moved to " + DATE_TIME.format(a.getStart()) + ".");
    }

    private void changeAppointmentStatus() {
        String id = ask("Appointment ID");
        AppointmentStatus status = askChoice("New status", new AppointmentStatus[]{
                AppointmentStatus.CONFIRMED, AppointmentStatus.COMPLETED, AppointmentStatus.MISSED, AppointmentStatus.CANCELLED});
        Appointment a = appointments.changeStatus(current, id, status);
        out.println(a.getId() + " is now " + a.getStatus() + ".");
    }

    private void sendReminder() {
        appointments.sendReminder(ask("Appointment ID"));
    }

    private void appointmentsForDay() {
        String text = ask("Day (dd/MM/yyyy, blank = today)");
        LocalDate day = text.isBlank() ? LocalDate.now(clock) : parseDate(text);
        List<Appointment> list = appointments.findForDay(day);
        if (list.isEmpty()) {
            out.println("No appointments on " + DATE.format(day) + ".");
        }
        list.forEach(this::printAppointment);
    }

    private void myAppointments() {
        appointments.findBySpecialist(current.getUsername()).forEach(this::printAppointment);
    }

    // ---------------------------------------------------------------- cases

    private void openCase() {
        String patientId = patients.findById(ask("Patient ID")).getId();
        LocalDate visit = LocalDate.now(clock);
        String diagnosis = ask("Diagnosis");
        String treatmentType = ask("Treatment type");
        String observations = ask("Clinical observations");
        String plan = ask("Treatment plan");
        ClinicalRecord record;
        if (current.getRole() == UserRole.DENTIST) {
            record = new DentalRecord(visit, diagnosis, treatmentType, observations, plan,
                    parseTeeth(ask("Affected teeth, FDI numbers (e.g. 16, 17)")));
        } else {
            record = new PodiatryRecord(visit, diagnosis, treatmentType, observations, plan,
                    askChoice("Affected foot", PodiatryRecord.Foot.values()),
                    ask("Gait / pressure assessment"), ask("Skin and nail condition"));
        }
        for (String file : ask("Attachments, comma separated (blank = none)").split(",")) {
            if (!file.isBlank()) {
                record.addAttachment(file.trim());
            }
        }
        MedicalCase c = cases.openCase(current, patientId, record, askMoney("Estimated cost (€)"));
        out.println("Opened case " + c.getId() + " for " + patientId + ". Finance must approve a budget before costs are recorded.");
        FinancialSummary summary = billing.summary(patientId);
        if (summary.isEstimateOverBudget()) {
            out.println("!! WARNING: estimates now total " + Money.format(summary.totalEstimated())
                    + ", above the patient's budget of " + Money.format(summary.budget()) + ".");
        }
    }

    private void myCases() {
        List<MedicalCase> mine = cases.findBySpecialist(current.getUsername());
        if (mine.isEmpty()) {
            out.println("You have no cases.");
        }
        mine.forEach(this::printCase);
    }

    private void recordActualCost() {
        MedicalCase c = cases.recordActualCost(current, ask("Case ID"), askMoney("Actual cost (€)"));
        out.println(c.getId() + " actual cost is now " + Money.format(c.getActualCost())
                + " (estimate " + Money.format(c.getEstimatedCost()) + ").");
        FinancialSummary summary = billing.summary(c.getPatientId());
        if (summary.isOverBudget()) {
            out.println("!! WARNING: total costs " + Money.format(summary.totalActual()) + " exceed the patient's budget of "
                    + Money.format(summary.budget()) + ".");
        }
    }

    private void completeCase() {
        MedicalCase c = cases.completeCase(current, ask("Case ID"));
        out.println(c.getId() + " is COMPLETED and waits for finance approval.");
    }

    // ---------------------------------------------------------------- finance

    private void financialSummary() {
        String id = patients.findById(ask("Patient ID")).getId();
        out.printf("  %-9s %-11s %12s %12s%n", "Case", "Department", "Estimated", "Actual");
        cases.findByPatient(id).forEach(c -> out.printf("  %-9s %-11s %12s %12s%n", c.getId(),
                c.getSpecialty().getDisplayName(), Money.format(c.getEstimatedCost()), Money.format(c.getActualCost())));
        printSummary(billing.summary(id));
        billing.paymentsFor(id).forEach(p -> out.println("  Payment " + p.id() + ": " + Money.format(p.amount())
                + " on " + DATE.format(p.date()) + " (recorded by " + p.recordedBy() + ")"));
    }

    private void setBudget() {
        Patient p = billing.setBudget(current, ask("Patient ID"), askMoney("New budget (€)"));
        out.println(p.getFullName() + "'s budget is now " + Money.format(p.getBudget()) + ".");
    }

    private void approveBudget() {
        MedicalCase c = cases.findById(ask("Case ID"));
        out.println("Estimated cost: " + Money.format(c.getEstimatedCost()));
        String text = ask("Budget to approve (€, blank = the estimate)");
        BigDecimal amount = text.isBlank() ? c.getEstimatedCost() : parseMoney(text);
        cases.approveBudget(current, c.getId(), amount);
        out.println("Approved budget for " + c.getId() + ": " + Money.format(amount) + ".");
    }

    private void approveCase() {
        MedicalCase c = cases.approveCase(current, ask("Case ID"));
        out.println(c.getId() + " approved. It now appears in the specialist payment report.");
    }

    private void recordPayment() {
        String id = patients.findById(ask("Patient ID")).getId();
        out.println("Outstanding balance: " + Money.format(billing.summary(id).outstanding()));
        var payment = billing.recordPayment(current, id, askMoney("Amount paid (€)"));
        out.println("Recorded " + payment.id() + ". Outstanding now " + Money.format(billing.summary(id).outstanding()) + ".");
    }

    private void configurePaymentRule() {
        out.println("Current rule: " + payments.getCurrentRule().describe());
        int type = askInt("1 = percentage of actual cost, 2 = fixed fee per case");
        if (type == 1) {
            payments.setRule(current, new PercentageRule(askMoney("Percentage (0-100)")));
        } else if (type == 2) {
            payments.setRule(current, new FixedFeeRule(askMoney("Fixed fee per case (€)")));
        } else {
            throw new InvalidInputException("Choose 1 or 2.");
        }
        out.println("Rule is now: " + payments.getCurrentRule().describe());
    }

    private void paymentReport() {
        List<PaymentLine> lines = payments.paymentReport();
        out.println("Rule: " + payments.getCurrentRule().describe() + " (completed and approved cases only)");
        out.printf("  %-9s %-20s %12s %12s%n", "Case", "Specialist", "Eligible", "Payment");
        BigDecimal eligible = BigDecimal.ZERO;
        BigDecimal total = BigDecimal.ZERO;
        for (PaymentLine line : lines) {
            out.printf("  %-9s %-20s %12s %12s%n", line.caseId(), line.specialistName(),
                    Money.format(line.eligibleAmount()), Money.format(line.payment()));
            eligible = eligible.add(line.eligibleAmount());
            total = total.add(line.payment());
        }
        out.printf("  %-9s %-20s %12s %12s%n", "TOTAL", "", Money.format(eligible), Money.format(total));
    }

    private void viewAuditLog() {
        for (AuditEntry e : audit.findAll()) {
            out.printf("  %s %s %-9s %-16s %-10s %s -> %s%n", e.id(), DATE_TIME.format(e.timestamp()), e.username(),
                    e.action(), e.target(), e.oldValue(), e.newValue());
        }
    }

    private void exportAuditLog() {
        Path written = audit.exportCsv(Path.of(askOr("File name", "audit-log.csv")));
        out.println("Audit log written to " + written);
    }

    // ---------------------------------------------------------------- admin

    private void createUser() {
        User user = users.createUser(current, ask("Username"), ask("Full name"),
                askChoice("Role", UserRole.values()), ask("Password (min 6 characters)"));
        out.println("Created " + user + ".");
    }

    private void listUsers() {
        users.listUsers(current).forEach(u -> out.printf("  %-12s %-22s %s%n", u.getUsername(), u.getFullName(), u.getRole()));
    }

    // ---------------------------------------------------------------- printing

    private void printAppointment(Appointment a) {
        out.printf("  %s  %s-%s  %-20s %-11s %-12s %s%n", a.getId(), DATE_TIME.format(a.getStart()),
                TIME.format(a.getEnd()), patients.findById(a.getPatientId()).getFullName(),
                a.getDepartment().getDisplayName(), a.getStatus(), a.getType());
    }

    private void printCase(MedicalCase c) {
        ClinicalRecord r = c.getRecord();
        out.println("  " + c.getId() + " [" + c.getSpecialty().getDisplayName() + ", " + c.getStatus()
                + (c.isApproved() ? ", APPROVED" : "") + "] patient " + c.getPatientId() + ", specialist " + c.getSpecialistUsername());
        out.println("    Visit " + DATE.format(r.getVisitDate()) + " | Diagnosis: " + r.getDiagnosis()
                + " | Treatment: " + r.getTreatmentType());
        out.println("    " + r.specialtyDetails());
        out.println("    Observations: " + r.getObservations() + " | Plan: " + r.getTreatmentPlan());
        out.println("    Attachments: " + (r.getAttachments().isEmpty() ? "none" : String.join(", ", r.getAttachments())));
        out.println("    Estimated " + Money.format(c.getEstimatedCost()) + " | Approved budget "
                + Money.format(c.getApprovedBudget()) + " | Actual " + Money.format(c.getActualCost()));
    }

    private void printSummary(FinancialSummary s) {
        out.println("Financial summary for " + s.patientId() + ":");
        out.println("  Patient budget:       " + Money.format(s.budget()));
        out.println("  Total estimated:      " + Money.format(s.totalEstimated()));
        out.println("  Total actual costs:   " + Money.format(s.totalActual()));
        out.println("  Remaining budget:     " + Money.format(s.remainingBudget()));
        out.println("  Total amount paid:    " + Money.format(s.totalPaid()));
        out.println("  Outstanding balance:  " + Money.format(s.outstanding()));
        if (s.isOverBudget()) {
            out.println("  !! WARNING: actual costs are over the budget by " + Money.format(s.remainingBudget().negate()) + ".");
        } else if (s.isEstimateOverBudget()) {
            out.println("  !! WARNING: estimated costs are above the budget.");
        }
    }

    private void show(ErrorHandler.ErrorResponse error) {
        out.println("  [ERROR " + error.status() + " " + error.error() + "] " + error.message());
    }

    // ---------------------------------------------------------------- input helpers

    private String ask(String prompt) {
        out.print(prompt + ": ");
        out.flush();
        if (!in.hasNextLine()) {
            throw new EndOfInput();
        }
        return in.nextLine().trim();
    }

    private String askOr(String prompt, String defaultValue) {
        String value = ask(prompt + " [" + defaultValue + "]");
        return value.isBlank() ? defaultValue : value;
    }

    /** Hides the password when run in a real terminal; falls back to plain input in IDEs and scripts. */
    private String askPassword() {
        Console console = System.console();
        if (console != null) {
            char[] chars = console.readPassword("Password: ");
            return chars == null ? "" : new String(chars);
        }
        return ask("Password");
    }

    private LocalDate askDate(String prompt) {
        return parseDate(ask(prompt));
    }

    private LocalDate parseDate(String text) {
        try {
            return LocalDate.parse(text, DATE);
        } catch (DateTimeParseException e) {
            throw new InvalidInputException("'" + text + "' is not a date. Use dd/MM/yyyy, e.g. 20/11/2026.");
        }
    }

    private LocalDateTime askDateTime(String prompt) {
        String text = ask(prompt);
        try {
            return LocalDateTime.parse(text, DATE_TIME);
        } catch (DateTimeParseException e) {
            throw new InvalidInputException("'" + text + "' is not a date and time. Use dd/MM/yyyy HH:mm, e.g. 20/11/2026 10:30.");
        }
    }

    private int askInt(String prompt) {
        String text = ask(prompt);
        try {
            return Integer.parseInt(text);
        } catch (NumberFormatException e) {
            throw new InvalidInputException("'" + text + "' is not a whole number.");
        }
    }

    private BigDecimal askMoney(String prompt) {
        return parseMoney(ask(prompt));
    }

    private BigDecimal parseMoney(String text) {
        try {
            return new BigDecimal(text.replace("€", "").trim());
        } catch (NumberFormatException e) {
            throw new InvalidInputException("'" + text + "' is not an amount. Use digits like 180 or 180.50.");
        }
    }

    private List<Integer> parseTeeth(String text) {
        List<Integer> teeth = new ArrayList<>();
        for (String part : text.split(",")) {
            try {
                teeth.add(Integer.parseInt(part.trim()));
            } catch (NumberFormatException e) {
                throw new InvalidInputException("'" + part.trim() + "' is not a tooth number.");
            }
        }
        return teeth;
    }

    private <E extends Enum<E>> E askChoice(String prompt, E[] options) {
        for (int i = 0; i < options.length; i++) {
            out.println("  " + (i + 1) + ". " + options[i]);
        }
        return parseChoice(ask(prompt), options.length).map(i -> options[i - 1])
                .orElseThrow(() -> new InvalidInputException("Choose a number from 1 to " + options.length + "."));
    }

    private static Optional<Integer> parseChoice(String text, int max) {
        try {
            int n = Integer.parseInt(text);
            return n >= 1 && n <= max ? Optional.of(n) : Optional.empty();
        } catch (NumberFormatException e) {
            return Optional.empty();
        }
    }
}
