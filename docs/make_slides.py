"""Builds docs/Group2_Presentation.pptx (16:9, dark) with speaker notes. Needs python-pptx and Pillow."""
import json
import pathlib

from PIL import Image
from pptx import Presentation
from pptx.dml.color import RGBColor
from pptx.enum.shapes import MSO_SHAPE
from pptx.enum.text import PP_ALIGN
from pptx.util import Emu, Inches, Pt

DOCS = pathlib.Path(__file__).resolve().parent
PNG = DOCS / "diagrams" / "png"
BG = RGBColor(0x11, 0x14, 0x18)
PANEL = RGBColor(0x1B, 0x20, 0x27)
TEXT = RGBColor(0xEC, 0xEF, 0xF2)
MUTED = RGBColor(0x9A, 0xA5, 0xB1)
ACCENT = RGBColor(0x5B, 0xB8, 0xF0)
WHITE = RGBColor(0xFF, 0xFF, 0xFF)

TEAM = json.loads((DOCS / "team.json").read_text(encoding="utf-8"))

prs = Presentation()
prs.slide_width, prs.slide_height = Inches(13.333), Inches(7.5)
W, H = prs.slide_width, prs.slide_height


def new_slide(title, notes, kicker=None):
    slide = prs.slides.add_slide(prs.slide_layouts[6])
    slide.background.fill.solid()
    slide.background.fill.fore_color.rgb = BG
    if kicker:
        text(slide, kicker.upper() if "[" not in kicker else kicker, Inches(0.7), Inches(0.45), Inches(12), Inches(0.4), 12, ACCENT, bold=True)
    text(slide, title, Inches(0.7), Inches(0.75), Inches(12), Inches(0.9), 32, TEXT, bold=True)
    slide.notes_slide.notes_text_frame.text = notes
    return slide


def text(slide, value, x, y, w, h, size, color=TEXT, bold=False, align=PP_ALIGN.LEFT, font="Helvetica Neue", gap=10):
    box = slide.shapes.add_textbox(x, y, w, h)
    frame = box.text_frame
    frame.word_wrap = True
    lines = value if isinstance(value, list) else [value]
    for i, line in enumerate(lines):
        para = frame.paragraphs[0] if i == 0 else frame.add_paragraph()
        para.alignment = align
        para.space_after = Pt(gap)
        run = para.add_run()
        for marker, value in TEAM.items():
            line = line.replace(marker, value)
        run.text = line
        run.font.size, run.font.bold, run.font.name = Pt(size), bold, font
        run.font.color.rgb = color
    return box


def bullets(slide, items, x=Inches(0.7), y=Inches(1.9), w=Inches(12), size=20):
    return text(slide, ["•  " + i for i in items], x, y, w, Inches(5), size)


def image(slide, name, x, y, max_w, max_h):
    """Places a diagram (or a screenshot from docs/screens) on a white rounded panel, scaled to fit the box."""
    path = PNG / name if (PNG / name).exists() else DOCS / "screens" / name
    iw, ih = Image.open(path).size
    scale = min(max_w / iw, max_h / ih)
    w, h = int(iw * scale), int(ih * scale)
    left, top = x + (max_w - w) // 2, y + (max_h - h) // 2
    pad = Inches(0.12)
    panel = slide.shapes.add_shape(MSO_SHAPE.ROUNDED_RECTANGLE, left - pad, top - pad, w + 2 * pad, h + 2 * pad)
    panel.fill.solid()
    panel.fill.fore_color.rgb = WHITE
    panel.line.fill.background()
    panel.adjustments[0] = 0.03
    slide.shapes.add_picture(str(path), Emu(left), Emu(top), Emu(w), Emu(h))


def table(slide, rows, x, y, w, col_widths, size=16, highlight_last=False):
    shape = slide.shapes.add_table(len(rows), len(rows[0]), x, y, w, Inches(0.5) * len(rows))
    tbl = shape.table
    for c, cw in enumerate(col_widths):
        tbl.columns[c].width = Inches(cw)
    for r, row in enumerate(rows):
        for c, value in enumerate(row):
            cell = tbl.cell(r, c)
            cell.fill.solid()
            cell.fill.fore_color.rgb = PANEL if r else RGBColor(0x23, 0x3A, 0x4D)
            para = cell.text_frame.paragraphs[0]
            para.text = value
            para.font.size = Pt(size)
            para.font.name = "Helvetica Neue"
            para.font.bold = r == 0 or (highlight_last and r == len(rows) - 1)
            para.font.color.rgb = ACCENT if (highlight_last and r == len(rows) - 1) else TEXT
            if c > 0 and value[:1] in "€-0123456789":
                para.alignment = PP_ALIGN.RIGHT
    return shape


def code(slide, value, x, y, w, h, size=15):
    panel = slide.shapes.add_shape(MSO_SHAPE.ROUNDED_RECTANGLE, x, y, w, h)
    panel.fill.solid()
    panel.fill.fore_color.rgb = PANEL
    panel.line.fill.background()
    panel.adjustments[0] = 0.04
    text(slide, value.split("\n"), x + Inches(0.25), y + Inches(0.2), w - Inches(0.5), h, size, TEXT, font="Menlo", gap=3)


# 1. Title
s = new_slide("Medical Center Management System",
              "Introduce the team and the project in one sentence: a Java system for a clinic with dentistry and "
              "podiatry that handles patients, appointments, specialty records, budgets, payments and record locking.",
              kicker="CP2 Final Project · " + TEAM["[Team name]"])
text(s, "Patients, appointments, specialty records, budgets, specialist payments, all in one Java application.",
     Inches(0.7), Inches(1.9), Inches(11), Inches(1), 22, MUTED)
text(s, ["Antonio Ignacio Sarmiento Ocampo   Joaquín Del Rosario Yi Choy   Santiago Serantes Vázquez   Vincenzo Balbi"], Inches(0.7), Inches(5.9), Inches(12), Inches(0.6), 18, TEXT)
text(s, "Java 21 · Maven · JUnit 5 · Mockito · JaCoCo", Inches(0.7), Inches(6.4), Inches(12), Inches(0.5), 14, MUTED)

# 2. Problem and users
s = new_slide("The problem", "Several specialists can treat the same patient at once. Each keeps records in their own "
              "format, while administration handles appointments, budgets and specialist pay. Five roles, each with "
              "different permissions; the permissions are enforced in the service layer.", kicker="Context")
bullets(s, ["Dentistry and podiatry: different clinical forms, one shared patient record",
            "Two specialists must never overwrite each other's changes",
            "Budget, charges and payments are three different numbers",
            "Specialists are paid by a rule, only for completed and approved cases",
            "Five roles: Receptionist, Dentist, Podiatrist, Finance, System Administrator"])

# 3. Features / use cases
s = new_slide("What it does", "Walk through the use-case diagram: receptionist on the front desk work, specialists on "
              "clinical work, finance on money, admin on accounts. Everyone can view a record read-only.", kicker="Use cases")
image(s, "use-cases.png", Inches(7.4), Inches(1.6), Inches(5.4), Inches(5.6))
bullets(s, ["Register / search patients (PAT-0001)", "Book appointments, no double-booking",
            "Reminders (mock notification service)", "Dental and podiatry cases (DEN-001, POD-001)",
            "Budgets, costs, payments, balance", "Specialist payment rule (60% or fixed fee)",
            "Record lock with timeout", "Audit log + CSV export"], w=Inches(6.4), size=19)

# 3b. The app
s = new_slide("The app", "It runs in the browser at localhost:8080 from one JAR, offline. The first screen answers the front "
              "desk's question: who is in the chairs today and is anything blocked? Teal is only used on data.", kicker="Screens")
image(s, "today.jpg", Inches(0.7), Inches(1.7), Inches(8.6), Inches(5.4))
image(s, "phone.jpg", Inches(9.8), Inches(1.7), Inches(2.9), Inches(5.4))

# 4. Architecture
s = new_slide("Layered architecture", "The console menu only reads input and calls one service method. All business "
              "rules are in services, so we can unit-test them without the UI. The web pages use Java's built-in HTTP "
              "server, no framework. Repositories are maps saved to JSON files; "
              "switching to Spring Data JPA would only touch that layer.", kicker="Design")
image(s, "architecture.png", Inches(0.7), Inches(1.7), Inches(4.6), Inches(5.5))
bullets(s, ["Pages stay thin: no business rule in the web layer", "Every rule lives in a service → unit-testable",
            "Services get repositories, clock and sender via the constructor → easy to mock",
            "Plain Java + built-in HTTP server: no framework to explain", "Same services behind the web and the console"], x=Inches(5.8), w=Inches(7))

# 5. OOP: inheritance
s = new_slide("Inheritance: one record per specialty", "ClinicalRecord is abstract with the shared fields. DentalRecord "
              "adds teeth in FDI numbering, PodiatryRecord adds foot, gait and skin/nail fields. A case's specialty "
              "comes from its record type, so they can never disagree. A new specialty = one new subclass.", kicker="OOP")
image(s, "class-model.png", Inches(0.7), Inches(1.7), Inches(6.2), Inches(5.5))
code(s, "public abstract class ClinicalRecord {\n    // diagnosis, treatment, plan, attachments\n"
        "    public abstract Specialty specialty();\n    public abstract String specialtyDetails();\n}\n\n"
        "public class DentalRecord extends ClinicalRecord {\n    private final List<Integer> affectedTeeth;\n"
        "    public Specialty specialty() {\n        return Specialty.DENTISTRY;\n    }\n}",
     Inches(7.2), Inches(1.7), Inches(5.6), Inches(5.3), size=12)

# 6. Strategy
s = new_slide("Interfaces: the payment rule is pluggable", "Strategy pattern: PaymentService only knows the PaymentRule "
              "interface. Finance can switch between a percentage and a fixed fee at runtime; a new rule is a new "
              "class. Same idea for NotificationSender.", kicker="OOP")
code(s, "public interface PaymentRule {\n    BigDecimal apply(BigDecimal eligibleAmount);\n    String describe();\n}\n\n"
        "class PercentageRule implements PaymentRule  // 60% of actual cost\nclass FixedFeeRule   implements PaymentRule  // €50 per case\n\n"
        "// PaymentService\nif (!medicalCase.isEligibleForPayment())   // COMPLETED and approved\n"
        "    throw new CaseNotEligibleException(...);\nreturn rule.apply(medicalCase.getActualCost());",
     Inches(0.7), Inches(1.8), Inches(11.9), Inches(4.9), size=17)

# 7. Locking
s = new_slide("Record locking", "LockService in the service layer. Lock = owner, start, expiry (15 minutes, configurable). "
              "Anyone else trying to edit gets a 409 with the owner's name. Expired locks count as free, which handles "
              "abandoned locks. Our read-only policy: viewing is always allowed, with a LOCKED banner, because reading "
              "cannot corrupt data.", kicker="The hard part")
image(s, "sequence-lock.png", Inches(0.7), Inches(1.7), Inches(7.6), Inches(5.4))
bullets(s, ["Lock: owner, start, expiry (15 min)", "Others → 409 \"being edited by Dr. Brown\"",
            "Expired lock = free (abandoned locks)", "Read-only view allowed, with a banner",
            "Clock is injected → tests freeze time"], x=Inches(8.6), w=Inches(4.4), size=18)

# 8. Money
s = new_slide("Money: budget ≠ charges ≠ payments", "BigDecimal everywhere. Remaining budget = budget minus actual costs. "
              "Outstanding = actual costs minus payments. These are the exact numbers from Appendix E, computed by the "
              "program from the sample data and checked by a unit test.", kicker="Appendix E")
table(s, [["", "Estimated", "Actual"], ["Dentistry DEN-001", "€200", "€180"], ["Podiatry POD-001", "€140", "€120"],
          ["Total", "€340", "€300"]], Inches(0.7), Inches(1.9), Inches(5.6), [2.6, 1.5, 1.5], highlight_last=True)
table(s, [["Financial item", "Amount"], ["Patient budget", "€500"], ["Total actual costs", "€300"],
          ["Remaining budget", "€200"], ["Total paid", "€250"], ["Outstanding balance", "€50"]],
      Inches(7), Inches(1.9), Inches(5.6), [3.6, 2.0])
text(s, "Approved budgets ≤ patient budget · actual cost ≤ approved budget · warning when over budget",
     Inches(0.7), Inches(6.3), Inches(12), Inches(0.6), 16, MUTED)

# 9. Payments
s = new_slide("Specialist payments", "Only cases that are completed and approved by finance appear. Mary Jones' open "
              "case DEN-002 is left out. 60% of 180 = 108.00, rounded half-up to cents.", kicker="Appendix F")
table(s, [["Case", "Specialist", "Eligible", "Rate", "Payment"], ["DEN-001", "Dr. Brown", "€180", "60%", "€108.00"],
          ["POD-001", "Dr. Wilson", "€120", "60%", "€72.00"], ["Total", "", "€300", "", "€180.00"]],
      Inches(0.7), Inches(1.9), Inches(11.9), [2.0, 3.4, 2.2, 1.8, 2.5], size=20, highlight_last=True)
text(s, "DEN-002 (open, not approved) → excluded  ·  rule changes are audited", Inches(0.7), Inches(4.6),
     Inches(12), Inches(0.6), 18, MUTED)

# 10. Exceptions
s = new_slide("Exception handling", "One abstract base exception with a status code; one subclass per broken rule. "
              "Services throw, one central ErrorHandler turns every exception into the same message shape. "
              "Unexpected errors are logged with SLF4J to a file; the user never sees a stack trace.", kicker="Quality")
image(s, "exceptions.png", Inches(0.7), Inches(1.7), Inches(5.2), Inches(5.4))
code(s, "[ERROR 409 Conflict] This patient's record is\ncurrently being edited by Dr. Michael Brown\n(until 10:45).\n\n"
        "[ERROR 403 Forbidden] Dr. Sarah Wilson\n(PODIATRIST) cannot edit Dentistry case DEN-001.\n\n"
        "[ERROR 422 Unprocessable Entity] Actual cost\n€250.00 exceeds the approved budget of €200.00",
     Inches(6.3), Inches(1.8), Inches(6.5), Inches(4.4), size=14)
text(s, "No null / -1 · no empty catch · no printStackTrace()", Inches(6.3), Inches(6.4), Inches(6.5), Inches(0.5), 15, MUTED)

# 11. Testing
s = new_slide("Testing", "93 JUnit 5 tests with Mockito mocks for repositories and a fixed clock. Every required area "
              "has a normal and an error case. JaCoCo fails the build if service coverage goes under 70%; we are at "
              "86.7%. Show the mvn test run in the demo.", kicker="Quality")
text(s, "93", Inches(0.7), Inches(1.8), Inches(3), Inches(1.4), 88, ACCENT, bold=True)
text(s, "unit tests, all passing", Inches(0.7), Inches(3.3), Inches(3.5), Inches(0.5), 18, MUTED)
text(s, "86.7%", Inches(0.7), Inches(4.2), Inches(3.5), Inches(1.4), 66, ACCENT, bold=True)
text(s, "line coverage, service package (≥ 70% enforced)", Inches(0.7), Inches(5.5), Inches(3.6), Inches(0.8), 16, MUTED)
code(s, "@Test\nvoid calculatePayment_appliesPercentageToActualCost() {\n    // Arrange\n"
        "    MedicalCase dental =\n        completedApprovedCase(\"DEN-001\", new BigDecimal(\"180\"));\n"
        "    when(caseRepository.findById(\"DEN-001\"))\n        .thenReturn(Optional.of(dental));\n    // Act\n"
        "    BigDecimal payment = paymentService\n        .calculatePayment(\"DEN-001\", new PercentageRule(60));\n"
        "    // Assert\n    assertEquals(new BigDecimal(\"108.00\"), payment);\n}",
     Inches(4.6), Inches(1.8), Inches(8.2), Inches(4.3), size=13)
text(s, "Costs & budget · payment rules · appointment conflicts · locking · roles · validation",
     Inches(4.6), Inches(6.3), Inches(8.2), Inches(0.6), 15, MUTED)

# 12. Demo
s = new_slide("Live demo", "Follow docs/DEMO_SCRIPT.md. Keep it to about 7 minutes. If something goes wrong, the error "
              "handler itself is part of the demo.", kicker="Demo")
bullets(s, ["Receptionist: Today, register a patient, book, try a double booking → refused",
            "Dentist: open the record for editing (lock), open a dental case with tooth 26",
            "Podiatrist (second browser): record locked, still readable; Specialist pay → 403",
            "Finance: approve budget; dentist records a cost over budget → 422; approve; payment",
            "Finance: John Smith's money (Appendix E) and Specialist pay (Appendix F)",
            "Terminal: mvn test → 93 tests green, JaCoCo report"], size=19)

# 13. Limits
s = new_slide("Limitations and next steps", "Be honest: local JSON files, one request at a time. The layered design means the next "
              "step only changes the outer layers.", kicker="Reflection")
bullets(s, ["Data lives in local JSON files → next: Spring Boot + Spring Data JPA + H2",
            "One request at a time, sessions in memory → fine for one clinic PC, not for many users",
            "Attachments are file names → next: real uploads",
            "Reminders print to the console → next: an EmailNotificationSender"])

# 14. Questions
s = new_slide("Questions?", "The team contribution table is in the report, section 13.", kicker="Thank you")
text(s, "Repository: https://github.com/aio-sarmiento/medical-center-final-project", Inches(0.7), Inches(2.2), Inches(12), Inches(0.6), 20, MUTED)
text(s, "Report: requirements, UML, ER, design decisions, testing, contribution table, AI usage log",
     Inches(0.7), Inches(2.9), Inches(12), Inches(0.6), 18, MUTED)

out = DOCS / "Group2_Presentation.pptx"
prs.save(out)
print("saved", out.name, len(prs.slides), "slides")
