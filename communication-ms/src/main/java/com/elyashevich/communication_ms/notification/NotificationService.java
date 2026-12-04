package com.elyashevich.communication_ms.notification;


public interface NotificationService {

    /** Renders and persists deliveries; returning successfully does not imply SMTP delivery. */
    void send(NotificationDto dto);
}
