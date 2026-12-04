package com.elyashevich.utills.audit;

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

class RabbitAuditPublisherTest {
    private final RabbitTemplate rabbit = mock(RabbitTemplate.class);
    private final RabbitAuditPublisher publisher = new RabbitAuditPublisher(rabbit,
        new AuditProperties(Duration.ofSeconds(5), Duration.ofMillis(20), Duration.ofMinutes(5)));

    @Test
    void expiredEventNeverReachesBroker() {
        assertEquals(AppExceptionCode.EX400, assertThrows(AppException.class, () -> publisher.publish(
            new AuditEvent(UUID.randomUUID(), "SOME_ACTION", null, null, AuditEvent.Outcome.SUCCESS, Map.of(), 1, 1)))
            .getAppExceptionCode());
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
            new AuditEvent(UUID.randomUUID(), "SOME_ACTION", "actor", "target", AuditEvent.Outcome.SUCCESS,
                Map.of(), System.currentTimeMillis(), System.currentTimeMillis() + 60000)))
            .getAppExceptionCode());
    }

    @Test
    void blankActionNeverReachesBroker() {
        assertThrows(AppException.class, () -> publisher.publish(new AuditEvent(UUID.randomUUID(), " ", null, null,
            AuditEvent.Outcome.SUCCESS, Map.of(), System.currentTimeMillis(), System.currentTimeMillis() + 60000)));
        verifyNoInteractions(rabbit);
    }

    @Test
    void eventIsPublishedPersistentlyWithStableIdAndExpiry() {
        AuditEvent event = new AuditEvent(UUID.randomUUID(), "PROPERTY_CREATED", "actor-1", "target-1",
            AuditEvent.Outcome.SUCCESS, Map.of("field", "value"), System.currentTimeMillis(),
            System.currentTimeMillis() + 60000);
        doAnswer(invocation -> {
            CorrelationData correlation = invocation.getArgument(3);
            correlation.getFuture().complete(new CorrelationData.Confirm(true, null));
            return null;
        }).when(rabbit).send(anyString(), anyString(), any(Message.class), any(CorrelationData.class));

        publisher.publish(event);

        ArgumentCaptor<Message> message = ArgumentCaptor.forClass(Message.class);
        verify(rabbit).send(eq(AuditTopology.EXCHANGE), eq(AuditTopology.ROUTING_KEY), message.capture(),
            any(CorrelationData.class));
        assertEquals(event, JsonHelper.mapper.readValue(message.getValue().getBody(), AuditEvent.class));
        assertEquals(event.id().toString(), message.getValue().getMessageProperties().getMessageId());
        assertEquals(MessageDeliveryMode.PERSISTENT, message.getValue().getMessageProperties().getDeliveryMode());
    }
}
