package com.medicalcenter.web;

import com.medicalcenter.exception.ExportFailedException;
import com.medicalcenter.exception.InvalidInputException;
import com.medicalcenter.model.AuditEntry;
import com.medicalcenter.model.CaseStatus;
import com.medicalcenter.model.MedicalCase;
import com.medicalcenter.model.PaymentLine;
import com.medicalcenter.model.UserRole;
import com.medicalcenter.service.FixedFeeRule;
import com.medicalcenter.service.PercentageRule;
import com.medicalcenter.web.WebServer.Request;
import com.medicalcenter.web.WebServer.Response;

import java.io.IOException;
import java.io.StringWriter;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static com.medicalcenter.web.Html.esc;
import static com.medicalcenter.web.Html.money;

/** Specialist pay (Appendix F) and the audit log. Finance and administrators only. */
public class FinancePages {

    private final Clinic clinic;

    public FinancePages(Clinic clinic) {
        this.clinic = clinic;
    }

    public Response payments(Request r) {
        r.requireRole("see specialist pay", UserRole.FINANCE, UserRole.ADMIN);
        List<PaymentLine> lines = clinic.payments().paymentReport();
        BigDecimal eligible = lines.stream().map(PaymentLine::eligibleAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal total = lines.stream().map(PaymentLine::payment).reduce(BigDecimal.ZERO, BigDecimal::add);
        Map<String, BigDecimal> bySpecialist = new LinkedHashMap<>();
        lines.forEach(l -> bySpecialist.merge(l.specialistName(), l.payment(), BigDecimal::add));
        String rule = clinic.payments().getCurrentRule().describe();

        StringBuilder bars = new StringBuilder("<section class=\"card\"><div class=\"card-head\"><h2>Due by specialist</h2><span class=\"meta\">")
                .append(esc(rule)).append("</span></div><ul class=\"barlist\">");
        BigDecimal max = bySpecialist.values().stream().max(BigDecimal::compareTo).orElse(BigDecimal.ONE);
        for (Map.Entry<String, BigDecimal> e : bySpecialist.entrySet()) {
            BigDecimal width = e.getValue().multiply(BigDecimal.valueOf(88)).divide(max.signum() == 0 ? BigDecimal.ONE : max, 1, RoundingMode.HALF_UP);
            bars.append("<li><span class=\"barlist-label\">").append(Html.avatar(e.getKey())).append(esc(e.getKey()))
                    .append("</span><span class=\"barlist-track\"><span class=\"barlist-fill\" style=\"width:").append(width.toPlainString())
                    .append("%\"></span><span class=\"num\">").append(money(e.getValue())).append("</span></span></li>");
        }
        if (bySpecialist.isEmpty()) {
            bars.append("<li class=\"empty\">No case is approved for payment yet.</li>");
        }
        bars.append("</ul></section>");

        StringBuilder rows = new StringBuilder();
        for (PaymentLine l : lines) {
            rows.append("<tr><td><a href=\"/cases/").append(esc(l.caseId())).append("\">").append(Html.mono(l.caseId()))
                    .append("</a></td><td>").append(esc(l.specialistName())).append("</td><td class=\"num\" data-label=\"Eligible\">")
                    .append(money(l.eligibleAmount())).append("</td><td class=\"num\" data-label=\"Payment\">").append(money(l.payment())).append("</td></tr>");
        }
        String table = "<section class=\"card\"><div class=\"card-head\"><h2>Cases paid</h2><span class=\"meta\">Completed and approved only</span></div>"
                + "<div class=\"table-wrap\"><table><thead><tr><th>Case</th><th>Specialist</th><th class=\"num\">Eligible actual cost</th>"
                + "<th class=\"num\">Payment</th></tr></thead><tbody>" + rows + "</tbody><tfoot><tr><td>Total</td><td></td><td class=\"num\">"
                + money(eligible) + "</td><td class=\"num\">" + money(total) + "</td></tr></tfoot></table></div></section>";

        String ruleForm = "<section><h2 class=\"rail-head\">Payment rule</h2><div class=\"card\"><p class=\"rule-now\">"
                + esc(rule.substring(0, 1).toUpperCase() + rule.substring(1)) + "</p>"
                + "<form class=\"form\" method=\"post\" action=\"/payments/rule\">" + Html.hidden("back", "/payments")
                + Html.field("Rule", "<select name=\"kind\"><option value=\"percentage\">Percentage of actual cost</option>"
                + "<option value=\"fixed\">Fixed fee per case</option></select>")
                + Html.field("Value (% or €)", Html.input("value", "number", "60", "min=\"0\" step=\"0.01\" required"))
                + "<button class=\"btn\" type=\"submit\">Change rule</button><p class=\"hint\">Every change is written to the audit log.</p></form></div></section>";

        List<MedicalCase> waiting = clinic.patients().search("").stream()
                .flatMap(p -> clinic.cases().findByPatient(p.getId()).stream())
                .filter(c -> c.getStatus() == CaseStatus.COMPLETED && !c.isApproved()).toList();
        StringBuilder queue = new StringBuilder("<section><h2 class=\"rail-head\">Waiting for approval</h2><div class=\"card list\">");
        if (waiting.isEmpty()) {
            queue.append("<p class=\"empty\">No completed case is waiting.</p>");
        }
        for (MedicalCase c : waiting) {
            queue.append("<div class=\"row\"><span><strong><a href=\"/cases/").append(esc(c.getId())).append("\">")
                    .append(Html.mono(c.getId())).append("</a> ").append(esc(clinic.patientName(c.getPatientId())))
                    .append("</strong><small>").append(esc(clinic.staffName(c.getSpecialistUsername()))).append(", actual ")
                    .append(money(c.getActualCost())).append("</small></span>")
                    .append(Html.action("/cases/" + c.getId() + "/approve", "Approve", "/payments", "btn btn-small")).append("</div>");
        }
        queue.append("</div></section>");

        String subline = money(total) + " due to " + bySpecialist.size() + (bySpecialist.size() == 1 ? " specialist" : " specialists")
                + " for " + lines.size() + (lines.size() == 1 ? " approved case" : " approved cases");
        String content = Html.titleRow("Specialist pay", subline, "") + "<div class=\"with-rail\"><div class=\"stack\">" + bars + table
                + "</div><aside class=\"rail\">" + queue + ruleForm + "</aside></div>";
        return Response.html(Html.page(r, "Specialist pay", "/payments", content));
    }

    public Response setRule(Request r) {
        BigDecimal value = PatientPages.amount(r.param("value"));
        switch (r.param("kind")) {
            case "percentage" -> clinic.payments().setRule(r.user(), new PercentageRule(value));
            case "fixed" -> clinic.payments().setRule(r.user(), new FixedFeeRule(value));
            default -> throw new InvalidInputException("Choose a percentage or a fixed fee.");
        }
        r.session().flash("Specialists are now paid " + clinic.payments().getCurrentRule().describe() + ".");
        return Response.redirect("/payments");
    }

    public Response audit(Request r) {
        r.requireRole("read the audit log", UserRole.FINANCE, UserRole.ADMIN);
        String q = r.param("q").toUpperCase();
        List<AuditEntry> all = clinic.audit().findAll();
        StringBuilder rows = new StringBuilder();
        int shown = 0;
        for (int i = all.size() - 1; i >= 0; i--) {
            AuditEntry e = all.get(i);
            if (!q.isEmpty() && !e.target().toUpperCase().contains(q)) {
                continue;
            }
            shown++;
            String link = e.target().startsWith("PAT") ? "/patients/" : e.target().matches("(DEN|POD)-\\d+") ? "/cases/" : null;
            rows.append("<tr><td>").append(Html.mono(e.id())).append("</td><td class=\"num\">").append(Html.WHEN.format(e.timestamp()))
                    .append("</td><td>").append(esc(e.username())).append("</td><td>").append(esc(actionName(e.action())))
                    .append("</td><td>").append(link == null ? esc(e.target()) : "<a href=\"" + link + esc(e.target()) + "\">" + Html.mono(e.target()) + "</a>")
                    .append("</td><td class=\"num\" data-label=\"From\">").append(esc(e.oldValue())).append("</td><td class=\"num\" data-label=\"To\">").append(esc(e.newValue())).append("</td></tr>");
        }
        String toolbar = "<div class=\"toolbar\"><form action=\"/audit\" class=\"search-inline\" role=\"search\">"
                + "<input name=\"q\" type=\"search\" value=\"" + esc(r.param("q")) + "\" placeholder=\"Patient or case ID\" aria-label=\"Filter by patient or case\">"
                + "<button class=\"btn\" type=\"submit\">Filter</button></form><span class=\"meta\">" + shown + " of " + all.size() + " changes</span></div>";
        String table = shown == 0 ? "<p class=\"empty\">No change matches “" + esc(r.param("q")) + "”.</p>"
                : "<div class=\"table-wrap\"><table><thead><tr><th>Entry</th><th>When</th><th>Who</th><th>Change</th><th>On</th>"
                + "<th class=\"num\">From</th><th class=\"num\">To</th></tr></thead><tbody>" + rows + "</tbody></table></div>";
        String content = Html.titleRow("Audit log", "Every change to a cost, budget, approval, payment or payment rule, newest first",
                "<a class=\"btn\" href=\"/audit.csv\">Download CSV</a>") + toolbar + table;
        return Response.html(Html.page(r, "Audit log", "/audit", content));
    }

    public Response auditCsv(Request r) {
        r.requireRole("read the audit log", UserRole.FINANCE, UserRole.ADMIN);
        StringWriter csv = new StringWriter();
        try {
            clinic.audit().writeCsv(csv);
        } catch (IOException e) {
            throw new ExportFailedException("Could not build the audit CSV.");
        }
        return Response.download("audit-log.csv", "text/csv; charset=utf-8", csv.toString());
    }

    /** The audit log's codes in words: SET_ACTUAL_COST becomes "Actual cost". */
    static String actionName(String code) {
        return switch (code) {
            case "OPEN_CASE" -> "Case opened";
            case "APPROVE_BUDGET" -> "Budget approved";
            case "SET_ACTUAL_COST" -> "Actual cost";
            case "COMPLETE_CASE" -> "Case completed";
            case "APPROVE_CASE" -> "Approved for pay";
            case "SET_BUDGET" -> "Patient budget";
            case "RECORD_PAYMENT" -> "Payment";
            case "SET_PAYMENT_RULE" -> "Payment rule";
            default -> code;
        };
    }
}
