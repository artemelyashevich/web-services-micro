package com.elyashevich.communication_ms.messaging;

import com.elyashevich.communication_ms.model.AuditLog;
import com.elyashevich.communication_ms.repository.AuditLogRepository;
import com.elyashevich.rabbit_utills.codec.RabbitJsonCodec;
import com.elyashevich.rabbit_utills.consumer.AbstractIdempotentRabbitConsumer;
import com.elyashevich.rabbit_utills.consumer.IdempotencyStore;
import com.elyashevich.utills.JsonHelper;
import com.elyashevich.utills.audit.AuditEvent;
import com.elyashevich.utills.audit.AuditTopology;
import java.time.Duration;
import java.time.Instant;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Component;

@Component
public class AuditLogListener extends AbstractIdempotentRabbitConsumer<AuditEvent> {
    private final AuditLogRepository auditLogRepository;

    public AuditLogListener(AuditLogRepository auditLogRepository, IdempotencyStore store,
                            @Value("${app.audit.processing-lease-seconds:60}") long processingLeaseSeconds) {
        super(new RabbitJsonCodec(JsonHelper.mapper), AuditEvent.class, store,
            "real-estate:audit:event:", Duration.ofSeconds(processingLeaseSeconds));
        this.auditLogRepository = auditLogRepository;
    }

    @RabbitListener(queues = AuditTopology.QUEUE)
    public void handle(Message message) {
        consume(message);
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

    @Override
    protected void process(AuditEvent event) {
        AuditLog log = AuditLog.builder()
            .eventId(event.id())
            .action(event.action())
            .actorId(event.actorId())
            .targetId(event.targetId())
            .outcome(event.outcome())
            .metadata(JsonHelper.toJson(event.metadata()))
            .occurredAt(Instant.ofEpochMilli(event.occurredAtEpochMillis()))
            .expiresAt(Instant.ofEpochMilli(event.expiresAtEpochMillis()))
            .build();
        try {
            auditLogRepository.save(log);
        } catch (DataIntegrityViolationException exception) {
            // A concurrent delivery of the same event may have committed after the idempotency claim.
            if (!auditLogRepository.existsByEventId(event.id())) {
                throw exception;
            }
        }
    }
}
