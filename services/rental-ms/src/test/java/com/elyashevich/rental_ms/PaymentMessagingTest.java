package com.elyashevich.rental_ms;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import com.elyashevich.internal.PaymentResult;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import tools.jackson.databind.ObjectMapper;

class PaymentMessagingTest {

    private final RentalRepository repository = mock(RentalRepository.class);
    private final ObjectMapper json = new ObjectMapper();
    private final PaymentMessaging messaging = new PaymentMessaging(
        repository, mock(RabbitTemplate.class), json, mock(PlatformTransactionManager.class)
    );

    @Test
    void appliesAResultUsingBothCorrelationIdentifiers() {
        PaymentResult result = new PaymentResult(UUID.randomUUID(), UUID.randomUUID(), true);

        messaging.receiveResult(new Message(json.writeValueAsBytes(result)));

        verify(repository).applyPayment(result);
    }

    @Test
    void rejectsMissingPaymentDecisionWithoutTreatingItAsDeclined() {
        Message malformed = new Message("""
            {"paymentId":"%s","rentalId":"%s"}
            """.formatted(UUID.randomUUID(), UUID.randomUUID()).getBytes(StandardCharsets.UTF_8));

        assertThatThrownBy(() -> messaging.receiveResult(malformed))
            .isInstanceOf(AmqpRejectAndDontRequeueException.class);

        verifyNoInteractions(repository);
    }
}
