package com.elyashevich.utills.audit;

import com.elyashevich.dto.exception.AppException;
import com.elyashevich.dto.exception.AppExceptionCode;
import com.elyashevich.rabbit_utills.RabbitTransportException;
import com.elyashevich.rabbit_utills.codec.RabbitJsonCodec;
import com.elyashevich.rabbit_utills.producer.AbstractRabbitProducer;
import com.elyashevich.utills.JsonHelper;
import org.springframework.amqp.rabbit.core.RabbitTemplate;

public class RabbitAuditPublisher extends AbstractRabbitProducer<AuditEvent> implements AuditPublisher {
    public RabbitAuditPublisher(RabbitTemplate rabbit, AuditProperties properties) {
        super(rabbit, new RabbitJsonCodec(JsonHelper.mapper), properties.publishTimeout());
    }

    @Override
    public void publish(AuditEvent event) {
        try {
            super.publish(event);
        } catch (IllegalArgumentException exception) {
            throw new AppException(AppExceptionCode.EX400);
        } catch (RabbitTransportException exception) {
            throw new AppException(AppExceptionCode.EX503);
        }
    }

    @Override
    protected String exchange() {
        return AuditTopology.EXCHANGE;
    }

    @Override
    protected String routingKey() {
        return AuditTopology.ROUTING_KEY;
    }

    @Override
    protected String messageId(AuditEvent event) {
        return event.id().toString();
    }

    @Override
    protected long expiresAtEpochMillis(AuditEvent event) {
        return event.expiresAtEpochMillis();
    }

    @Override
    protected void validate(AuditEvent event) {
        if (event == null || event.id() == null || event.action() == null || event.action().isBlank()
            || event.action().length() > 128 || event.outcome() == null) {
            throw new IllegalArgumentException("Invalid audit event");
        }
    }
}
