package com.elyashevich.communication_ms.notification.channel;

import com.elyashevich.communication_ms.model.NotificationDelivery;
import com.elyashevich.communication_ms.notification.NotificationChannel;
import com.elyashevich.communication_ms.notification.NotificationDto;
import com.elyashevich.communication_ms.notification.template.NotificationTemplateRenderer;
import com.elyashevich.communication_ms.repository.NotificationDeliveryRepository;
import com.elyashevich.dto.user.User;
import java.util.Locale;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class EmailNotificationChannelStrategy implements NotificationChannelStrategy {

    private final NotificationTemplateRenderer renderer;
    private final NotificationDeliveryRepository notificationDeliveryRepository;

    @Override
    public NotificationChannel getChannel() {
        return NotificationChannel.EMAIL;
    }

    @Override
    public String resolveRecipient(NotificationDto dto, User user) {
        if (dto.getReceiver() != null) {
            return dto.getReceiver();
        }
        return user == null ? null : user.getEmail();
    }

    @Override
    public String renderBody(String templateName, String subject, Map<String, Object> variables, Locale locale) {
        return renderer.renderEmail(templateName, subject, variables, locale);
    }

    @Override
    public void save(NotificationDelivery delivery) {
        notificationDeliveryRepository.save(delivery);
    }
}
