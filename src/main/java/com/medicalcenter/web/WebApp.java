package com.medicalcenter.web;

import com.medicalcenter.app.ErrorHandler;

import java.io.IOException;

/** The URL map: which page method answers which address. Read this file to find any screen's code. */
public final class WebApp {

    private static final String ID = "([A-Za-z]{3}-\\d+)";

    private WebApp() {
    }

    public static WebServer start(Clinic clinic, ErrorHandler errorHandler, int port) throws IOException {
        WebServer web = new WebServer(errorHandler, port);
        AccountPages accounts = new AccountPages(clinic, web);
        TodayPage today = new TodayPage(clinic);
        PatientPages patients = new PatientPages(clinic);
        AppointmentPages appointments = new AppointmentPages(clinic);
        CasePages cases = new CasePages(clinic);
        FinancePages finance = new FinancePages(clinic);

        web.get("/login", accounts::loginForm);
        web.post("/login", accounts::login);
        web.post("/logout", accounts::logout);
        web.get("/", today::show);

        web.get("/patients", patients::list);
        web.get("/patients/new", patients::newForm);
        web.post("/patients", patients::register);
        web.get("/patients/" + ID, patients::show);
        web.post("/patients/" + ID + "/open", patients::open);
        web.post("/patients/" + ID + "/close", patients::close);
        web.post("/patients/" + ID + "/update", patients::update);
        web.post("/patients/" + ID + "/budget", patients::setBudget);
        web.post("/patients/" + ID + "/payment", patients::recordPayment);

        web.get("/appointments", appointments::day);
        web.get("/appointments/new", appointments::newForm);
        web.post("/appointments", appointments::book);
        web.post("/appointments/" + ID + "/status", appointments::changeStatus);
        web.post("/appointments/" + ID + "/remind", appointments::remind);
        web.post("/appointments/" + ID + "/reschedule", appointments::reschedule);

        web.get("/cases", cases::list);
        web.get("/cases/new", cases::newForm);
        web.post("/cases", cases::open);
        web.get("/cases/" + ID, cases::show);
        web.post("/cases/" + ID + "/budget", cases::approveBudget);
        web.post("/cases/" + ID + "/cost", cases::recordCost);
        web.post("/cases/" + ID + "/complete", cases::complete);
        web.post("/cases/" + ID + "/approve", cases::approve);

        web.get("/payments", finance::payments);
        web.post("/payments/rule", finance::setRule);
        web.get("/audit", finance::audit);
        web.get("/audit.csv", finance::auditCsv);

        web.get("/users", accounts::users);
        web.post("/users", accounts::createUser);

        web.start();
        return web;
    }
}
