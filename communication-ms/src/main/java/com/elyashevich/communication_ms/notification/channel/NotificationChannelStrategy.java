package com.elyashevich.communication_ms.notification.channel;

import com.elyashevich.communication_ms.model.NotificationDelivery;
import com.elyashevich.communication_ms.notification.NotificationChannel;
import com.elyashevich.communication_ms.notification.NotificationDto;
import com.elyashevich.dto.user.User;
import java.util.Locale;
import java.util.Map;

public interface NotificationChannelStrategy {

    NotificationChannel getChannel();

    String resolveRecipient(NotificationDto dto, User user);

    String renderBody(String templateName, String subject, Map<String, Object> variables, Locale locale);

    void save(NotificationDelivery delivery);
}
