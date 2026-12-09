package com.medicalcenter.web;

import com.medicalcenter.app.DataLoader;
import com.medicalcenter.exception.InvalidInputException;
import com.medicalcenter.model.User;
import com.medicalcenter.model.UserRole;
import com.medicalcenter.web.WebServer.Request;
import com.medicalcenter.web.WebServer.Response;

import static com.medicalcenter.web.Html.esc;

/** Log in, log out, and the administrator's staff accounts. */
public class AccountPages {

    private final Clinic clinic;
    private final WebServer server;

    public AccountPages(Clinic clinic, WebServer server) {
        this.clinic = clinic;
        this.server = server;
    }

    public Response loginForm(Request r) {
        if (r.user() != null) {
            return Response.redirect("/");
        }
        String flash = r.session().takeFlash();
        String error = flash == null ? "" : "<div class=\"flash flash-error\" role=\"alert\">" + esc(flash) + "</div>";
        String samples = "<table class=\"samples\"><thead><tr><th>Username</th><th>Role</th></tr></thead><tbody>"
                + sample("reception", "Front desk") + sample("drbrown", "Dentist") + sample("drwilson", "Podiatrist")
                + sample("finance", "Finance") + sample("admin", "Administrator")
                + "</tbody></table><p class=\"hint\">Sample accounts, password <strong>" + DataLoader.DEMO_PASSWORD + "</strong>.</p>";
        String page = Html.head("Log in") + "<body class=\"bare\"><main class=\"login\">"
                + "<div class=\"login-brand\">" + Html.MARK + "<span><strong>Medical Center</strong><small>Madrid clinic</small></span></div>"
                + "<h1>Log in</h1>" + error
                + "<form class=\"form\" method=\"post\" action=\"/login\">" + Html.hidden("back", "/login")
                + Html.field("Username", Html.input("username", "text", "", "required autocomplete=\"username\" autofocus"))
                + Html.field("Password", Html.input("password", "password", "", "required autocomplete=\"current-password\""))
                + "<button class=\"btn btn-primary btn-block\" type=\"submit\">Log in</button></form>" + samples
                + "</main></body></html>";
        return Response.html(page);
    }

    private static String sample(String username, String role) {
        return "<tr><td class=\"id\">" + username + "</td><td>" + role + "</td></tr>";
    }

    public Response login(Request r) {
        User user = clinic.users().login(r.param("username"), r.form().getOrDefault("password", ""));
        server.login(r.session(), user);
        return Response.redirect("/");
    }

    public Response logout(Request r) {
        server.logout(r.session());
        return Response.redirect("/login");
    }

    public Response users(Request r) {
        StringBuilder rows = new StringBuilder();
        for (User u : clinic.users().listUsers(r.user())) {
            rows.append("<tr><td><span class=\"person\">").append(Html.avatar(u.getFullName())).append("<span><strong>")
                    .append(esc(u.getFullName())).append("</strong></span></span></td><td class=\"id\">").append(esc(u.getUsername()))
                    .append("</td><td>").append(esc(roleLabel(u.getRole()))).append("</td></tr>");
        }
        StringBuilder roles = new StringBuilder("<select name=\"role\">");
        for (UserRole role : UserRole.values()) {
            roles.append("<option value=\"").append(role).append("\">").append(esc(roleLabel(role))).append("</option>");
        }
        String form = "<section><h2 class=\"rail-head\">Add a staff account</h2><form class=\"card form\" method=\"post\" action=\"/users\">"
                + Html.hidden("back", "/users")
                + Html.field("Full name", Html.input("fullName", "text", "", "required"))
                + Html.field("Username", Html.input("username", "text", "", "required autocomplete=\"off\""))
                + Html.field("Role", roles + "</select>")
                + Html.field("Password (at least 6 characters)", Html.input("password", "password", "", "required minlength=\"6\" autocomplete=\"new-password\""))
                + "<button class=\"btn btn-primary\" type=\"submit\">Add account</button>"
                + "<p class=\"hint\">The password is stored only as a salted hash.</p></form></section>";
        String table = "<section class=\"card\"><div class=\"card-head\"><h2>Staff</h2></div><div class=\"table-wrap\"><table><thead><tr>"
                + "<th>Name</th><th>Username</th><th>Role</th></tr></thead><tbody>" + rows + "</tbody></table></div></section>";
        String content = Html.titleRow("Staff accounts", "Who can log in, and what each role may do", "")
                + "<div class=\"with-rail\"><div class=\"stack\">" + table + "</div><aside class=\"rail\">" + form + "</aside></div>";
        return Response.html(Html.page(r, "Staff accounts", "/users", content));
    }

    public Response createUser(Request r) {
        UserRole role;
        try {
            role = UserRole.valueOf(r.param("role"));
        } catch (IllegalArgumentException e) {
            throw new InvalidInputException("Choose a role.");
        }
        User user = clinic.users().createUser(r.user(), r.param("username"), r.param("fullName"), role,
                r.form().getOrDefault("password", ""));
        r.session().flash("Added " + user.getFullName() + " (" + user.getUsername() + ").");
        return Response.redirect("/users");
    }

    static String roleLabel(UserRole role) {
        return switch (role) {
            case RECEPTIONIST -> "Receptionist";
            case DENTIST -> "Dentist";
            case PODIATRIST -> "Podiatrist";
            case FINANCE -> "Finance";
            case ADMIN -> "System administrator";
        };
    }
}
