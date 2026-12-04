package com.elyashevich.utills.configuration;

import com.elyashevich.rabbit_utills.configuration.AbstractRabbitTopologyConfiguration;
import com.elyashevich.utills.audit.AuditProperties;
import com.elyashevich.utills.audit.AuditPublisher;
import com.elyashevich.utills.audit.AuditTopology;
import com.elyashevich.utills.audit.RabbitAuditPublisher;
import com.elyashevich.utills.audit.aspect.AuditAspect;
import java.time.Duration;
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
@ConditionalOnProperty("app.audit.enabled")
@EnableConfigurationProperties(AuditProperties.class)
public class AuditAutoConfiguration extends AbstractRabbitTopologyConfiguration {
    @Bean
    public Declarables auditTopology() {
        DirectExchange exchange = new DirectExchange(AuditTopology.EXCHANGE, true, false);
        Queue events = durableQueue(AuditTopology.QUEUE, AuditTopology.DEAD_QUEUE);
        Queue dead = deadLetterQueue(AuditTopology.DEAD_QUEUE, Duration.ofHours(1));
        return new Declarables(exchange, events, dead,
            BindingBuilder.bind(events).to(exchange).with(AuditTopology.ROUTING_KEY));
    }

    @Bean
    public RabbitTemplate auditRabbitTemplate(ConnectionFactory connectionFactory, AuditProperties properties) {
        return createRabbitTemplate(connectionFactory, properties.rpcTimeout());
    }

    @Bean
    @ConditionalOnMissingBean(AuditPublisher.class)
    public AuditPublisher auditPublisher(@Qualifier("auditRabbitTemplate") RabbitTemplate rabbit, AuditProperties properties) {
        return new RabbitAuditPublisher(rabbit, properties);
    }

    @Bean
    public AuditAspect auditAspect(AuditPublisher publisher, AuditProperties properties) {
        return new AuditAspect(publisher, properties.eventTtl());
    }
}
