package com.elyashevich.payment_ms;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import com.elyashevich.internal.PaymentRequest;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.core.Message;
import tools.jackson.databind.json.JsonMapper;

class PaymentWorkerTest {

    private final JsonMapper json = JsonMapper.builder().build();
    private final PaymentLedger ledger = mock(PaymentLedger.class);
    private final PaymentWorker worker = new PaymentWorker(ledger, mock(PaymentPublisher.class), json);

    @Test
    void acceptsJsonFromRentalOutbox() {
        var request = new PaymentRequest(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(),
            UUID.randomUUID(), 1200);

        worker.receive(new Message(json.writeValueAsBytes(request)));

        verify(ledger).schedule(request);
    }

    @Test
    void rejectsMalformedMessagesWithoutRetrying() {
        var message = new Message("{".getBytes(StandardCharsets.UTF_8));

        assertThrows(AmqpRejectAndDontRequeueException.class, () -> worker.receive(message));
        verifyNoInteractions(ledger);
    }

    @Test
    void rejectsSelfPayments() {
        var user = UUID.randomUUID();
        var request = new PaymentRequest(UUID.randomUUID(), UUID.randomUUID(), user, user, 1200);

        assertThrows(AmqpRejectAndDontRequeueException.class,
            () -> worker.receive(new Message(json.writeValueAsBytes(request))));
        verifyNoInteractions(ledger);
    }
}
