package com.elyashevich.utills.communication;

import com.elyashevich.dto.exception.AppException;
import com.elyashevich.dto.exception.AppExceptionCode;
import com.elyashevich.rabbit_utills.RabbitTransportException;
import com.elyashevich.rabbit_utills.codec.RabbitJsonCodec;
import com.elyashevich.rabbit_utills.producer.AbstractRabbitProducer;
import com.elyashevich.utills.JsonHelper;
import org.springframework.amqp.rabbit.core.RabbitTemplate;

public class RabbitNotificationPublisher extends AbstractRabbitProducer<Notification> implements NotificationPublisher {
    public RabbitNotificationPublisher(RabbitTemplate rabbit, CommunicationProperties properties) {
        super(rabbit, new RabbitJsonCodec(JsonHelper.mapper), properties.publishTimeout());
    }

    @Override
    public void publish(Notification notification) {
        try {
            super.publish(notification);
        } catch (IllegalArgumentException exception) {
            throw new AppException(AppExceptionCode.EX400);
        } catch (RabbitTransportException exception) {
            throw new AppException(AppExceptionCode.EX503);
        }
    }

    @Override
    protected String exchange() {
        return CommunicationTopology.EXCHANGE;
    }

    @Override
    protected String routingKey() {
        return CommunicationTopology.NOTIFICATION_ROUTING_KEY;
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
            || (notification.eventType() != null ? notification.eventType().isBlank() : notification.subject() == null
            || notification.subject().isBlank() || notification.subject().contains("\r") || notification.subject().contains("\n")
            || notification.subject().length() > 998 || notification.body() == null || notification.body().length() > 65536)) {
            throw new IllegalArgumentException("Invalid notification");
        }
    }
}
