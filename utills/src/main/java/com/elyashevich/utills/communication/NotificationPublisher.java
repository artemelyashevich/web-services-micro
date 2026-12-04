package com.elyashevich.utills.communication;

/** Publishes email commands; success means broker acceptance, not SMTP delivery. */
public interface NotificationPublisher {
    void publish(Notification notification);
}
