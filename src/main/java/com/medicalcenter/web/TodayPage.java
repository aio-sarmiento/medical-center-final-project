package com.medicalcenter.web;

import com.medicalcenter.model.Appointment;
import com.medicalcenter.model.AppointmentStatus;
import com.medicalcenter.model.AuditEntry;
import com.medicalcenter.model.CaseStatus;
import com.medicalcenter.model.FinancialSummary;
import com.medicalcenter.model.MedicalCase;
import com.medicalcenter.model.RecordLock;
import com.medicalcenter.model.User;
import com.medicalcenter.model.UserRole;
import com.medicalcenter.web.WebServer.Request;
import com.medicalcenter.web.WebServer.Response;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static com.medicalcenter.web.Html.esc;
import static com.medicalcenter.web.Html.money;

/**
 * The first screen after login. Its question: who is in the chairs today, and is anything blocked
 * (a booking not yet confirmed, a record someone is editing, a patient over budget)?
 */
public class TodayPage {

    private final Clinic clinic;

    public TodayPage(Clinic clinic) {
        this.clinic = clinic;
    }

    public Response show(Request r) {
        return r.user().isSpecialist() ? specialistDay(r) : frontDesk(r);
    }

    private Response frontDesk(Request r) {
        LocalDate today = LocalDate.now(clinic.clock());
        LocalDateTime now = LocalDateTime.now(clinic.clock());
        List<Appointment> day = clinic.appointments().findForDay(today);
        List<Appointment> booked = day.stream().filter(a -> a.getStatus() != AppointmentStatus.CANCELLED).toList();
        long pending = day.stream().filter(a -> a.getStatus() == AppointmentStatus.PENDING).count();
        List<RecordLock> locks = clinic.locks().activeLocks();
        List<FinancialSummary> alerts = clinic.billing().budgetAlerts();

        String finding = pending == 0
                ? "All " + booked.size() + " bookings today are confirmed"
                : pending + " of today's " + booked.size() + " bookings still need confirming";
        String subline = esc(finding) + " · " + money(clinic.billing().totalOutstanding()) + " owed by patients";
        boolean frontDesk = r.user().getRole() == UserRole.RECEPTIONIST || r.user().getRole() == UserRole.ADMIN;
        String actions = frontDesk ? "<a class=\"btn btn-primary\" href=\"/appointments/new\">Book appointment</a>" : "";

        String kpis = "<div class=\"kpis\">"
                + kpi("Bookings today", String.valueOf(booked.size()), "Both chairs, 08:00–18:00")
                + kpi("Not confirmed", String.valueOf(pending), pending == 0 ? "Nothing to chase" : "Confirm or cancel below")
                + kpi("Cases in treatment", String.valueOf(clinic.cases().countOpen()), "Not yet completed")
                + kpi("Owed by patients", Html.money(clinic.billing().totalOutstanding()), "Charges minus payments, all patients")
                + "</div>";

        String chairs = "<section class=\"card\"><div class=\"card-head\"><h2>Chairs today</h2><a href=\"/appointments\">Open the day</a></div>"
                + Html.timeline(clinic.users().findSpecialists(), day, clinic::patientName, now, today) + "</section>";

        String list = "<section class=\"card\"><div class=\"card-head\"><h2>Today's list</h2><span class=\"meta\">"
                + booked.size() + " booked</span></div>" + appointmentTable(day, r, frontDesk) + "</section>";

        String rail = "<aside class=\"rail\">" + locksPanel(locks) + alertsPanel(alerts)
                + (frontDesk ? tomorrowPanel(today.plusDays(1)) : recentChanges()) + "</aside>";

        String content = Html.titleRow("Today", subline, actions) + kpis
                + "<div class=\"with-rail\"><div class=\"stack\">" + chairs + list + "</div>" + rail + "</div>";
        return Response.html(Html.page(r, "Today", "/", content));
    }

    private Response specialistDay(Request r) {
        User me = r.user();
        LocalDate today = LocalDate.now(clinic.clock());
        LocalDateTime now = LocalDateTime.now(clinic.clock());
        List<Appointment> mine = clinic.appointments().findForDay(today).stream()
                .filter(a -> a.getSpecialistUsername().equals(me.getUsername())).toList();
        List<Appointment> booked = mine.stream().filter(a -> a.getStatus().isActive()).toList();
        Optional<Appointment> next = booked.stream().filter(a -> a.getEnd().isAfter(now)).findFirst();
        List<MedicalCase> cases = clinic.cases().findBySpecialist(me.getUsername());
        long open = cases.stream().filter(c -> c.getStatus() == CaseStatus.OPEN).count();
        long awaiting = cases.stream().filter(c -> c.getStatus() == CaseStatus.COMPLETED && !c.isApproved()).count();

        String subline = next.map(a -> "Next: " + esc(clinic.patientName(a.getPatientId())) + " at " + Html.TIME.format(a.getStart())
                + " · " + esc(a.getType())).orElse("No more patients booked today");
        String kpis = "<div class=\"kpis\">"
                + kpi("Patients today", String.valueOf(booked.size()), "Confirmed or not yet confirmed")
                + kpi("Next patient", next.map(a -> Html.TIME.format(a.getStart())).orElse("—"),
                next.map(a -> clinic.patientName(a.getPatientId())).orElse("None left today"))
                + kpi("My cases in treatment", String.valueOf(open), "Record the cost, then complete")
                + kpi("Waiting for finance", String.valueOf(awaiting), "Completed, not yet approved")
                + "</div>";
        String chair = "<section class=\"card\"><div class=\"card-head\"><h2>My chair today</h2></div>"
                + Html.timeline(List.of(me), mine, clinic::patientName, now, today) + "</section>";
        String list = "<section class=\"card\"><div class=\"card-head\"><h2>My appointments</h2><span class=\"meta\">"
                + booked.size() + " to see</span></div>" + appointmentTable(mine, r, false) + "</section>";

        StringBuilder openCases = new StringBuilder("<section><h2 class=\"rail-head\">My cases in treatment</h2><div class=\"card list\">");
        cases.stream().filter(c -> c.getStatus() == CaseStatus.OPEN).limit(5).forEach(c -> openCases.append("<a class=\"row\" href=\"/cases/")
                .append(esc(c.getId())).append("\"><span><strong>").append(esc(clinic.patientName(c.getPatientId())))
                .append("</strong><small>").append(Html.mono(c.getId())).append(" · ").append(esc(c.getRecord().getDiagnosis()))
                .append("</small></span><span class=\"num\">").append(money(c.getActualCost())).append("</span></a>"));
        if (open == 0) {
            openCases.append("<p class=\"empty\">No case in treatment. Open one from a patient's record.</p>");
        }
        openCases.append("<a class=\"btn btn-block\" href=\"/cases\">All my cases</a></div></section>");

        List<RecordLock> myLocks = clinic.locks().activeLocks().stream()
                .filter(l -> l.ownerUsername().equals(me.getUsername())).toList();
        String content = Html.titleRow("Today", subline, "<a class=\"btn btn-primary\" href=\"/cases/new\">Open a case</a>")
                + kpis + "<div class=\"with-rail\"><div class=\"stack\">" + chair + list + "</div><aside class=\"rail\">"
                + openCases + locksPanel(myLocks) + "</aside></div>";
        return Response.html(Html.page(r, "Today", "/", content));
    }

    static String kpi(String label, String value, String caption) {
        return "<div class=\"kpi\"><span class=\"kpi-label\">" + esc(label) + "</span><span class=\"kpi-value num\">"
                + value + "</span><span class=\"kpi-caption\">" + esc(caption) + "</span></div>";
    }

    /** The day's bookings with the next job on each row: confirm, remind, or mark as seen. */
    private String appointmentTable(List<Appointment> day, Request r, boolean frontDesk) {
        if (day.isEmpty()) {
            return "<p class=\"empty\">No appointments booked for today.</p>";
        }
        StringBuilder rows = new StringBuilder("<div class=\"table-wrap\"><table><thead><tr><th>Time</th><th>Patient</th>"
                + "<th>Specialist</th><th>Visit</th><th>Status</th><th class=\"actions\"><span class=\"sr\">Actions</span></th></tr></thead><tbody>");
        for (Appointment a : day) {
            String act = "";
            if (a.getStatus().isActive()) {
                String url = "/appointments/" + a.getId();
                if (frontDesk) {
                    act = (a.getStatus() == AppointmentStatus.PENDING
                            ? Html.action(url + "/status", "Confirm", "/", "btn btn-small", "status", "CONFIRMED") : "")
                            + Html.action(url + "/remind", "Remind", "/", "btn-text");
                } else {
                    act = Html.action(url + "/status", "Mark seen", "/", "btn btn-small", "status", "COMPLETED")
                            + Html.action(url + "/status", "Did not attend", "/", "btn-text", "status", "MISSED");
                }
            }
            rows.append("<tr><td class=\"num\">").append(Html.TIME.format(a.getStart())).append("–").append(Html.TIME.format(a.getEnd()))
                    .append("</td><td><a href=\"/patients/").append(esc(a.getPatientId())).append("\">")
                    .append(esc(clinic.patientName(a.getPatientId()))).append("</a></td><td>")
                    .append(esc(clinic.staffName(a.getSpecialistUsername()))).append("</td><td class=\"wrap\">").append(esc(a.getType()))
                    .append("</td><td>").append(Html.status(a.getStatus())).append("</td><td class=\"actions\">").append(act)
                    .append("</td></tr>");
        }
        return rows.append("</tbody></table></div>").toString();
    }

    private String locksPanel(List<RecordLock> locks) {
        StringBuilder html = new StringBuilder("<section><h2 class=\"rail-head\">Records being edited</h2><div class=\"card list\">");
        if (locks.isEmpty()) {
            html.append("<p class=\"empty\">Nobody is editing a patient record right now.</p>");
        }
        for (RecordLock lock : locks) {
            html.append("<a class=\"row\" href=\"/patients/").append(esc(lock.patientId())).append("\"><span><strong>")
                    .append(esc(clinic.patientName(lock.patientId()))).append("</strong><small>")
                    .append(esc(lock.ownerName())).append(" until ").append(Html.TIME.format(lock.expiry()))
                    .append("</small></span>").append(Html.pill("Locked", "warning")).append("</a>");
        }
        return html.append("</div></section>").toString();
    }

    private String alertsPanel(List<FinancialSummary> alerts) {
        StringBuilder html = new StringBuilder("<section><h2 class=\"rail-head\">Budget alerts</h2><div class=\"card list\">");
        if (alerts.isEmpty()) {
            html.append("<p class=\"empty\">No patient is over budget.</p>");
        }
        for (FinancialSummary s : alerts) {
            String what = s.isOverBudget() ? "Costs " + money(s.totalActual()) : "Estimates " + money(s.totalEstimated());
            html.append("<a class=\"row\" href=\"/patients/").append(esc(s.patientId())).append("\"><span><strong>")
                    .append(esc(clinic.patientName(s.patientId()))).append("</strong><small>").append(what)
                    .append(" against a budget of ").append(money(s.budget())).append("</small></span>")
                    .append(Html.pill(s.isOverBudget() ? "Over budget" : "Estimate over", s.isOverBudget() ? "negative" : "warning"))
                    .append("</a>");
        }
        return html.append("</div></section>").toString();
    }

    /** Reminders go out the day before (Appendix B), so tomorrow's bookings sit here with their Remind button. */
    private String tomorrowPanel(LocalDate tomorrow) {
        List<Appointment> list = clinic.appointments().findForDay(tomorrow).stream().filter(a -> a.getStatus().isActive()).toList();
        StringBuilder html = new StringBuilder("<section><h2 class=\"rail-head\">Tomorrow, remind the night before</h2><div class=\"card list\">");
        if (list.isEmpty()) {
            html.append("<p class=\"empty\">Nothing booked for tomorrow yet.</p>");
        }
        for (Appointment a : list) {
            html.append("<div class=\"row\"><span><strong>").append(Html.TIME.format(a.getStart())).append(' ')
                    .append(esc(clinic.patientName(a.getPatientId()))).append("</strong><small>")
                    .append(esc(clinic.staffName(a.getSpecialistUsername()))).append(" · ").append(esc(a.getType()))
                    .append("</small></span>").append(Html.action("/appointments/" + a.getId() + "/remind", "Remind", "/", "btn btn-small"))
                    .append("</div>");
        }
        return html.append("<a class=\"btn btn-block\" href=\"/appointments?day=").append(tomorrow).append("\">Open tomorrow</a></div></section>").toString();
    }

    private String recentChanges() {
        List<AuditEntry> all = clinic.audit().findAll();
        StringBuilder html = new StringBuilder("<section><h2 class=\"rail-head\">Recent changes</h2><div class=\"card list\">");
        for (int i = all.size() - 1; i >= Math.max(0, all.size() - 4); i--) {
            AuditEntry e = all.get(i);
            html.append("<div class=\"row\"><span><strong>").append(esc(FinancePages.actionName(e.action()))).append(" · ")
                    .append(Html.mono(e.target())).append("</strong><small>").append(esc(e.username())).append(", ")
                    .append(Html.TIME.format(e.timestamp())).append(" · ").append(esc(e.newValue())).append("</small></span></div>");
        }
        return html.append("<a class=\"btn btn-block\" href=\"/audit\">View all ").append(all.size()).append(" changes</a></div></section>").toString();
    }
}
