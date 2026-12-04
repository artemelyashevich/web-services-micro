package com.elyashevich.rabbit_utills.configuration;

import java.time.Duration;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.amqp.rabbit.core.RabbitTemplate;

public abstract class AbstractRabbitProducerConfiguration {
    protected RabbitTemplate createRabbitTemplate(ConnectionFactory connectionFactory, Duration replyTimeout) {
        if (replyTimeout.toMillis() <= 0) throw new IllegalArgumentException("Reply timeout must be positive");
        RabbitTemplate rabbit = new RabbitTemplate(connectionFactory);
        rabbit.setMandatory(true);
        rabbit.setReplyTimeout(replyTimeout.toMillis());
        rabbit.setUseTemporaryReplyQueues(true);
        return rabbit;
    }
}
