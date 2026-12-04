package com.elyashevich.rabbit_utills.configuration;

import java.time.Duration;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;

public abstract class AbstractRabbitTopologyConfiguration extends AbstractRabbitProducerConfiguration {
    protected Queue durableQueue(String name, String deadQueue) {
        return QueueBuilder.durable(name).deadLetterExchange("").deadLetterRoutingKey(deadQueue).build();
    }

    protected Queue deadLetterQueue(String name, Duration retention) {
        long millis = retention.toMillis();
        if (millis <= 0 || millis > Integer.MAX_VALUE) throw new IllegalArgumentException("Invalid dead-letter retention");
        return QueueBuilder.durable(name).ttl((int) millis).build();
    }
}
