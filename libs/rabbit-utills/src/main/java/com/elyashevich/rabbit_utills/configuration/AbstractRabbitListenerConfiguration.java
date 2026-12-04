package com.elyashevich.rabbit_utills.configuration;

import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.rabbit.config.SimpleRabbitListenerContainerFactory;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.boot.amqp.autoconfigure.SimpleRabbitListenerContainerFactoryConfigurer;

public abstract class AbstractRabbitListenerConfiguration {
    protected SimpleRabbitListenerContainerFactory createListenerContainerFactory(
        SimpleRabbitListenerContainerFactoryConfigurer configurer, ConnectionFactory connectionFactory) {
        SimpleRabbitListenerContainerFactory factory = new SimpleRabbitListenerContainerFactory();
        configurer.configure(factory, connectionFactory);
        factory.setDefaultRequeueRejected(false);
        factory.setErrorHandler(error -> {
            throw new AmqpRejectAndDontRequeueException("RabbitMQ message rejected");
        });
        return factory;
    }
}
