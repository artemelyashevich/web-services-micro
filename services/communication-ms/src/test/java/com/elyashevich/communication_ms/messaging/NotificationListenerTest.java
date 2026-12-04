package com.elyashevich.communication_ms.messaging;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.elyashevich.communication_ms.notification.NotificationDto;
import com.elyashevich.communication_ms.notification.NotificationEventType;
import com.elyashevich.communication_ms.notification.NotificationService;
import com.elyashevich.rabbit_utills.consumer.IdempotencyStore;
import com.elyashevich.utills.JsonHelper;
import com.elyashevich.utills.communication.Notification;
import java.time.Duration;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageProperties;

class NotificationListenerTest {
    private final NotificationService service = mock(NotificationService.class);
    private final IdempotencyStore store = mock(IdempotencyStore.class);
    private final NotificationListener listener = new NotificationListener(service, store, 60);

    @Test
    void expiredOtpNotificationIsNotSent() {
        listener.handle(message(new Notification(UUID.randomUUID(), "user@example.test", "OTP", "123456",
            System.currentTimeMillis() - 1)));
        verifyNoInteractions(service, store);
    }

    @Test
    void alreadySentNotificationIsAcknowledgedWithoutSendingAgain() {
        UUID id = UUID.randomUUID();
        when(store.claim(eq("real-estate:notification:event::" + id), any(), any()))
            .thenReturn(IdempotencyStore.Claim.COMPLETED);
        listener.handle(message(new Notification(id, "user@example.test", "OTP", "123456",
            System.currentTimeMillis() + 60000)));
        verifyNoInteractions(service);
        verify(store).claim(eq("real-estate:notification:event::" + id), any(), any());
    }

    @Test
    void malformedNotificationIsRejectedWithoutRequeue() {
        assertThrows(AmqpRejectAndDontRequeueException.class,
            () -> listener.handle(new Message("broken".getBytes(), new MessageProperties())));
        verifyNoInteractions(service);
    }

    @Test
    void persistsDeliveryBeforeMarkingNotificationCompleted() {
        Notification notification = notification();
        when(store.claim(any(), any(), any())).thenReturn(IdempotencyStore.Claim.ACQUIRED);
        when(store.complete(any(), any(), any())).thenReturn(true);

        listener.handle(message(notification));

        ArgumentCaptor<NotificationDto> sent = ArgumentCaptor.forClass(NotificationDto.class);
        var order = inOrder(store, service);
        order.verify(store).claim(any(), any(), eq(Duration.ofSeconds(60)));
        order.verify(service).send(sent.capture());
        ArgumentCaptor<Duration> retention = ArgumentCaptor.forClass(Duration.class);
        order.verify(store).complete(any(), any(), retention.capture());
        assertEquals(notification.recipient(), sent.getValue().getReceiver());
        assertEquals(notification.subject(), sent.getValue().getSubject());
        assertEquals(notification.body(), sent.getValue().getBody());
        assertTrue(retention.getValue().toMillis() > 0);
        assertTrue(retention.getValue().toMillis() <= 60000);
        verify(store, never()).release(any(), any());
    }

    @Test
    void persistenceFailureReleasesClaimAndRejectsWithoutRequeue() {
        when(store.claim(any(), any(), any())).thenReturn(IdempotencyStore.Claim.ACQUIRED);
        doThrow(new IllegalStateException("Database unavailable")).when(service).send(any(NotificationDto.class));

        assertThrows(AmqpRejectAndDontRequeueException.class, () -> listener.handle(message(notification())));

        verify(store).release(any(), any());
        verify(store, never()).complete(any(), any(), any());
    }

    @Test
    void busyNotificationIsRejectedWithoutSending() {
        when(store.claim(any(), any(), any())).thenReturn(IdempotencyStore.Claim.BUSY);
        assertThrows(AmqpRejectAndDontRequeueException.class, () -> listener.handle(message(notification())));
        verifyNoInteractions(service);
        verify(store, never()).release(any(), any());
    }

    @Test
    void unavailableRedisPreventsSending() {
        when(store.claim(any(), any(), any())).thenThrow(new IllegalStateException("Redis unavailable"));
        assertThrows(AmqpRejectAndDontRequeueException.class, () -> listener.handle(message(notification())));
        verifyNoInteractions(service);
    }

    @Test
    void lostClaimAfterSendingIsRejected() {
        when(store.claim(any(), any(), any())).thenReturn(IdempotencyStore.Claim.ACQUIRED);
        when(store.complete(any(), any(), any())).thenReturn(false);
        assertThrows(AmqpRejectAndDontRequeueException.class, () -> listener.handle(message(notification())));
        verify(service).send(any(NotificationDto.class));
        verify(store).release(any(), any());
    }

    @Test
    void mismatchedMessageIdIsRejectedBeforeClaiming() {
        Message message = message(notification());
        message.getMessageProperties().setMessageId(UUID.randomUUID().toString());
        assertThrows(AmqpRejectAndDontRequeueException.class, () -> listener.handle(message));
        verifyNoInteractions(service, store);
    }

    @Test
    void headerInjectionIsRejectedBeforeClaiming() {
        Notification notification = new Notification(UUID.randomUUID(), "user@example.test", "Subject\r\nBcc: other@example.test",
            "Body", System.currentTimeMillis() + 60000);
        assertThrows(AmqpRejectAndDontRequeueException.class, () -> listener.handle(message(notification)));
        verifyNoInteractions(service, store);
    }

    @Test
    void templateCommandReachesNotificationServiceWithExpiryAndLocale() {
        Notification notification = new Notification(UUID.randomUUID(), "user@example.test", null, null,
            System.currentTimeMillis() + 60000, "LOGIN_CODE", java.util.Map.of("code", "123456", "ttlMinutes", 1),
            "be", UUID.randomUUID());
        when(store.claim(any(), any(), any())).thenReturn(IdempotencyStore.Claim.ACQUIRED);
        when(store.complete(any(), any(), any())).thenReturn(true);
        listener.handle(message(notification));
        ArgumentCaptor<NotificationDto> dto = ArgumentCaptor.forClass(NotificationDto.class);
        verify(service).send(dto.capture());
        assertEquals(notification.id(), dto.getValue().getId());
        assertEquals(NotificationEventType.LOGIN_CODE, dto.getValue().getEventType());
        assertEquals(notification.params(), dto.getValue().getParams());
        assertEquals(notification.userId(), dto.getValue().getUserId());
        assertEquals("be", dto.getValue().getLocale());
        assertEquals(notification.expiresAtEpochMillis(), dto.getValue().getExpiresAt().toEpochMilli());
    }

    private static Notification notification() {
        return new Notification(UUID.randomUUID(), "user@example.test", "Subject", "Body",
            System.currentTimeMillis() + 60000);
    }

    private static Message message(Notification notification) {
        return new Message(JsonHelper.mapper.writeValueAsBytes(notification), new MessageProperties());
    }
}
