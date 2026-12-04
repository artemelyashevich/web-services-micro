package com.elyashevich.utills.configuration;

import com.elyashevich.rabbit_utills.configuration.AbstractRabbitTopologyConfiguration;
import com.elyashevich.utills.communication.CommunicationProperties;
import com.elyashevich.utills.communication.CommunicationTopology;
import com.elyashevich.utills.communication.NotificationPublisher;
import com.elyashevich.utills.communication.RabbitNotificationPublisher;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Declarables;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;

@AutoConfiguration
@ConditionalOnProperty("app.communication.enabled")
@EnableConfigurationProperties(CommunicationProperties.class)
public class CommunicationAutoConfiguration extends AbstractRabbitTopologyConfiguration {
    @Bean
    public Declarables communicationTopology() {
        DirectExchange exchange = new DirectExchange(CommunicationTopology.EXCHANGE, true, false);
        Queue otp = durableQueue(CommunicationTopology.OTP_QUEUE, CommunicationTopology.DEAD_QUEUE);
        Queue notifications = durableQueue(CommunicationTopology.NOTIFICATION_QUEUE, CommunicationTopology.DEAD_QUEUE);
        Queue dead = deadLetterQueue(CommunicationTopology.DEAD_QUEUE, java.time.Duration.ofHours(1));
        return new Declarables(exchange, otp, notifications, dead,
            BindingBuilder.bind(otp).to(exchange).with(CommunicationTopology.OTP_ROUTING_KEY),
            BindingBuilder.bind(notifications).to(exchange).with(CommunicationTopology.NOTIFICATION_ROUTING_KEY));
    }

    @Bean
    public RabbitTemplate communicationRabbitTemplate(ConnectionFactory connectionFactory, CommunicationProperties properties) {
        return createRabbitTemplate(connectionFactory, properties.rpcTimeout());
    }

    @Bean
    @ConditionalOnMissingBean(NotificationPublisher.class)
    public NotificationPublisher notificationPublisher(@Qualifier("communicationRabbitTemplate") RabbitTemplate rabbit,
                                                       CommunicationProperties properties) {
        return new RabbitNotificationPublisher(rabbit, properties);
    }
}
