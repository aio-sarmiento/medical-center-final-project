package com.medicalcenter.web;

import com.medicalcenter.exception.InvalidInputException;
import com.medicalcenter.model.AuditEntry;
import com.medicalcenter.model.CaseStatus;
import com.medicalcenter.model.ClinicalRecord;
import com.medicalcenter.model.DentalRecord;
import com.medicalcenter.model.MedicalCase;
import com.medicalcenter.model.Patient;
import com.medicalcenter.model.PodiatryRecord;
import com.medicalcenter.model.User;
import com.medicalcenter.model.UserRole;
import com.medicalcenter.web.WebServer.Request;
import com.medicalcenter.web.WebServer.Response;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

import static com.medicalcenter.web.Html.esc;
import static com.medicalcenter.web.Html.money;
import static com.medicalcenter.web.PatientPages.kv;
import static com.medicalcenter.web.PatientPages.orDash;

/** Cases: the list by stage, the specialty form that opens one, and one case with the next step for each role. */
public class CasePages {

    private record Tab(String key, String label, Predicate<MedicalCase> test) {
    }

    private static final List<Tab> TABS = List.of(
            new Tab("treatment", "In treatment", c -> c.getStatus() == CaseStatus.OPEN),
            new Tab("finance", "Awaiting finance", c -> c.getStatus() == CaseStatus.COMPLETED && !c.isApproved()),
            new Tab("approved", "Approved for pay", MedicalCase::isEligibleForPayment),
            new Tab("all", "All", c -> true));

    private final Clinic clinic;

    public CasePages(Clinic clinic) {
        this.clinic = clinic;
    }

    public Response list(Request r) {
        User me = r.user();
        List<MedicalCase> scope = me.isSpecialist() ? clinic.cases().findBySpecialist(me.getUsername())
                : clinic.patients().search("").stream().flatMap(p -> clinic.cases().findByPatient(p.getId()).stream()).toList();
        Tab tab = TABS.stream().filter(t -> t.key.equals(r.param("tab"))).findFirst().orElse(TABS.get(3));

        StringBuilder tabs = new StringBuilder("<nav class=\"tabs\" aria-label=\"Case stage\">");
        for (Tab t : TABS) {
            long count = scope.stream().filter(t.test).count();
            tabs.append("<a href=\"/cases?tab=").append(t.key).append('"').append(t == tab ? " class=\"on\" aria-current=\"page\"" : "")
                    .append('>').append(esc(t.label)).append(" <span class=\"count\">").append(count).append("</span></a>");
        }
        tabs.append("</nav>");

        List<MedicalCase> shown = scope.stream().filter(tab.test).toList();
        StringBuilder rows = new StringBuilder();
        for (MedicalCase c : shown) {
            rows.append("<tr><td><a href=\"/cases/").append(esc(c.getId())).append("\">").append(Html.mono(c.getId()))
                    .append("</a></td><td><a href=\"/patients/").append(esc(c.getPatientId())).append("\">")
                    .append(esc(clinic.patientName(c.getPatientId()))).append("</a><small class=\"sub\">")
                    .append(esc(c.getRecord().getDiagnosis())).append("</small></td><td>")
                    .append(esc(clinic.staffName(c.getSpecialistUsername()))).append("<small class=\"sub\">")
                    .append(esc(c.getSpecialty().getDisplayName())).append("</small></td><td class=\"num\" data-label=\"Estimate\">")
                    .append(money(c.getEstimatedCost())).append("</td><td class=\"num\" data-label=\"Approved\">").append(money(c.getApprovedBudget()))
                    .append("</td><td class=\"num\" data-label=\"Actual\">").append(money(c.getActualCost())).append("</td><td>")
                    .append(Html.status(c)).append("</td></tr>");
        }
        String table = shown.isEmpty() ? "<p class=\"empty\">No cases at this stage.</p>"
                : "<div class=\"table-wrap\"><table><thead><tr><th>Case</th><th>Patient</th><th>Specialist</th>"
                + "<th class=\"num\">Estimate</th><th class=\"num\">Approved budget</th><th class=\"num\">Actual</th>"
                + "<th>Stage</th></tr></thead><tbody>" + rows + "</tbody></table></div>";
        String actions = me.isSpecialist() ? "<a class=\"btn btn-primary\" href=\"/cases/new\">Open a case</a>" : "";
        String content = Html.titleRow("Cases", me.isSpecialist() ? "Your " + esc(me.getRole().specialty().get().getDisplayName().toLowerCase())
                + " cases" : "Every case, dentistry and podiatry", actions) + tabs
                + "<div class=\"toolbar\"><span class=\"meta\">" + shown.size() + (shown.size() == 1 ? " case" : " cases") + "</span></div>" + table;
        return Response.html(Html.page(r, "Cases", "/cases", content));
    }

    /** The form follows the specialist's specialty: teeth for a dentist, foot and gait for a podiatrist. */
    public Response newForm(Request r) {
        r.requireRole("open clinical cases", UserRole.DENTIST, UserRole.PODIATRIST);
        boolean dentist = r.user().getRole() == UserRole.DENTIST;
        String chosen = r.param("patient");
        StringBuilder patients = new StringBuilder("<select name=\"patientId\" required><option value=\"\">Choose a patient</option>");
        for (Patient p : clinic.patients().search("")) {
            patients.append("<option value=\"").append(esc(p.getId())).append('"').append(p.getId().equals(chosen) ? " selected" : "")
                    .append('>').append(esc(p.getFullName())).append(" · ").append(esc(p.getId())).append("</option>");
        }
        String specialty = dentist
                ? Html.field("Affected teeth (FDI numbers)", Html.input("teeth", "text", "", "required placeholder=\"16, 17\""))
                : Html.field("Affected foot", "<select name=\"foot\"><option value=\"RIGHT\">Right</option>"
                + "<option value=\"LEFT\">Left</option><option value=\"BOTH\">Both</option></select>")
                + Html.field("Gait and pressure", Html.input("gait", "text", "", ""))
                + Html.field("Skin and nails", Html.input("skin", "text", "", ""));
        String form = "<form class=\"card form\" method=\"post\" action=\"/cases\">"
                + Html.hidden("back", "/cases/new" + (chosen.isEmpty() ? "" : "?patient=" + chosen))
                + "<div class=\"fields\">" + Html.field("Patient", patients + "</select>")
                + Html.field("Diagnosis", Html.input("diagnosis", "text", "", "required"))
                + Html.field("Treatment type", Html.input("treatmentType", "text", "", "required"))
                + specialty
                + Html.field("Estimated cost (€)", Html.input("estimate", "number", "", "min=\"0\" step=\"0.01\" required"))
                + Html.field("Attachments (file names, comma separated)", Html.input("attachments", "text", "", "placeholder=\"xray-26.png\""))
                + "</div>"
                + Html.field("Clinical observations", "<textarea name=\"observations\" rows=\"2\"></textarea>")
                + Html.field("Treatment plan", "<textarea name=\"plan\" rows=\"2\" required></textarea>")
                + "<p class=\"hint\">The patient's record must not be open by someone else. Finance approves a budget before you record costs.</p>"
                + "<div class=\"form-actions\"><a class=\"btn-text\" href=\"/cases\">Cancel</a>"
                + "<button class=\"btn btn-primary\" type=\"submit\">Open case</button></div></form>";
        StringBuilder mine = new StringBuilder("<section><h2 class=\"rail-head\">Your cases in treatment</h2><div class=\"card list\">");
        List<MedicalCase> open = clinic.cases().findBySpecialist(r.user().getUsername()).stream()
                .filter(c -> c.getStatus() == CaseStatus.OPEN).toList();
        if (open.isEmpty()) {
            mine.append("<p class=\"empty\">None at the moment.</p>");
        }
        for (MedicalCase c : open) {
            mine.append("<a class=\"row\" href=\"/cases/").append(esc(c.getId())).append("\"><span><strong>")
                    .append(esc(clinic.patientName(c.getPatientId()))).append("</strong><small>").append(esc(c.getRecord().getDiagnosis()))
                    .append("</small></span>").append(Html.mono(c.getId())).append("</a>");
        }
        mine.append("</div></section>");
        String content = Html.titleRow(dentist ? "Open a dental case" : "Open a podiatry case",
                "Visit date " + Html.DATE.format(LocalDate.now(clinic.clock())), "")
                + "<div class=\"with-rail\"><div class=\"stack\">" + form + "</div><aside class=\"rail\">" + mine + "</aside></div>";
        return Response.html(Html.page(r, "Open a case", "/cases", content));
    }

    public Response open(Request r) {
        LocalDate visit = LocalDate.now(clinic.clock());
        ClinicalRecord record = r.user().getRole() == UserRole.DENTIST
                ? new DentalRecord(visit, r.param("diagnosis"), r.param("treatmentType"), r.param("observations"),
                r.param("plan"), teeth(r.param("teeth")))
                : new PodiatryRecord(visit, r.param("diagnosis"), r.param("treatmentType"), r.param("observations"),
                r.param("plan"), foot(r.param("foot")), r.param("gait"), r.param("skin"));
        for (String file : r.param("attachments").split(",")) {
            if (!file.isBlank()) {
                record.addAttachment(file.trim());
            }
        }
        MedicalCase c = clinic.cases().openCase(r.user(), r.param("patientId"), record, PatientPages.amount(r.param("estimate")));
        r.session().flash("Opened " + c.getId() + " for " + clinic.patientName(c.getPatientId())
                + ". Finance approves a budget before costs are recorded.");
        return Response.redirect("/cases/" + c.getId());
    }

    public Response show(Request r) {
        MedicalCase c = clinic.cases().findById(r.group(1));
        User me = r.user();
        String back = "/cases/" + c.getId();
        ClinicalRecord rec = c.getRecord();

        String specialtyRows = rec instanceof DentalRecord d
                ? kv("Affected teeth", esc(d.getAffectedTeeth().stream().map(String::valueOf).reduce((a, b) -> a + ", " + b).orElse("")))
                : rec instanceof PodiatryRecord p ? kv("Affected foot", esc(p.getAffectedFoot().name().charAt(0)
                + p.getAffectedFoot().name().substring(1).toLowerCase())) + kv("Gait and pressure", orDash(p.getGaitAssessment()))
                + kv("Skin and nails", orDash(p.getSkinAndNails())) : "";
        String record = "<section class=\"card\"><div class=\"card-head\"><h2>Clinical record</h2><span class=\"meta\">"
                + esc(c.getSpecialty().getDisplayName()) + " form</span></div><dl class=\"kv\">"
                + kv("Visit", Html.DATE.format(rec.getVisitDate())) + kv("Diagnosis", esc(rec.getDiagnosis()))
                + kv("Treatment", esc(rec.getTreatmentType())) + specialtyRows
                + kv("Observations", orDash(rec.getObservations())) + kv("Plan", esc(rec.getTreatmentPlan()))
                + kv("Attachments", rec.getAttachments().isEmpty() ? "<span class=\"dash\">—</span>"
                : esc(String.join(", ", rec.getAttachments()))) + "</dl></section>";

        StringBuilder history = new StringBuilder("<section class=\"card\"><div class=\"card-head\"><h2>History</h2></div>");
        List<AuditEntry> entries = new ArrayList<>(clinic.audit().findAll().stream().filter(e -> e.target().equals(c.getId())).toList());
        history.append("<div class=\"table-wrap\"><table><thead><tr><th>When</th><th>Who</th><th>Change</th><th>From</th><th>To</th></tr></thead><tbody>");
        for (AuditEntry e : entries) {
            history.append("<tr><td class=\"num\">").append(Html.WHEN.format(e.timestamp())).append("</td><td>").append(esc(e.username()))
                    .append("</td><td>").append(esc(FinancePages.actionName(e.action()))).append("</td><td>").append(esc(e.oldValue()))
                    .append("</td><td>").append(esc(e.newValue())).append("</td></tr>");
        }
        history.append("</tbody></table></div></section>");

        String rail = "<section><h2 class=\"rail-head\">Cost</h2><div class=\"card\">"
                + "<div class=\"lead-figure\"><span class=\"kpi-label\">Actual cost</span><span class=\"kpi-value num\">"
                + money(c.getActualCost()) + "</span><span class=\"kpi-caption\">of " + money(c.getApprovedBudget()) + " approved, estimate "
                + money(c.getEstimatedCost()) + "</span></div>" + Html.track(c.getActualCost(), c.getApprovedBudget())
                + nextStep(c, me, back) + "</div></section>";

        String h1 = "<a class=\"crumb\" href=\"/cases\">Cases</a> <span class=\"crumb-sep\">/</span> " + Html.mono(c.getId())
                + " " + Html.status(c);
        String subline = "<a href=\"/patients/" + esc(c.getPatientId()) + "\">" + esc(clinic.patientName(c.getPatientId()))
                + "</a> · " + esc(clinic.staffName(c.getSpecialistUsername())) + " · " + esc(c.getSpecialty().getDisplayName());
        String content = Html.titleRow(h1, subline, "") + "<div class=\"with-rail\"><div class=\"stack\">" + record + history
                + "</div><aside class=\"rail\">" + rail + "</aside></div>";
        return Response.html(Html.page(r, c.getId(), "/cases", content));
    }

    /** Only the step this user can take now is shown; the services check it again. */
    private String nextStep(MedicalCase c, User me, String back) {
        boolean finance = me.getRole() == UserRole.FINANCE || me.getRole() == UserRole.ADMIN;
        boolean responsible = c.getSpecialistUsername().equals(me.getUsername());
        StringBuilder html = new StringBuilder();
        if (c.getStatus() == CaseStatus.OPEN && finance) {
            html.append("<form class=\"form form-row\" method=\"post\" action=\"").append(back).append("/budget\">").append(Html.hidden("back", back))
                    .append(Html.field("Approved budget (€)", Html.input("amount", "number", c.getEstimatedCost().toPlainString(), "min=\"0\" step=\"0.01\" required")))
                    .append("<button class=\"btn btn-primary\" type=\"submit\">Approve budget</button></form>");
        }
        if (c.getStatus() == CaseStatus.OPEN && responsible) {
            html.append("<form class=\"form form-row\" method=\"post\" action=\"").append(back).append("/cost\">").append(Html.hidden("back", back))
                    .append(Html.field("Actual cost (€)", Html.input("amount", "number", c.getActualCost().signum() == 0 ? "" : c.getActualCost().toPlainString(),
                            "min=\"0\" step=\"0.01\" required")))
                    .append("<button class=\"btn\" type=\"submit\">Record cost</button></form>")
                    .append(Html.action(back + "/complete", "Complete case", back, "btn btn-primary btn-block"));
        }
        if (c.getStatus() == CaseStatus.COMPLETED && !c.isApproved() && finance) {
            html.append(Html.action(back + "/approve", "Approve for payment", back, "btn btn-primary btn-block"));
        }
        if (c.isEligibleForPayment()) {
            html.append("<p class=\"pay-line\">Pays ").append(esc(clinic.staffName(c.getSpecialistUsername()))).append(' ')
                    .append(money(clinic.payments().calculatePayment(c.getId()))).append(" under the rule ")
                    .append(esc(clinic.payments().getCurrentRule().describe())).append(".</p>");
        }
        if (html.isEmpty()) {
            html.append("<p class=\"hint\">").append(c.getStatus() == CaseStatus.OPEN
                    ? "In treatment with " + esc(clinic.staffName(c.getSpecialistUsername())) + "."
                    : "Completed; waiting for finance to approve it.").append("</p>");
        }
        return html.toString();
    }

    public Response approveBudget(Request r) {
        MedicalCase c = clinic.cases().approveBudget(r.user(), r.group(1), PatientPages.amount(r.param("amount")));
        r.session().flash("Approved a budget of " + Html.money(c.getApprovedBudget()) + " for " + c.getId() + ".");
        return Response.redirect("/cases/" + c.getId());
    }

    public Response recordCost(Request r) {
        MedicalCase c = clinic.cases().recordActualCost(r.user(), r.group(1), PatientPages.amount(r.param("amount")));
        r.session().flash(c.getId() + " actual cost is now " + Html.money(c.getActualCost()) + ".");
        return Response.redirect("/cases/" + c.getId());
    }

    public Response complete(Request r) {
        MedicalCase c = clinic.cases().completeCase(r.user(), r.group(1));
        r.session().flash(c.getId() + " is completed and waits for finance approval.");
        return Response.redirect("/cases/" + c.getId());
    }

    public Response approve(Request r) {
        MedicalCase c = clinic.cases().approveCase(r.user(), r.group(1));
        r.session().flash(c.getId() + " is approved and now appears in the specialist pay report.");
        return Response.redirect(WebServer.safeBack(r.param("back"), "/cases/" + c.getId()));
    }

    private static List<Integer> teeth(String text) {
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

    private static PodiatryRecord.Foot foot(String text) {
        try {
            return PodiatryRecord.Foot.valueOf(text);
        } catch (IllegalArgumentException e) {
            throw new InvalidInputException("Choose the left foot, the right foot or both.");
        }
    }
}
