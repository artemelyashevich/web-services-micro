package com.elyashevich.payment_ms;

import com.elyashevich.internal.PaymentRequest;
import com.elyashevich.internal.PaymentResult;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.context.annotation.Bean;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

@Component
class PaymentWorker {

    private static final int BATCH_SIZE = 25;

    private final PaymentLedger ledger;
    private final PaymentPublisher publisher;
    private final ObjectMapper json;

    PaymentWorker(PaymentLedger ledger, PaymentPublisher publisher, ObjectMapper json) {
        this.ledger = ledger;
        this.publisher = publisher;
        this.json = json;
    }

    @Bean
    Queue paymentRequestQueue() {
        return new Queue(PaymentRequest.QUEUE);
    }

    @Bean
    Queue paymentResultQueue() {
        return new Queue(PaymentResult.QUEUE);
    }

    @RabbitListener(queues = PaymentRequest.QUEUE)
    public void receive(Message message) {
        PaymentRequest request;
        try {
            request = json.readValue(message.getBody(), PaymentRequest.class);
        } catch (JacksonException exception) {
            throw new AmqpRejectAndDontRequeueException("Invalid payment request JSON", exception);
        }
        if (request == null || request.paymentId() == null || request.rentalId() == null
            || request.tenantId() == null || request.ownerId() == null
            || request.tenantId().equals(request.ownerId()) || request.amountCents() <= 0) {
            throw new AmqpRejectAndDontRequeueException("Invalid payment request fields");
        }
        ledger.schedule(request);
    }

    @Scheduled(fixedDelay = 100)
    public void settlePayments() {
        for (int count = 0; count < BATCH_SIZE; count++) {
            if (!ledger.settleNextPayment()) {
                return;
            }
        }
    }

    @Scheduled(fixedDelay = 200)
    public void publishResults() {
        for (int count = 0; count < BATCH_SIZE; count++) {
            if (!ledger.publishNextResult(publisher)) {
                return;
            }
        }
    }
}
