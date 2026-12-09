package com.medicalcenter.web;

import com.medicalcenter.exception.InvalidInputException;
import com.medicalcenter.model.Appointment;
import com.medicalcenter.model.CaseStatus;
import com.medicalcenter.model.FinancialSummary;
import com.medicalcenter.model.MedicalCase;
import com.medicalcenter.model.Patient;
import com.medicalcenter.model.PatientPayment;
import com.medicalcenter.model.RecordLock;
import com.medicalcenter.model.User;
import com.medicalcenter.model.UserRole;
import com.medicalcenter.web.WebServer.Request;
import com.medicalcenter.web.WebServer.Response;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static com.medicalcenter.web.Html.esc;
import static com.medicalcenter.web.Html.money;

/** Patient list, registration and the shared patient record (with its edit lock). */
public class PatientPages {

    private static final Set<UserRole> EDITORS = EnumSet.of(UserRole.RECEPTIONIST, UserRole.DENTIST, UserRole.PODIATRIST, UserRole.ADMIN);
    private static final Set<UserRole> SEES_MONEY = EnumSet.of(UserRole.RECEPTIONIST, UserRole.FINANCE, UserRole.ADMIN);

    private final Clinic clinic;

    public PatientPages(Clinic clinic) {
        this.clinic = clinic;
    }

    public Response list(Request r) {
        String q = r.param("q");
        List<Patient> found = clinic.patients().search(q);
        boolean canRegister = r.user().getRole() == UserRole.RECEPTIONIST || r.user().getRole() == UserRole.ADMIN;
        StringBuilder rows = new StringBuilder();
        for (Patient p : found) {
            long inTreatment = clinic.cases().findByPatient(p.getId()).stream().filter(c -> c.getStatus() == CaseStatus.OPEN).count();
            Optional<RecordLock> lock = clinic.locks().activeLock(p.getId());
            rows.append("<tr><td>").append(Html.mono(p.getId())).append("</td><td><a class=\"person\" href=\"/patients/")
                    .append(esc(p.getId())).append("\">").append(Html.avatar(p.getFullName())).append("<span><strong>")
                    .append(esc(p.getFullName())).append("</strong><small>Born ").append(Html.DATE.format(p.getDateOfBirth()))
                    .append("</small></span></a></td><td>").append(esc(p.getPhone())).append("</td><td class=\"num\" data-label=\"Cases in treatment\">")
                    .append(inTreatment).append("</td><td class=\"num\" data-label=\"Owes\">").append(money(clinic.billing().summary(p.getId()).outstanding()))
                    .append("</td><td>").append(lock.map(l -> Html.pill("Edited by " + l.ownerName(), "warning"))
                            .orElse("<span class=\"dash\">—</span>")).append("</td></tr>");
        }
        String table = found.isEmpty()
                ? "<p class=\"empty\">No patient matches “" + esc(q) + "”.</p>"
                : "<div class=\"table-wrap\"><table><thead><tr><th>ID</th><th>Patient</th><th>Phone</th>"
                + "<th class=\"num\">Cases in treatment</th><th class=\"num\">Owes</th><th>Record</th></tr></thead><tbody>"
                + rows + "</tbody></table></div>";
        String toolbar = "<div class=\"toolbar\"><form action=\"/patients\" class=\"search-inline\" role=\"search\">"
                + "<input name=\"q\" type=\"search\" value=\"" + esc(q) + "\" placeholder=\"Name or ID\" aria-label=\"Search patients\">"
                + "<button class=\"btn\" type=\"submit\">Search</button></form><span class=\"meta\">"
                + found.size() + (found.size() == 1 ? " patient" : " patients") + "</span></div>";
        String content = Html.titleRow("Patients", q.isEmpty() ? "Everyone registered at the clinic" : "Matching “" + esc(q) + "”",
                canRegister ? "<a class=\"btn btn-primary\" href=\"/patients/new\">Register patient</a>" : "")
                + toolbar + table;
        return Response.html(Html.page(r, "Patients", "/patients", content));
    }

    public Response newForm(Request r) {
        String form = "<form class=\"card form\" method=\"post\" action=\"/patients\">" + Html.hidden("back", "/patients/new")
                + "<div class=\"fields\">"
                + Html.field("First name", Html.input("firstName", "text", "", "required autocomplete=\"off\""))
                + Html.field("Last name", Html.input("lastName", "text", "", "required autocomplete=\"off\""))
                + Html.field("Date of birth", Html.input("dateOfBirth", "date", "", "required"))
                + Html.field("Phone", Html.input("phone", "tel", "", "required placeholder=\"+34 600 000 000\""))
                + Html.field("Email", Html.input("email", "email", "", "required"))
                + Html.field("Address", Html.input("address", "text", "", ""))
                + Html.field("Emergency contact", Html.input("emergencyContact", "text", "", ""))
                + "</div>" + Html.field("Medical history, allergies, notes", "<textarea name=\"notes\" rows=\"3\"></textarea>")
                + "<div class=\"form-actions\"><a class=\"btn-text\" href=\"/patients\">Cancel</a>"
                + "<button class=\"btn btn-primary\" type=\"submit\">Register patient</button></div></form>";
        List<Patient> all = clinic.patients().search("");
        StringBuilder recent = new StringBuilder("<section><h2 class=\"rail-head\">Already registered</h2><div class=\"card list\">");
        for (int i = all.size() - 1; i >= Math.max(0, all.size() - 5); i--) {
            Patient p = all.get(i);
            recent.append("<a class=\"row\" href=\"/patients/").append(esc(p.getId())).append("\"><span><strong>").append(esc(p.getFullName()))
                    .append("</strong><small>Born ").append(Html.DATE.format(p.getDateOfBirth())).append("</small></span>")
                    .append(Html.mono(p.getId())).append("</a>");
        }
        recent.append("<p class=\"hint\">The same name and date of birth cannot be registered twice.</p></div></section>");
        String content = Html.titleRow("Register a patient", "The record gets the next free ID, such as PAT-0004.", "")
                + "<div class=\"with-rail\"><div class=\"stack\">" + form + "</div><aside class=\"rail\">" + recent + "</aside></div>";
        return Response.html(Html.page(r, "Register a patient", "/patients", content));
    }

    public Response register(Request r) {
        Patient p = clinic.patients().register(r.user(), r.param("firstName"), r.param("lastName"), date(r.param("dateOfBirth")),
                r.param("phone"), r.param("email"), r.param("address"), r.param("emergencyContact"), r.param("notes"));
        r.session().flash("Registered " + p.getFullName() + " as " + p.getId() + ".");
        return Response.redirect("/patients/" + p.getId());
    }

    public Response show(Request r) {
        Patient p = clinic.patients().findById(r.group(1));
        User me = r.user();
        String back = "/patients/" + p.getId();
        Optional<RecordLock> lock = clinic.locks().activeLock(p.getId());
        boolean mine = lock.isPresent() && lock.get().ownerUsername().equals(me.getUsername());

        String actions = "";
        String notice = "";
        if (EDITORS.contains(me.getRole())) {
            if (mine) {
                actions = "<span class=\"meta\">You are editing until " + Html.TIME.format(lock.get().expiry()) + "</span>"
                        + Html.action(back + "/close", "Close record", back, "btn");
            } else if (lock.isEmpty()) {
                actions = Html.action(back + "/open", "Open for editing", back, "btn");
            }
        }
        if (lock.isPresent() && !mine) {
            notice = "<div class=\"notice\" role=\"status\">This record is being edited by " + esc(lock.get().ownerName())
                    + " until " + Html.TIME.format(lock.get().expiry()) + ". You can read it; changes are refused until it is closed or the lock expires."
                    + (me.getRole() == UserRole.ADMIN ? " " + Html.action(back + "/close", "Release the lock", back, "btn-text") : "")
                    + "</div>";
        }
        if (me.isSpecialist()) {
            actions += "<a class=\"btn btn-primary\" href=\"/cases/new?patient=" + esc(p.getId()) + "\">Open a case</a>";
        } else if (me.getRole() == UserRole.RECEPTIONIST || me.getRole() == UserRole.ADMIN) {
            actions += "<a class=\"btn btn-primary\" href=\"/appointments/new?patient=" + esc(p.getId()) + "\">Book appointment</a>";
        }

        String h1 = "<a class=\"crumb\" href=\"/patients\">Patients</a> <span class=\"crumb-sep\">/</span> " + esc(p.getFullName())
                ;
        String details = mine ? editForm(p, back) : "<dl class=\"kv\">"
                + kv("Born", Html.DATE.format(p.getDateOfBirth()))
                + kv("Phone", esc(p.getPhone())) + kv("Email", esc(p.getEmail()))
                + kv("Address", orDash(p.getAddress())) + kv("Emergency contact", orDash(p.getEmergencyContact()))
                + kv("Notes", orDash(p.getMedicalNotes())) + kv("Registered", Html.DATE.format(p.getRegistrationDate())) + "</dl>";
        String main = "<section class=\"card\"><div class=\"card-head\"><h2>Details</h2>"
                + (mine ? "" : EDITORS.contains(me.getRole()) && lock.isEmpty() ? "<span class=\"meta\">Open for editing to change</span>" : "")
                + "</div>" + details + "</section>" + casesCard(p) + appointmentsCard(p);
        String rail = SEES_MONEY.contains(me.getRole()) ? moneyRail(p, me, back) : "";
        String content = Html.titleRow(h1, Html.mono(p.getId()) + " · registered " + Html.DATE.format(p.getRegistrationDate()), actions) + notice
                + (rail.isEmpty() ? "<div class=\"stack\">" + main + "</div>"
                : "<div class=\"with-rail\"><div class=\"stack\">" + main + "</div><aside class=\"rail\">" + rail + "</aside></div>");
        return Response.html(Html.page(r, p.getFullName(), "/patients", content));
    }

    private static String editForm(Patient p, String back) {
        return "<form class=\"form\" method=\"post\" action=\"" + back + "/update\">" + Html.hidden("back", back)
                + "<div class=\"fields\">"
                + Html.field("Phone", Html.input("phone", "tel", p.getPhone(), "required"))
                + Html.field("Email", Html.input("email", "email", p.getEmail(), "required"))
                + Html.field("Address", Html.input("address", "text", p.getAddress(), ""))
                + Html.field("Emergency contact", Html.input("emergencyContact", "text", p.getEmergencyContact(), ""))
                + "</div>" + Html.field("Notes", "<textarea name=\"notes\" rows=\"3\">" + esc(p.getMedicalNotes()) + "</textarea>")
                + "<div class=\"form-actions\"><button class=\"btn btn-primary\" type=\"submit\">Save details</button></div></form>";
    }

    private String casesCard(Patient p) {
        List<MedicalCase> cases = clinic.cases().findByPatient(p.getId());
        StringBuilder html = new StringBuilder("<section class=\"card\"><div class=\"card-head\"><h2>Cases</h2><span class=\"meta\">")
                .append(cases.size()).append(cases.size() == 1 ? " case" : " cases").append("</span></div>");
        if (cases.isEmpty()) {
            return html.append("<p class=\"empty\">No cases yet. A dentist or podiatrist opens one from this record.</p></section>").toString();
        }
        html.append("<div class=\"table-wrap\"><table><thead><tr><th>Case</th><th>Diagnosis</th><th>Specialist</th>"
                + "<th class=\"num\">Estimate</th><th class=\"num\">Actual</th><th>Status</th></tr></thead><tbody>");
        for (MedicalCase c : cases) {
            html.append("<tr><td><a href=\"/cases/").append(esc(c.getId())).append("\">").append(Html.mono(c.getId()))
                    .append("</a></td><td>").append(esc(c.getRecord().getDiagnosis())).append("<small class=\"sub\">")
                    .append(esc(c.getSpecialty().getDisplayName())).append("</small></td><td>")
                    .append(esc(clinic.staffName(c.getSpecialistUsername()))).append("</td><td class=\"num\" data-label=\"Estimate\">")
                    .append(money(c.getEstimatedCost())).append("</td><td class=\"num\" data-label=\"Actual\">").append(money(c.getActualCost()))
                    .append("</td><td>").append(Html.status(c)).append("</td></tr>");
        }
        return html.append("</tbody></table></div></section>").toString();
    }

    private String appointmentsCard(Patient p) {
        List<Appointment> list = clinic.appointments().findByPatient(p.getId());
        StringBuilder html = new StringBuilder("<section class=\"card\"><div class=\"card-head\"><h2>Appointments</h2><span class=\"meta\">")
                .append(list.size()).append(list.size() == 1 ? " booking" : " bookings").append("</span></div>");
        if (list.isEmpty()) {
            return html.append("<p class=\"empty\">No appointments booked.</p></section>").toString();
        }
        html.append("<div class=\"table-wrap\"><table><thead><tr><th>When</th><th>Specialist</th><th>Visit</th><th>Status</th></tr></thead><tbody>");
        for (Appointment a : list) {
            html.append("<tr><td class=\"num\">").append(Html.WHEN.format(a.getStart())).append("</td><td>")
                    .append(esc(clinic.staffName(a.getSpecialistUsername()))).append("<small class=\"sub\">")
                    .append(esc(a.getDepartment().getDisplayName())).append("</small></td><td>").append(esc(a.getType()))
                    .append("</td><td>").append(Html.status(a.getStatus())).append("</td></tr>");
        }
        return html.append("</tbody></table></div></section>").toString();
    }

    /** Budget, charges and payments (Appendix E), with finance's two actions. */
    private String moneyRail(Patient p, User me, String back) {
        FinancialSummary s = clinic.billing().summary(p.getId());
        String warning = s.isOverBudget()
                ? "<p class=\"warn-line\">Costs are " + money(s.remainingBudget().negate()) + " over the budget.</p>"
                : s.isEstimateOverBudget() ? "<p class=\"warn-line\">Estimates are above the budget.</p>" : "";
        StringBuilder html = new StringBuilder("<section><h2 class=\"rail-head\">Money</h2><div class=\"card\">")
                .append("<div class=\"lead-figure\"><span class=\"kpi-label\">Outstanding balance</span><span class=\"kpi-value num\">")
                .append(money(s.outstanding())).append("</span><span class=\"kpi-caption\">Charged ").append(money(s.totalActual()))
                .append(", paid ").append(money(s.totalPaid())).append("</span></div>")
                .append(Html.track(s.totalActual(), s.budget()))
                .append("<p class=\"track-caption\"><span>").append(money(s.totalActual())).append(" charged</span><span>of ")
                .append(money(s.budget())).append(" budget</span></p>").append(warning)
                .append("<dl class=\"kv kv-tight\">")
                .append(kv("Budget", money(s.budget()))).append(kv("Total estimated", money(s.totalEstimated())))
                .append(kv("Total charged", money(s.totalActual()))).append(kv("Remaining budget", money(s.remainingBudget())))
                .append(kv("Paid", money(s.totalPaid()))).append("</dl>");
        if (me.getRole() == UserRole.FINANCE || me.getRole() == UserRole.ADMIN) {
            html.append("<form class=\"form form-row\" method=\"post\" action=\"").append(back).append("/budget\">")
                    .append(Html.hidden("back", back))
                    .append(Html.field("Patient budget (€)", Html.input("amount", "number", s.budget().toPlainString(), "min=\"0\" step=\"0.01\" required")))
                    .append("<button class=\"btn\" type=\"submit\">Set budget</button></form>")
                    .append("<form class=\"form form-row\" method=\"post\" action=\"").append(back).append("/payment\">")
                    .append(Html.hidden("back", back))
                    .append(Html.field("Payment received (€)", Html.input("amount", "number", "", "min=\"0.01\" step=\"0.01\" required")))
                    .append("<button class=\"btn btn-primary\" type=\"submit\">Record payment</button></form>");
        }
        html.append("</div></section>");
        List<PatientPayment> payments = clinic.billing().paymentsFor(p.getId());
        html.append("<section><h2 class=\"rail-head\">Payments</h2><div class=\"card list\">");
        if (payments.isEmpty()) {
            html.append("<p class=\"empty\">No payments recorded.</p>");
        }
        for (PatientPayment pay : payments) {
            html.append("<div class=\"row\"><span><strong>").append(Html.mono(pay.id())).append("</strong><small>")
                    .append(Html.DATE.format(pay.date())).append(", recorded by ").append(esc(pay.recordedBy()))
                    .append("</small></span><span class=\"num\">").append(money(pay.amount())).append("</span></div>");
        }
        return html.append("</div></section>").toString();
    }

    public Response open(Request r) {
        RecordLock lock = clinic.patients().openForEditing(r.user(), r.group(1));
        r.session().flash("The record is yours to edit until " + Html.TIME.format(lock.expiry()) + ". Others can still read it.");
        return Response.redirect("/patients/" + lock.patientId());
    }

    public Response close(Request r) {
        clinic.patients().closeRecord(r.user(), r.group(1));
        r.session().flash("Record closed. Others can edit it now.");
        return Response.redirect("/patients/" + r.group(1));
    }

    public Response update(Request r) {
        Patient p = clinic.patients().updateDetails(r.user(), r.group(1), r.param("phone"), r.param("email"),
                r.param("address"), r.param("emergencyContact"), r.param("notes"));
        r.session().flash("Saved " + p.getFullName() + "'s details.");
        return Response.redirect("/patients/" + p.getId());
    }

    public Response setBudget(Request r) {
        Patient p = clinic.billing().setBudget(r.user(), r.group(1), amount(r.param("amount")));
        r.session().flash(p.getFullName() + "'s budget is now " + Html.money(p.getBudget()) + ".");
        return Response.redirect("/patients/" + p.getId());
    }

    public Response recordPayment(Request r) {
        PatientPayment pay = clinic.billing().recordPayment(r.user(), r.group(1), amount(r.param("amount")));
        r.session().flash("Recorded " + pay.id() + ": " + Html.money(pay.amount()) + ". Outstanding now "
                + Html.money(clinic.billing().summary(pay.patientId()).outstanding()) + ".");
        return Response.redirect("/patients/" + pay.patientId());
    }

    static String kv(String label, String valueHtml) {
        return "<dt>" + esc(label) + "</dt><dd>" + valueHtml + "</dd>";
    }

    static String orDash(String text) {
        return text == null || text.isBlank() ? "<span class=\"dash\">—</span>" : esc(text);
    }

    static LocalDate date(String text) {
        try {
            return LocalDate.parse(text);
        } catch (DateTimeParseException e) {
            throw new InvalidInputException("'" + text + "' is not a date.");
        }
    }

    static BigDecimal amount(String text) {
        try {
            return new BigDecimal(text.replace("€", "").trim());
        } catch (NumberFormatException e) {
            throw new InvalidInputException("'" + text + "' is not an amount. Use digits like 180 or 180.50.");
        }
    }
}
