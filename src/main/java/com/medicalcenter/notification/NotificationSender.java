package com.medicalcenter.notification;

/** Anything that can deliver a reminder. Today it is the console; an email sender could be added later. */
public interface NotificationSender {

    void send(String recipient, String message);
}
