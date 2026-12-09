package com.medicalcenter.web;

import com.medicalcenter.app.ErrorHandler;
import com.medicalcenter.model.Appointment;
import com.medicalcenter.model.AppointmentStatus;
import com.medicalcenter.model.CaseStatus;
import com.medicalcenter.model.MedicalCase;
import com.medicalcenter.model.User;
import com.medicalcenter.model.UserRole;
import com.medicalcenter.util.Money;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Function;

/** HTML building blocks: escaping, the page shell, pills, small forms and the day timeline. */
public final class Html {

    static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("EEEE d MMMM yyyy", Locale.ENGLISH);
    static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm");
    static final DateTimeFormatter WHEN = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    private Html() {
    }

    /** Escapes text for HTML, so a patient called <script> is shown, never run. */
    public static String esc(Object value) {
        if (value == null) {
            return "";
        }
        return value.toString().replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
                .replace("\"", "&quot;").replace("'", "&#39;");
    }

    static String money(BigDecimal amount) {
        return esc(Money.format(amount));
    }

    static String mono(String id) {
        return "<span class=\"id\">" + esc(id) + "</span>";
    }

    static String pill(String text, String kind) {
        return "<span class=\"pill pill-" + kind + "\">" + esc(text) + "</span>";
    }

    static String status(AppointmentStatus status) {
        return switch (status) {
            case PENDING -> pill("Not confirmed", "warning");
            case CONFIRMED -> pill("Confirmed", "positive");
            case COMPLETED -> pill("Seen", "neutral");
            case CANCELLED -> pill("Cancelled", "neutral");
            case MISSED -> pill("Did not attend", "negative");
        };
    }

    static String status(MedicalCase c) {
        if (c.getStatus() == CaseStatus.OPEN) {
            return pill("In treatment", "neutral");
        }
        return c.isApproved() ? pill("Approved for pay", "positive") : pill("Awaiting finance", "warning");
    }

    /** A one-button form that POSTs an action and returns to the current page. */
    static String action(String url, String label, String back, String css, String... hidden) {
        StringBuilder fields = new StringBuilder();
        for (int i = 0; i + 1 < hidden.length; i += 2) {
            fields.append(hidden(hidden[i], hidden[i + 1]));
        }
        return "<form class=\"inline\" method=\"post\" action=\"" + esc(url) + "\">" + hidden("back", back) + fields
                + "<button class=\"" + css + "\" type=\"submit\">" + esc(label) + "</button></form>";
    }

    static String hidden(String name, String value) {
        return "<input type=\"hidden\" name=\"" + esc(name) + "\" value=\"" + esc(value) + "\">";
    }

    static String field(String label, String inputHtml) {
        return "<label class=\"field\"><span>" + esc(label) + "</span>" + inputHtml + "</label>";
    }

    static String input(String name, String type, String value, String extra) {
        return "<input name=\"" + name + "\" type=\"" + type + "\" value=\"" + esc(value) + "\" " + extra + ">";
    }

    static String initials(String name) {
        String[] parts = name.replace("Dr. ", "").trim().split("\\s+");
        return (parts[0].substring(0, 1) + (parts.length > 1 ? parts[parts.length - 1].substring(0, 1) : "")).toUpperCase();
    }

    /** Each person keeps one pale tint of their own, so the same person looks the same on every screen. */
    static String avatar(String name) {
        int hue = Math.floorMod(name.hashCode(), 6) * 60;
        return "<span class=\"avatar\" style=\"background:hsl(" + hue + " 45% 90%);color:hsl(" + hue + " 45% 25%)\">"
                + esc(initials(name)) + "</span>";
    }

    // ------------------------------------------------------------------ the shell

    private record Nav(String href, String label, String icon, Set<UserRole> roles) {
    }

    private static final Set<UserRole> ALL = EnumSet.allOf(UserRole.class);
    private static final List<Nav> NAV = List.of(
            new Nav("/", "Today", "M3 5h14v12H3zM3 9h14M7 3v4M13 3v4", ALL),
            new Nav("/patients", "Patients", "M10 10a3.5 3.5 0 1 0 0-7 3.5 3.5 0 0 0 0 7zM3.5 17.5c.8-3.2 3.4-5 6.5-5s5.7 1.8 6.5 5", ALL),
            new Nav("/appointments", "Appointments", "M10 17.5a7.5 7.5 0 1 0 0-15 7.5 7.5 0 0 0 0 15zM10 6v4l2.5 2.5",
                    EnumSet.of(UserRole.RECEPTIONIST, UserRole.ADMIN, UserRole.DENTIST, UserRole.PODIATRIST)),
            new Nav("/cases", "Cases", "M6 3.5h8v14H6zM8 3.5V2.5h4v1M8.5 8h3M8.5 11h3M8.5 14h2", ALL),
            new Nav("/payments", "Specialist pay", "M3 6h14v9H3zM3 9h14M6 12.5h3", EnumSet.of(UserRole.FINANCE, UserRole.ADMIN)),
            new Nav("/audit", "Audit log", "M4 4.5h12M4 8.5h12M4 12.5h8M4 16.5h5", EnumSet.of(UserRole.FINANCE, UserRole.ADMIN)),
            new Nav("/users", "Staff accounts", "M7.5 9a3 3 0 1 0 0-6 3 3 0 0 0 0 6zM2.5 16.5c.6-2.7 2.6-4.2 5-4.2s4.4 1.5 5 4.2M13.5 4a2.6 2.6 0 0 1 0 5M15 12.5c1.3.6 2.2 2 2.5 4",
                    EnumSet.of(UserRole.ADMIN)));

    static final String MARK = "<svg class=\"mark\" viewBox=\"0 0 24 24\" aria-hidden=\"true\"><rect width=\"24\" height=\"24\" rx=\"6\" fill=\"#1b6c80\"/>"
            + "<path d=\"M10 5.5h4v4.5h4.5v4H14v4.5h-4V14H5.5v-4H10z\" fill=\"#fff\"/></svg>";

    private static String icon(String path) {
        return "<svg class=\"icon\" viewBox=\"0 0 20 20\" aria-hidden=\"true\"><path d=\"" + path + "\"/></svg>";
    }

    private static String navLinks(User user, String active) {
        StringBuilder html = new StringBuilder("<nav class=\"nav\" aria-label=\"Main\">");
        for (Nav item : NAV) {
            if (item.roles.contains(user.getRole())) {
                boolean on = item.href.equals(active);
                html.append("<a href=\"").append(item.href).append('"').append(on ? " class=\"on\" aria-current=\"page\"" : "")
                        .append('>').append(icon(item.icon)).append(esc(item.label)).append("</a>");
            }
        }
        return html.append("</nav>").toString();
    }

    private static String roleName(UserRole role) {
        return switch (role) {
            case RECEPTIONIST -> "Front desk";
            case DENTIST -> "Dentistry";
            case PODIATRIST -> "Podiatry";
            case FINANCE -> "Finance";
            case ADMIN -> "Administrator";
        };
    }

    /** The whole page: the tinted frame (sidebar and top bar) and the white sheet with this page's content. */
    static String page(WebServer.Request request, String title, String activeNav, String content) {
        User user = request.user();
        String flash = request.session().takeFlash();
        String flashHtml = flash == null ? "" : "<div class=\"flash" + (request.session().flashIsError ? " flash-error" : "")
                + "\" role=\"status\">" + esc(flash) + "</div>";
        String me = "<div class=\"me\">" + avatar(user.getFullName()) + "<span><strong>" + esc(user.getFullName())
                + "</strong><small>" + esc(roleName(user.getRole())) + "</small></span>"
                + action("/logout", "Log out", "/", "btn-text") + "</div>";
        String brand = "<a class=\"brand\" href=\"/\">" + MARK + "<span><strong>Medical Center</strong><small>Madrid clinic</small></span></a>";
        String today = LocalDate.now().format(DAY);
        return head(title) + "<body><div class=\"frame\">"
                + "<aside class=\"sidebar\">" + brand + navLinks(user, activeNav) + me + "</aside>"
                + "<header class=\"topbar\"><form class=\"search\" action=\"/patients\" role=\"search\">"
                + "<input name=\"q\" type=\"search\" placeholder=\"Find a patient by name or ID\" aria-label=\"Find a patient\"></form>"
                + "<span class=\"today\">" + esc(today) + "</span></header>"
                + "<header class=\"phonebar\">" + brand + "<details class=\"menu\"><summary>Menu</summary>"
                + navLinks(user, activeNav) + me + "</details></header>"
                + "<main class=\"sheet\">" + flashHtml + content + "</main></div></body></html>";
    }

    static String head(String title) {
        return "<!doctype html><html lang=\"en\"><head><meta charset=\"utf-8\">"
                + "<meta name=\"viewport\" content=\"width=device-width, initial-scale=1\">"
                + "<title>" + esc(title) + " · Medical Center</title>"
                + "<link rel=\"stylesheet\" href=\"/static/app.css\"></head>";
    }

    /** Title row: the h1, an optional grey line under it, and the actions on the right. */
    static String titleRow(String h1, String subline, String actions) {
        return "<div class=\"title-row\"><div><h1>" + h1 + "</h1>"
                + (subline.isEmpty() ? "" : "<p class=\"subline\">" + subline + "</p>") + "</div>"
                + "<div class=\"title-actions\">" + actions + "</div></div>";
    }

    static String errorPage(WebServer.Request request, ErrorHandler.ErrorResponse error) {
        String content = titleRow(esc(error.error()), esc(error.message()), "")
                + "<p><a class=\"btn\" href=\"/\">Back to Today</a></p>";
        if (request.user() == null) {
            return head(error.error()) + "<body class=\"bare\"><main class=\"login\">" + content + "</main></body></html>";
        }
        return page(request, error.error(), "", content);
    }

    // ------------------------------------------------------------------ the day timeline ("Chairs today")

    /**
     * One lane per specialist from 08:00 to 18:00, each booking a bar placed by its real start and length.
     * Each status has its own mark: confirmed is a pale teal bar, not yet confirmed a dashed outline,
     * seen a grey bar, did not attend a hatched bar. Cancelled bookings free the slot and are not drawn.
     */
    static String timeline(List<User> specialists, List<Appointment> day, Function<String, String> patientName,
                           LocalDateTime now, LocalDate date) {
        int startHour = 8;
        int endHour = 18;
        int minutes = (endHour - startHour) * 60;
        StringBuilder html = new StringBuilder("<div class=\"timeline\"><div class=\"hours\" aria-hidden=\"true\"><span></span><div>");
        for (int h = startHour; h < endHour; h += 2) {
            html.append("<span style=\"left:").append(pct((h - startHour) * 60, minutes)).append("%\">")
                    .append(String.format("%02d:00", h)).append("</span>");
        }
        html.append("</div></div>");
        for (User specialist : specialists) {
            html.append("<div class=\"lane\"><div class=\"who\">").append(avatar(specialist.getFullName()))
                    .append("<span><strong>").append(esc(specialist.getFullName())).append("</strong><small>")
                    .append(esc(specialist.getRole().specialty().map(s -> s.getDisplayName()).orElse("")))
                    .append("</small></span></div><div class=\"track\">");
            for (int h = startHour + 2; h < endHour; h += 2) {
                html.append("<span class=\"tick\" style=\"left:").append(pct((h - startHour) * 60, minutes)).append("%\"></span>");
            }
            for (Appointment a : day) {
                if (!a.getSpecialistUsername().equals(specialist.getUsername()) || a.getStatus() == AppointmentStatus.CANCELLED) {
                    continue;
                }
                int from = Math.max(0, (a.getStart().getHour() - startHour) * 60 + a.getStart().getMinute());
                int length = Math.min(a.getDurationMinutes(), minutes - from);
                if (length <= 0) {
                    continue;
                }
                String kind = a.getStatus().name().toLowerCase(Locale.ROOT);
                String name = patientName.apply(a.getPatientId());
                // The bar is the booking's true length; its label sits under it, so a short visit is never cut to "0…".
                html.append("<a class=\"bar bar-").append(kind).append("\" href=\"/patients/").append(esc(a.getPatientId()))
                        .append("\" style=\"left:").append(pct(from, minutes)).append("%;width:").append(pct(length, minutes))
                        .append("%\" title=\"").append(esc(TIME.format(a.getStart()) + "–" + TIME.format(a.getEnd()) + " "
                                + name + " · " + a.getType())).append("\"><span class=\"sr\">").append(esc(name)).append("</span></a>")
                        .append("<span class=\"bar-label\" style=\"left:").append(pct(from, minutes)).append("%\">")
                        .append(esc(TIME.format(a.getStart()))).append(" <strong>").append(esc(name)).append("</strong></span>");
            }
            if (now.toLocalDate().equals(date) && now.getHour() >= startHour && now.getHour() < endHour) {
                int at = (now.getHour() - startHour) * 60 + now.getMinute();
                html.append("<span class=\"now\" style=\"left:").append(pct(at, minutes)).append("%\"></span>");
            }
            html.append("</div></div>");
        }
        html.append("</div><ul class=\"legend\">")
                .append("<li><i class=\"bar-confirmed\"></i>Confirmed</li>")
                .append("<li><i class=\"bar-pending\"></i>Not confirmed</li>")
                .append("<li><i class=\"bar-completed\"></i>Seen</li>")
                .append("<li><i class=\"bar-missed\"></i>Did not attend</li>");
        if (now.toLocalDate().equals(date)) {
            html.append("<li><i class=\"now-mark\"></i>Now, ").append(TIME.format(now)).append("</li>");
        }
        return html.append("</ul>").toString();
    }

    private static String pct(int part, int whole) {
        return new BigDecimal(part * 100).divide(BigDecimal.valueOf(whole), 2, RoundingMode.HALF_UP).toPlainString();
    }

    /** A track at the true ratio: what is spent out of a limit. Over the limit, the fill turns to the negative colour. */
    static String track(BigDecimal spent, BigDecimal limit) {
        if (limit.signum() == 0) {
            return "<div class=\"track-bar\"><span style=\"width:0\"></span></div>";
        }
        BigDecimal ratio = spent.multiply(BigDecimal.valueOf(100)).divide(limit, 1, RoundingMode.HALF_UP);
        boolean over = ratio.compareTo(BigDecimal.valueOf(100)) > 0;
        BigDecimal width = ratio.min(BigDecimal.valueOf(100));
        return "<div class=\"track-bar" + (over ? " over" : "") + "\"><span style=\"width:" + width.toPlainString() + "%\"></span></div>";
    }
}
