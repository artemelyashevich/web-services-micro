package com.elyashevich.communication_ms.messaging;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.elyashevich.communication_ms.model.AuditLog;
import com.elyashevich.communication_ms.repository.AuditLogRepository;
import com.elyashevich.rabbit_utills.consumer.IdempotencyStore;
import com.elyashevich.utills.JsonHelper;
import com.elyashevich.utills.audit.AuditEvent;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.dao.DataIntegrityViolationException;

class AuditLogListenerTest {
    private final AuditLogRepository repository = mock(AuditLogRepository.class);
    private final IdempotencyStore store = mock(IdempotencyStore.class);
    private final AuditLogListener listener = new AuditLogListener(repository, store, 60);

    @Test
    void expiredEventIsNotPersisted() {
        listener.handle(message(event(UUID.randomUUID(), System.currentTimeMillis() - 1)));
        verifyNoInteractions(repository, store);
    }

    @Test
    void alreadyProcessedEventIsAcknowledgedWithoutPersistingAgain() {
        UUID id = UUID.randomUUID();
        when(store.claim(eq("real-estate:audit:event::" + id), any(), any()))
            .thenReturn(IdempotencyStore.Claim.COMPLETED);
        listener.handle(message(event(id, System.currentTimeMillis() + 60000)));
        verifyNoInteractions(repository);
        verify(store).claim(eq("real-estate:audit:event::" + id), any(), any());
    }

    @Test
    void malformedEventIsRejectedWithoutRequeue() {
        assertThrows(AmqpRejectAndDontRequeueException.class,
            () -> listener.handle(new Message("broken".getBytes(), new MessageProperties())));
        verifyNoInteractions(repository);
    }

    @Test
    void persistsRowBeforeMarkingTheClaimCompleted() {
        AuditEvent auditEvent = event(UUID.randomUUID(), System.currentTimeMillis() + 60000);
        when(store.claim(any(), any(), any())).thenReturn(IdempotencyStore.Claim.ACQUIRED);
        when(store.complete(any(), any(), any())).thenReturn(true);

        listener.handle(message(auditEvent));

        ArgumentCaptor<AuditLog> saved = ArgumentCaptor.forClass(AuditLog.class);
        var order = inOrder(store, repository);
        order.verify(store).claim(any(), any(), any());
        order.verify(repository).save(saved.capture());
        order.verify(store).complete(any(), any(), any());
        assertEquals(auditEvent.id(), saved.getValue().getEventId());
        assertEquals(auditEvent.action(), saved.getValue().getAction());
        assertEquals(auditEvent.outcome(), saved.getValue().getOutcome());
        verify(store, never()).release(any(), any());
    }

    @Test
    void concurrentDuplicateInsertIsTreatedAsAlreadyProcessed() {
        AuditEvent auditEvent = event(UUID.randomUUID(), System.currentTimeMillis() + 60000);
        when(store.claim(any(), any(), any())).thenReturn(IdempotencyStore.Claim.ACQUIRED);
        when(store.complete(any(), any(), any())).thenReturn(true);
        when(repository.save(any())).thenThrow(new DataIntegrityViolationException("duplicate"));
        when(repository.existsByEventId(auditEvent.id())).thenReturn(true);

        listener.handle(message(auditEvent));

        verify(store).complete(any(), any(), any());
        verify(store, never()).release(any(), any());
    }

    @Test
    void persistenceFailureReleasesClaimAndRejectsWithoutRequeue() {
        when(store.claim(any(), any(), any())).thenReturn(IdempotencyStore.Claim.ACQUIRED);
        when(repository.save(any())).thenThrow(new IllegalStateException("Database unavailable"));

        assertThrows(AmqpRejectAndDontRequeueException.class, () -> listener.handle(
            message(event(UUID.randomUUID(), System.currentTimeMillis() + 60000))));

        verify(store).release(any(), any());
        verify(store, never()).complete(any(), any(), any());
    }

    private static AuditEvent event(UUID id, long expiresAt) {
        return new AuditEvent(id, "PROPERTY_CREATED", "actor-1", "target-1", AuditEvent.Outcome.SUCCESS,
            Map.of("field", "value"), System.currentTimeMillis(), expiresAt);
    }

    private static Message message(AuditEvent event) {
        return new Message(JsonHelper.mapper.writeValueAsBytes(event), new MessageProperties());
    }
}
