package com.medicalcenter.web;

import com.medicalcenter.exception.InvalidInputException;
import com.medicalcenter.model.Appointment;
import com.medicalcenter.model.AppointmentStatus;
import com.medicalcenter.model.Patient;
import com.medicalcenter.model.User;
import com.medicalcenter.model.UserRole;
import com.medicalcenter.web.WebServer.Request;
import com.medicalcenter.web.WebServer.Response;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.util.List;

import static com.medicalcenter.web.Html.esc;

/** One day of bookings for both chairs, and the booking form. */
public class AppointmentPages {

    private final Clinic clinic;

    public AppointmentPages(Clinic clinic) {
        this.clinic = clinic;
    }

    public Response day(Request r) {
        r.requireRole("view the appointment book", UserRole.RECEPTIONIST, UserRole.ADMIN, UserRole.DENTIST, UserRole.PODIATRIST);
        LocalDate day = r.param("day").isEmpty() ? LocalDate.now(clinic.clock()) : PatientPages.date(r.param("day"));
        User me = r.user();
        List<Appointment> all = clinic.appointments().findForDay(day).stream()
                .filter(a -> !me.isSpecialist() || a.getSpecialistUsername().equals(me.getUsername())).toList();
        long booked = all.stream().filter(a -> a.getStatus() != AppointmentStatus.CANCELLED).count();
        long pending = all.stream().filter(a -> a.getStatus() == AppointmentStatus.PENDING).count();
        boolean frontDesk = !me.isSpecialist();
        String back = "/appointments?day=" + day;

        String dayNav = "<div class=\"toolbar\"><div class=\"day-nav\"><a class=\"btn\" href=\"/appointments?day=" + day.minusDays(1)
                + "\" aria-label=\"Previous day\">←</a><form action=\"/appointments\"><input type=\"date\" name=\"day\" value=\"" + day
                + "\" aria-label=\"Day\" onchange=\"this.form.submit()\"><noscript><button class=\"btn\">Go</button></noscript></form>"
                + "<a class=\"btn\" href=\"/appointments?day=" + day.plusDays(1) + "\" aria-label=\"Next day\">→</a>"
                + (day.equals(LocalDate.now(clinic.clock())) ? "" : "<a class=\"btn-text\" href=\"/appointments\">Today</a>")
                + "</div><span class=\"meta\">" + booked + " booked · " + pending + " not confirmed</span></div>";

        List<User> lanes = me.isSpecialist() ? List.of(me) : clinic.users().findSpecialists();
        String chairs = "<section class=\"card\"><div class=\"card-head\"><h2>Chairs</h2></div>"
                + Html.timeline(lanes, all, clinic::patientName, LocalDateTime.now(clinic.clock()), day) + "</section>";

        StringBuilder rows = new StringBuilder();
        for (Appointment a : all) {
            String url = "/appointments/" + a.getId();
            String act = "";
            if (a.getStatus().isActive()) {
                act = "<form class=\"inline status-form\" method=\"post\" action=\"" + url + "/status\">" + Html.hidden("back", back)
                        + "<select name=\"status\" aria-label=\"New status for " + esc(a.getId()) + "\">"
                        + option(AppointmentStatus.CONFIRMED, "Confirmed") + option(AppointmentStatus.COMPLETED, "Seen")
                        + option(AppointmentStatus.MISSED, "Did not attend") + option(AppointmentStatus.CANCELLED, "Cancelled")
                        + "</select><button class=\"btn btn-small\" type=\"submit\">Set</button></form>";
                if (frontDesk) {
                    act += Html.action(url + "/remind", "Remind", back, "btn-text")
                            + "<details class=\"move\"><summary class=\"btn-text\">Move</summary><form method=\"post\" action=\"" + url
                            + "/reschedule\">" + Html.hidden("back", back)
                            + Html.input("start", "datetime-local", a.getStart().toString(), "required aria-label=\"New start\"")
                            + Html.input("minutes", "number", String.valueOf(a.getDurationMinutes()), "min=\"5\" max=\"480\" required aria-label=\"Minutes\"")
                            + "<button class=\"btn btn-small\" type=\"submit\">Move</button></form></details>";
                }
            }
            rows.append("<tr><td>").append(Html.mono(a.getId())).append("</td><td class=\"num\">")
                    .append(Html.TIME.format(a.getStart())).append("–").append(Html.TIME.format(a.getEnd()))
                    .append("</td><td><a href=\"/patients/").append(esc(a.getPatientId())).append("\">")
                    .append(esc(clinic.patientName(a.getPatientId()))).append("</a></td><td>")
                    .append(esc(clinic.staffName(a.getSpecialistUsername()))).append("<small class=\"sub\">")
                    .append(esc(a.getDepartment().getDisplayName())).append("</small></td><td>").append(esc(a.getType()))
                    .append("</td><td>").append(Html.status(a.getStatus())).append("</td><td class=\"actions\">").append(act)
                    .append("</td></tr>");
        }
        String table = all.isEmpty() ? "<p class=\"empty\">Nothing booked on " + esc(Html.DAY.format(day)) + ".</p>"
                : "<div class=\"table-wrap\"><table><thead><tr><th>ID</th><th>Time</th><th>Patient</th><th>Specialist</th>"
                + "<th>Visit</th><th>Status</th><th class=\"actions\"><span class=\"sr\">Actions</span></th></tr></thead><tbody>"
                + rows + "</tbody></table></div>";
        String list = "<section class=\"card\"><div class=\"card-head\"><h2>Bookings</h2></div>" + table + "</section>";

        String actions = frontDesk ? "<a class=\"btn btn-primary\" href=\"/appointments/new?day=" + day + "\">Book appointment</a>" : "";
        String content = Html.titleRow("Appointments", esc(Html.DAY.format(day)), actions) + dayNav
                + "<div class=\"stack\">" + chairs + list + "</div>";
        return Response.html(Html.page(r, "Appointments", "/appointments", content));
    }

    private static String option(AppointmentStatus status, String label) {
        return "<option value=\"" + status + "\">" + esc(label) + "</option>";
    }

    public Response newForm(Request r) {
        r.requireRole("book appointments", UserRole.RECEPTIONIST, UserRole.ADMIN);
        String chosen = r.param("patient");
        LocalDate day = r.param("day").isEmpty() ? LocalDate.now(clinic.clock()).plusDays(1) : PatientPages.date(r.param("day"));
        StringBuilder patients = new StringBuilder("<select name=\"patientId\" required><option value=\"\">Choose a patient</option>");
        for (Patient p : clinic.patients().search("")) {
            patients.append("<option value=\"").append(esc(p.getId())).append('"').append(p.getId().equals(chosen) ? " selected" : "")
                    .append('>').append(esc(p.getFullName())).append(" · ").append(esc(p.getId())).append("</option>");
        }
        StringBuilder specialists = new StringBuilder("<select name=\"specialist\" required>");
        for (User s : clinic.users().findSpecialists()) {
            specialists.append("<option value=\"").append(esc(s.getUsername())).append("\">").append(esc(s.getFullName()))
                    .append(" · ").append(esc(s.getRole().specialty().map(sp -> sp.getDisplayName()).orElse(""))).append("</option>");
        }
        String form = "<form class=\"card form\" method=\"post\" action=\"/appointments\">"
                + Html.hidden("back", "/appointments/new" + (chosen.isEmpty() ? "" : "?patient=" + chosen))
                + "<div class=\"fields\">"
                + Html.field("Patient", patients + "</select>")
                + Html.field("Specialist", specialists + "</select>")
                + Html.field("Date and time", Html.input("start", "datetime-local", day.atTime(10, 0).toString(), "required step=\"300\""))
                + Html.field("Length in minutes", Html.input("minutes", "number", "45", "min=\"5\" max=\"480\" step=\"5\" required"))
                + Html.field("Visit type", Html.input("type", "text", "Initial consultation", "required"))
                + "</div><p class=\"hint\">A slot that overlaps the specialist's confirmed or unconfirmed bookings is refused.</p>"
                + "<div class=\"form-actions\"><a class=\"btn-text\" href=\"/appointments\">Cancel</a>"
                + "<button class=\"btn btn-primary\" type=\"submit\">Book</button></div></form>";
        String booked = "<section class=\"card\"><div class=\"card-head\"><h2>Already booked on " + esc(Html.DAY.format(day))
                + "</h2><a href=\"/appointments/new?day=" + day.plusDays(1) + (chosen.isEmpty() ? "" : "&patient=" + esc(chosen))
                + "\">Next day</a></div>" + Html.timeline(clinic.users().findSpecialists(), clinic.appointments().findForDay(day),
                clinic::patientName, LocalDateTime.now(clinic.clock()), day) + "</section>";
        String content = Html.titleRow("Book an appointment", "New bookings start as not confirmed.", "")
                + "<div class=\"stack\">" + form + booked + "</div>";
        return Response.html(Html.page(r, "Book an appointment", "/appointments", content));
    }

    public Response book(Request r) {
        Appointment a = clinic.appointments().book(r.user(), r.param("patientId"), r.param("specialist"),
                dateTime(r.param("start")), minutes(r.param("minutes")), r.param("type"));
        r.session().flash("Booked " + a.getId() + ": " + clinic.patientName(a.getPatientId()) + " with "
                + clinic.staffName(a.getSpecialistUsername()) + ", " + Html.WHEN.format(a.getStart()) + ".");
        return Response.redirect("/appointments?day=" + a.getStart().toLocalDate());
    }

    public Response changeStatus(Request r) {
        AppointmentStatus status;
        try {
            status = AppointmentStatus.valueOf(r.param("status"));
        } catch (IllegalArgumentException e) {
            throw new InvalidInputException("Unknown status '" + r.param("status") + "'.");
        }
        Appointment a = clinic.appointments().changeStatus(r.user(), r.group(1), status);
        r.session().flash(a.getId() + " (" + clinic.patientName(a.getPatientId()) + ") is now " + label(status) + ".");
        return Response.redirect(WebServer.safeBack(r.param("back"), "/appointments"));
    }

    public Response remind(Request r) {
        String message = clinic.appointments().sendReminder(r.group(1));
        r.session().flash("Reminder sent: " + message);
        return Response.redirect(WebServer.safeBack(r.param("back"), "/appointments"));
    }

    public Response reschedule(Request r) {
        Appointment a = clinic.appointments().reschedule(r.user(), r.group(1), dateTime(r.param("start")), minutes(r.param("minutes")));
        r.session().flash("Moved " + a.getId() + " to " + Html.WHEN.format(a.getStart()) + ".");
        return Response.redirect("/appointments?day=" + a.getStart().toLocalDate());
    }

    private static String label(AppointmentStatus status) {
        return switch (status) {
            case PENDING -> "not confirmed";
            case CONFIRMED -> "confirmed";
            case COMPLETED -> "seen";
            case CANCELLED -> "cancelled";
            case MISSED -> "marked as did not attend";
        };
    }

    private static LocalDateTime dateTime(String text) {
        try {
            return LocalDateTime.parse(text);
        } catch (DateTimeParseException e) {
            throw new InvalidInputException("'" + text + "' is not a date and time.");
        }
    }

    private static int minutes(String text) {
        try {
            return Integer.parseInt(text);
        } catch (NumberFormatException e) {
            throw new InvalidInputException("'" + text + "' is not a number of minutes.");
        }
    }
}
