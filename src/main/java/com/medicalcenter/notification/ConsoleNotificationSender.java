package com.medicalcenter.notification;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.PrintStream;

/** Mock reminder service: "sends" by printing to the console and writing a log line. No real email. */
public class ConsoleNotificationSender implements NotificationSender {

    private static final Logger log = LoggerFactory.getLogger(ConsoleNotificationSender.class);

    private final PrintStream out;

    public ConsoleNotificationSender(PrintStream out) {
        this.out = out;
    }

    @Override
    public void send(String recipient, String message) {
        out.println("  [REMINDER SENT to " + recipient + "] " + message);
        log.info("Reminder sent to {}: {}", recipient, message);
    }
}
