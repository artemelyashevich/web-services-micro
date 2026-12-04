package com.elyashevich.rabbit_utills.configuration;

import java.util.Map;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.rabbit.config.SimpleRabbitListenerContainerFactory;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.boot.amqp.autoconfigure.SimpleRabbitListenerContainerFactoryConfigurer;
import org.springframework.retry.backoff.ExponentialBackOffPolicy;
import org.springframework.retry.interceptor.RetryInterceptorBuilder;
import org.springframework.retry.interceptor.RetryOperationsInterceptor;
import org.springframework.retry.policy.SimpleRetryPolicy;

public abstract class AbstractRabbitListenerConfiguration {
    private static final int MAX_ATTEMPTS = 3;
    private static final long INITIAL_BACKOFF_MILLIS = 200;

    protected SimpleRabbitListenerContainerFactory createListenerContainerFactory(
        SimpleRabbitListenerContainerFactoryConfigurer configurer, ConnectionFactory connectionFactory) {
        SimpleRabbitListenerContainerFactory factory = new SimpleRabbitListenerContainerFactory();
        configurer.configure(factory, connectionFactory);
        factory.setDefaultRequeueRejected(false);
        factory.setAdviceChain(createRetryInterceptor());
        factory.setErrorHandler(error -> {
            throw new AmqpRejectAndDontRequeueException("RabbitMQ message rejected");
        });
        return factory;
    }

    private RetryOperationsInterceptor createRetryInterceptor() {
        ExponentialBackOffPolicy backOffPolicy = new ExponentialBackOffPolicy();
        backOffPolicy.setInitialInterval(INITIAL_BACKOFF_MILLIS);
        // Traverses the AmqpRejectAndDontRequeueException wrapper's cause to tell permanent IllegalArgumentException failures from transient ones.
        SimpleRetryPolicy retryPolicy = new SimpleRetryPolicy(
            MAX_ATTEMPTS, Map.of(IllegalArgumentException.class, false), true, true);
        return RetryInterceptorBuilder.stateless()
            .retryPolicy(retryPolicy)
            .backOffPolicy(backOffPolicy)
            .build();
    }
}
