package com.elyashevich.communication_ms.messaging;

import com.elyashevich.communication_ms.notification.NotificationDto;
import com.elyashevich.communication_ms.notification.NotificationEventType;
import com.elyashevich.communication_ms.notification.NotificationService;
import com.elyashevich.rabbit_utills.codec.RabbitJsonCodec;
import com.elyashevich.rabbit_utills.consumer.AbstractIdempotentRabbitConsumer;
import com.elyashevich.rabbit_utills.consumer.IdempotencyStore;
import com.elyashevich.utills.JsonHelper;
import com.elyashevich.utills.communication.CommunicationTopology;
import com.elyashevich.utills.communication.Notification;
import java.time.Duration;
import java.time.Instant;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** Acknowledges messages only after the notification service has persisted their deliveries. */
@Component
public class NotificationListener extends AbstractIdempotentRabbitConsumer<Notification> {
    private final NotificationService notificationService;

    @org.springframework.beans.factory.annotation.Autowired
    public NotificationListener(NotificationService notificationService, IdempotencyStore store,
                                @Value("${app.notification.processing-lease-seconds:60}") long processingLeaseSeconds) {
        super(new RabbitJsonCodec(JsonHelper.mapper), Notification.class, store,
            "real-estate:notification:event:", Duration.ofSeconds(processingLeaseSeconds));
        this.notificationService = notificationService;
    }

    @RabbitListener(queues = CommunicationTopology.NOTIFICATION_QUEUE)
    public void handle(Message message) {
        consume(message);
    }

    @Override
    protected String messageId(Notification notification) {
        return notification.id().toString();
    }

    @Override
    protected long expiresAtEpochMillis(Notification notification) {
        return notification.expiresAtEpochMillis();
    }

    @Override
    protected void validate(Notification notification) {
        if (notification == null || notification.id() == null || notification.recipient() == null
            || notification.recipient().isBlank() || notification.recipient().length() > 320
            || notification.recipient().contains("\r") || notification.recipient().contains("\n")
            || (notification.eventType() != null ? notification.eventType().isBlank()
            : notification.subject() == null || notification.subject().isBlank() || notification.subject().length() > 998
            || notification.subject().contains("\r") || notification.subject().contains("\n")
            || notification.body() == null || notification.body().length() > 65536)) {
            throw new IllegalArgumentException("Invalid notification");
        }
    }

    @Override
    protected void process(Notification notification) {
        notificationService.send(NotificationDto.builder()
            .id(notification.id())
            .eventType(notification.eventType() == null ? null : NotificationEventType.valueOf(notification.eventType()))
            .userId(notification.userId())
            .receiver(notification.recipient())
            .params(notification.params())
            .locale(notification.locale())
            .expiresAt(Instant.ofEpochMilli(notification.expiresAtEpochMillis()))
            .subject(notification.subject())
            .body(notification.body())
            .build());
    }
}
