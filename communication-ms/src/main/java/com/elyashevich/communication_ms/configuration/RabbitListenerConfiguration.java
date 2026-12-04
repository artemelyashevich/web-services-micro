package com.elyashevich.communication_ms.configuration;

import com.elyashevich.rabbit_utills.configuration.AbstractRabbitListenerConfiguration;
import com.elyashevich.rabbit_utills.consumer.IdempotencyStore;
import com.elyashevich.rabbit_utills.consumer.RedisIdempotencyStore;
import org.springframework.amqp.rabbit.config.SimpleRabbitListenerContainerFactory;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.boot.amqp.autoconfigure.SimpleRabbitListenerContainerFactoryConfigurer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.core.StringRedisTemplate;

@Configuration
public class RabbitListenerConfiguration extends AbstractRabbitListenerConfiguration {
    @Bean
    public SimpleRabbitListenerContainerFactory rabbitListenerContainerFactory(
        SimpleRabbitListenerContainerFactoryConfigurer configurer, ConnectionFactory connectionFactory) {
        return createListenerContainerFactory(configurer, connectionFactory);
    }

    @Bean
    public IdempotencyStore idempotencyStore(StringRedisTemplate redis) {
        return new RedisIdempotencyStore(redis);
    }
}
