package com.elyashevich.utills.communication;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import com.elyashevich.dto.exception.AppException;
import com.elyashevich.dto.exception.AppExceptionCode;
import com.elyashevich.utills.JsonHelper;
import java.time.Duration;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageDeliveryMode;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;

class RabbitNotificationPublisherTest {
    private final RabbitTemplate rabbit = mock(RabbitTemplate.class);
    private final RabbitNotificationPublisher publisher = new RabbitNotificationPublisher(rabbit,
        new CommunicationProperties(Duration.ofSeconds(5), Duration.ofMillis(20)));

    @Test
    void expiredNotificationNeverReachesBroker() {
        assertEquals(AppExceptionCode.EX400, assertThrows(AppException.class, () -> publisher.publish(
            new Notification(UUID.randomUUID(), "user@example.test", "Subject", "Body", 1))).getAppExceptionCode());
        verifyNoInteractions(rabbit);
    }

    @Test
    void brokerRejectionIsUnavailable() {
        doAnswer(invocation -> {
            CorrelationData correlation = invocation.getArgument(3);
            correlation.getFuture().complete(new CorrelationData.Confirm(false, "rejected"));
            return null;
        }).when(rabbit).send(anyString(), anyString(), any(Message.class), any(CorrelationData.class));
        assertEquals(AppExceptionCode.EX503, assertThrows(AppException.class, () -> publisher.publish(
            new Notification(UUID.randomUUID(), "user@example.test", "Subject", "Body", System.currentTimeMillis() + 60000)))
            .getAppExceptionCode());
    }

    @Test
    void headerInjectionNeverReachesBroker() {
        assertThrows(AppException.class, () -> publisher.publish(new Notification(UUID.randomUUID(),
            "user@example.test\r\nBcc: other@example.test", "Subject", "Body", System.currentTimeMillis() + 60000)));
        verifyNoInteractions(rabbit);
    }

    @Test
    void templateCommandIsPublishedPersistentlyWithStableIdAndExpiry() {
        Notification notification = new Notification(UUID.randomUUID(), "user@example.test", null, null,
            System.currentTimeMillis() + 60000, "LOGIN_CODE", Map.of("code", "123456", "ttlMinutes", 1), "be", null);
        doAnswer(invocation -> {
            CorrelationData correlation = invocation.getArgument(3);
            correlation.getFuture().complete(new CorrelationData.Confirm(true, null));
            return null;
        }).when(rabbit).send(anyString(), anyString(), any(Message.class), any(CorrelationData.class));

        publisher.publish(notification);

        ArgumentCaptor<Message> message = ArgumentCaptor.forClass(Message.class);
        verify(rabbit).send(eq(CommunicationTopology.EXCHANGE), eq(CommunicationTopology.NOTIFICATION_ROUTING_KEY),
            message.capture(), any(CorrelationData.class));
        assertEquals(notification, JsonHelper.mapper.readValue(message.getValue().getBody(), Notification.class));
        assertEquals(notification.id().toString(), message.getValue().getMessageProperties().getMessageId());
        assertEquals(MessageDeliveryMode.PERSISTENT, message.getValue().getMessageProperties().getDeliveryMode());
        org.junit.jupiter.api.Assertions.assertTrue(
            Long.parseLong(message.getValue().getMessageProperties().getExpiration()) > 0);
    }
}
