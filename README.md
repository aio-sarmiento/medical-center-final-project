# Medical Center Management System

CP2 final project. A Java 21 web application for a medical center with dentistry and podiatry:
patients, appointments without double-booking, specialty-specific case records, budgets, costs and payments,
configurable specialist payments, record locking with timeout, and an audit log.

**Repository:** https://github.com/aio-sarmiento/medical-center-final-project  ·  **Team:** Group 2 (Antonio Ignacio Sarmiento Ocampo, Joaquín Del Rosario Yi Choy, Santiago Serantes Vázquez, Vincenzo Balbi)

## Build and run

Requires **Java 21** and Maven (IntelliJ includes Maven).

```bash
mvn clean package
java -jar target/Group2_MedicalCenter.jar
```

Then open **http://localhost:8080** in a browser. Other port: `java -Dport=8081 -jar target/Group2_MedicalCenter.jar`.
Text version without a browser: `java -jar target/Group2_MedicalCenter.jar --console`.

`mvn clean package` compiles, runs all 93 unit tests, checks coverage (build fails if the service package is
under 70%), and builds one runnable JAR at `target/Group2_MedicalCenter.jar`.

To show lock expiry quickly in a demo: `java -Dlock.minutes=1 -jar target/Group2_MedicalCenter.jar`

### Sample logins (password `demo123` for all)

| Username    | Role                 |
|-------------|----------------------|
| `reception` | Receptionist         |
| `drbrown`   | Dentist              |
| `drwilson`  | Podiatrist           |
| `finance`   | Finance / Accountant |
| `admin`     | System Administrator |

Sample data loads at startup: John Smith (PAT-0001) with a dental and a podiatry case matching
Appendices E and F of the brief, plus two more patients and today's appointments.

## Tests and coverage

```bash
mvn test
```

- 93 JUnit 5 tests, with Mockito mocks for repositories and a fixed `Clock` for time.
- JaCoCo report: `target/site/jacoco/index.html`. Service package line coverage: **86.7%**.

## Project structure

```
src/main/java/com/medicalcenter
├── web            WebServer (routes, sessions, errors), WebApp (URL map), one page class per area, Html
├── app            Main (wiring), ErrorHandler (central error handling), DataLoader, ConsoleApp (text version)
├── service        business rules: Patient, Appointment, Case, Billing, Payment, Lock, Audit, User services
│                  + PaymentRule → PercentageRule / FixedFeeRule (Strategy pattern)
├── repository     JsonRepository<T> (saved to data/*.json) + one repository per entity
├── model          Patient, Appointment, MedicalCase, ClinicalRecord → DentalRecord / PodiatryRecord, enums
├── exception      MedicalCenterException + 11 specific subclasses
├── notification   NotificationSender → ConsoleNotificationSender (mock reminders)
└── util           Validation, Money, IdGenerator, PasswordHasher
docs/              report, user guide, diagrams (Mermaid sources + PNG), slides, demo script
```

## Key design decisions

- **Plain Java, layered.** The web pages (Java's built-in HTTP server, no framework) only call services; every rule
  lives in a service and is unit-tested. Fonts and styles are inside the JAR, so it runs offline.
- **Record locking** in `LockService`: owner, start, expiry (15 min). Editing is refused while another user holds a
  live lock; expired locks count as free. **Read-only viewing is allowed** while a record is locked, with a banner.
- **Money** is always `BigDecimal`. Budget, estimate, approved budget, actual cost and payments are separate.
- **Specialist payments** only for cases that are completed **and** approved, with a configurable rule.
- **Errors:** services throw custom exceptions; `ErrorHandler` turns them into one consistent message
  shown on the page, with the real HTTP status (404, 403) when a page cannot be shown. Unexpected errors are logged to `medical-center.log`; no stack trace on screen.

Full details: `docs/Report.pdf`. How each role uses the system: `docs/UserGuide.pdf`.

## Rebuilding the documentation

```bash
# team and member names: edit docs/team.json first
python3 docs/build_docs.py     # diagrams → PNG, report and user guide → PDF (needs Chrome + Pillow)
python3 docs/make_slides.py    # slides (needs python-pptx + Pillow)
```
