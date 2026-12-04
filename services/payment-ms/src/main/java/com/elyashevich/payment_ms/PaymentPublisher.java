package com.elyashevich.payment_ms;

import com.elyashevich.internal.PaymentResult;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.springframework.amqp.AmqpException;
import org.springframework.amqp.core.MessageBuilder;
import org.springframework.amqp.core.MessageDeliveryMode;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

@Component
class PaymentPublisher {

    private final RabbitTemplate rabbit;
    private final ObjectMapper json;

    PaymentPublisher(RabbitTemplate rabbit, ObjectMapper json) {
        this.rabbit = rabbit;
        this.json = json;
    }

    void publish(PaymentResult result) {
        CorrelationData confirm = new CorrelationData();
        rabbit.send("", PaymentResult.QUEUE,
            MessageBuilder.withBody(json.writeValueAsBytes(result))
                .setContentType(MessageProperties.CONTENT_TYPE_JSON)
                .setDeliveryMode(MessageDeliveryMode.PERSISTENT)
                .setMessageId(result.paymentId().toString())
                .build(),
            confirm);
        try {
            if (!confirm.getFuture().get(3, TimeUnit.SECONDS).ack() || confirm.getReturned() != null) {
                throw new AmqpException("Payment result was not routed to " + PaymentResult.QUEUE);
            }
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new AmqpException("Interrupted waiting for payment result confirmation", exception);
        } catch (ExecutionException | TimeoutException exception) {
            throw new AmqpException("Could not confirm payment result delivery", exception);
        }
    }
}
