package com.elyashevich.communication_ms.notification.sender;


import com.elyashevich.communication_ms.model.NotificationDelivery;
import com.elyashevich.communication_ms.notification.NotificationChannel;

public interface NotificationSender {
    NotificationChannel getChannel();

    void send(NotificationDelivery notificationDelivery);
}
