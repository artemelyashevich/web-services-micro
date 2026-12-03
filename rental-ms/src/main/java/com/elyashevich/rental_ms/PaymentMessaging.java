package com.elyashevich.rental_ms;

import com.elyashevich.internal.PaymentRequest;
import com.elyashevich.internal.PaymentResult;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageBuilder;
import org.springframework.amqp.core.MessageDeliveryMode;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.ObjectReader;

@Configuration(proxyBeanMethods = false)
class PaymentMessaging {

    private static final Logger log = LoggerFactory.getLogger(PaymentMessaging.class);
    private static final int MAX_DISPATCH_BATCH = 20;
    private static final int PUBLISH_TIMEOUT_SECONDS = 3;

    private final RentalRepository repository;
    private final RabbitTemplate rabbit;
    private final ObjectMapper json;
    private final ObjectReader resultReader;
    private final TransactionTemplate transactions;

    PaymentMessaging(RentalRepository repository, RabbitTemplate rabbit, ObjectMapper json,
                     PlatformTransactionManager transactionManager) {
        this.repository = repository;
        this.rabbit = rabbit;
        this.json = json;
        this.resultReader = json.readerFor(PaymentResult.class)
            .with(DeserializationFeature.FAIL_ON_MISSING_CREATOR_PROPERTIES)
            .with(DeserializationFeature.FAIL_ON_NULL_FOR_PRIMITIVES);
        this.transactions = new TransactionTemplate(transactionManager);
    }

    @Bean
    Queue paymentRequests() {
        return new Queue(PaymentRequest.QUEUE, true);
    }

    @Bean
    Queue paymentResults() {
        return new Queue(PaymentResult.QUEUE, true);
    }

    @Scheduled(fixedDelayString = "${app.payments.dispatch-delay-ms:1000}")
    void dispatchPendingPayments() {
        try {
            for (int dispatched = 0; dispatched < MAX_DISPATCH_BATCH; dispatched++) {
                if (!Boolean.TRUE.equals(transactions.execute(status -> dispatchOne()))) {
                    return;
                }
            }
        } catch (RuntimeException exception) {
            log.warn("Payment outbox dispatch failed; remaining requests will be retried", exception);
        }
    }

    @RabbitListener(queues = PaymentResult.QUEUE)
    void receiveResult(Message message) {
        PaymentResult result = decodeResult(message);
        if (repository.applyPayment(result)) {
            log.info("Applied payment result for rental {} and payment {} (paid={})",
                result.rentalId(), result.paymentId(), result.paid());
        }
    }

    private boolean dispatchOne() {
        return repository.nextPayment().map(request -> {
            publish(request);
            repository.deletePayment(request.paymentId());
            return true;
        }).orElse(false);
    }

    private void publish(PaymentRequest request) {
        UUID paymentId = request.paymentId();
        Message message = MessageBuilder.withBody(json.writeValueAsBytes(request))
            .setContentType(MessageProperties.CONTENT_TYPE_JSON)
            .setContentEncoding(StandardCharsets.UTF_8.name())
            .setDeliveryMode(MessageDeliveryMode.PERSISTENT)
            .setMessageId(paymentId.toString())
            .build();
        CorrelationData correlation = new CorrelationData();
        rabbit.send("", PaymentRequest.QUEUE, message, correlation);
        try {
            CorrelationData.Confirm confirm = correlation.getFuture().get(PUBLISH_TIMEOUT_SECONDS, TimeUnit.SECONDS);
            if (!confirm.ack() || correlation.getReturned() != null) {
                throw new IllegalStateException("Broker did not route payment request " + paymentId);
            }
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while publishing payment request " + paymentId, exception);
        } catch (ExecutionException | TimeoutException exception) {
            throw new IllegalStateException("Broker did not confirm payment request " + paymentId, exception);
        }
    }

    private PaymentResult decodeResult(Message message) {
        PaymentResult result;
        try {
            result = resultReader.readValue(message.getBody());
        } catch (JacksonException exception) {
            throw new AmqpRejectAndDontRequeueException("Invalid payment result JSON", exception);
        }
        if (result == null || result.paymentId() == null || result.rentalId() == null) {
            throw new AmqpRejectAndDontRequeueException("Payment result requires paymentId and rentalId");
        }
        return result;
    }
}
