package com.elyashevich.rabbit_utills.producer;

import com.elyashevich.rabbit_utills.RabbitTransportException;
import com.elyashevich.rabbit_utills.codec.RabbitJsonCodec;
import java.time.Duration;
import java.util.Objects;
import java.util.concurrent.TimeUnit;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageDeliveryMode;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;

public abstract class AbstractRabbitProducer<T> {
    private final RabbitTemplate rabbit;
    private final RabbitJsonCodec codec;
    private final long timeoutMillis;

    protected AbstractRabbitProducer(RabbitTemplate rabbit, RabbitJsonCodec codec, Duration publishTimeout) {
        this.rabbit = Objects.requireNonNull(rabbit);
        this.codec = Objects.requireNonNull(codec);
        this.timeoutMillis = publishTimeout.toMillis();
        if (timeoutMillis <= 0) throw new IllegalArgumentException("Publish timeout must be positive");
    }

    protected abstract String exchange();
    protected abstract String routingKey();
    protected abstract String messageId(T value);
    protected abstract long expiresAtEpochMillis(T value);
    protected void validate(T value) {}

    public void publish(T value) {
        Objects.requireNonNull(value);
        validate(value);
        String id = messageId(value);
        long remaining = expiresAtEpochMillis(value) - System.currentTimeMillis();
        if (id == null || id.isBlank() || id.length() > 255 || remaining <= 0) {
            throw new IllegalArgumentException("A stable message ID and future expiry are required");
        }
        try {
            MessageProperties properties = new MessageProperties();
            properties.setContentType(MessageProperties.CONTENT_TYPE_JSON);
            properties.setDeliveryMode(MessageDeliveryMode.PERSISTENT);
            properties.setMessageId(id);
            properties.setExpiration(Long.toString(remaining));
            CorrelationData correlation = new CorrelationData();
            rabbit.send(exchange(), routingKey(), new Message(codec.encode(value), properties), correlation);
            if (!correlation.getFuture().get(timeoutMillis, TimeUnit.MILLISECONDS).ack() || correlation.getReturned() != null) {
                throw new RabbitTransportException();
            }
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new RabbitTransportException();
        } catch (Exception exception) {
            throw new RabbitTransportException();
        }
    }
}
