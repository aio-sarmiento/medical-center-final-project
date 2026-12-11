# Demo script (live demo and the 5–8 minute video)

Before each take, delete the `data/` folder next to the JAR so only the sample data loads.

Start: `java -jar TeamName_MedicalCenter.jar`, open **http://localhost:8080**. Password for every account: `demo123`.
Tip: use a second browser (or a private window) for the second user in step 3, so two people are logged in at once.

## 1. Receptionist: the day and a new patient (≈1.5 min)

Log in as `reception`.

1. **Today**: point at the question it answers first: "1 of today's 3 bookings still need confirming". Show **Chairs today**
   (one lane per specialist, teal = confirmed, dashed = not confirmed, the line = now) and **Tomorrow, remind the night before**.
2. **Patients → Register patient**: Emma Rossi, 12/04/1992, `+34 611 222 333`, `emma.rossi@mail.test` → *Registered Emma Rossi as PAT-0004.*
3. **Book appointment**: Emma, Dr. Michael Brown, tomorrow 14:00, 45 min → *Booked APT-0005.* The booking form shows what is
   already booked that day under it.
4. **Book again**: Emma, Dr. Brown, tomorrow 14:30 → red message **"The specialist already has APT-0005 from 14:00 to 14:45"**.
   *Say: "the conflict rule is in AppointmentService; the page only shows the message."*
5. **Appointments → Remind** on APT-0005 → *Reminder sent: …* (the mock NotificationSender also prints it in the terminal).

## 2. Dentist: lock the record and open a dental case (≈1.5 min)

Log in as `drbrown` (in the second browser, or log out first).

1. **Patients → Emma Rossi → Open for editing** → *The record is yours to edit until hh:mm.*
2. **Open a case**: diagnosis "Dental caries (illustrative)", treatment "Restoration", teeth `26`, estimate `150`
   → *Opened DEN-003.* *Say: "the form asks for teeth because I'm a dentist: DentalRecord is a subclass of ClinicalRecord."*
3. Leave the record open.

## 3. Podiatrist: the lock and the role check (≈1 min)

Log in as `drwilson` in the other browser.

1. **Patients → Emma Rossi**: yellow notice **"This record is being edited by Dr. Michael Brown until hh:mm"**; the record is
   still readable. *Say: "our read-only policy: reading is allowed, editing is refused."*
2. Type `http://localhost:8080/payments` → **403 Forbidden: "Dr. Sarah Wilson (PODIATRIST) is not allowed to see specialist pay."**
   On DEN-003 she gets no cost form at all; if she submitted one anyway, the service answers
   "Dr. Sarah Wilson (PODIATRIST) cannot edit Dentistry case DEN-003" (unit test `recordActualCost_podiatristCannotEditDentalCase`).
3. Back as `drbrown`: **Close record**.

## 4. Finance: budget, costs, approval, payment (≈2 min)

As `finance`: **Patients → Emma Rossi → Set budget** `300`; **Cases → DEN-003 → Approve budget** (150).

As `drbrown`: **Cases → DEN-003 → Record cost** `200` → red **"Actual cost €200.00 exceeds the approved budget of €150.00"**.
Then `140` → saved; **Complete case**.

As `finance`:
- **Specialist pay → Waiting for approval → Approve** DEN-003.
- **Patients → Emma Rossi → Record payment** `100` → *Outstanding now €40.00.*
- **Patients → John Smith**: money panel €500 budget, €300 charged, €250 paid, **€50 outstanding**, €200 remaining: Appendix E.
- **Specialist pay**: DEN-001 €108.00, POD-001 €72.00, DEN-003 €84.00. Mary's open DEN-002 is left out.
- **Audit log**: every budget, cost, approval and payment with who and when; **Download CSV**.

## 5. Tests (≈1 min)

In a terminal in the project folder: `mvn test` → **Tests run: 93, Failures: 0**, *All coverage checks have been met.*
Open `target/site/jacoco/index.html` → service package ≈ 80%.

---

## Likely questions, short answers

- **Why an abstract class for records?** Shared fields live once in ClinicalRecord; each specialty adds its own. A new specialty is a new subclass; no service changes.
- **Where is the Strategy pattern?** `PaymentRule` interface; `PercentageRule` and `FixedFeeRule` implement it; `PaymentService` calls `rule.apply(...)` without knowing which one.
- **How does the lock work?** `LockService`: a `RecordLock` with owner, start, expiry. `acquire` fails if another user holds a lock that has not expired. Every edit calls `assertCanEdit`. Expired = free.
- **Why allow read-only?** Reading cannot corrupt data, and blocking it would stop a doctor checking allergies. The notice warns the data may change.
- **How does the web part work without Spring?** `WebServer` uses Java's built-in HTTP server: `WebApp` maps each address to a page method, the login is a random token in an HttpOnly cookie, and every exception goes through the same `ErrorHandler` as the console. Pages only call services.
- **Is it safe against typed-in HTML?** Every value is escaped by `Html.esc` before it is shown (tested), passwords are PBKDF2 hashes, the cookie is SameSite=Strict, and the server listens on this computer only.
- **Why BigDecimal?** `double` cannot represent 0.1 exactly; money must add up to the cent.
- **Where are errors handled?** One place per interface: `WebServer` (and `ConsoleApp.runSafely`) → `ErrorHandler`, our version of `@RestControllerAdvice`.
- **What does Mockito do in your tests?** Replaces repositories with fakes we script (`when(...).thenReturn(...)`), so we test one service alone, and `verify` that the audit was written.
- **How do you test the timeout without waiting 15 minutes?** The service gets a `Clock`; tests pass a fixed clock and a lock that expired a minute ago.
