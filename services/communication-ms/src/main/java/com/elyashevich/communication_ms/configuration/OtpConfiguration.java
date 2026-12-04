package com.elyashevich.communication_ms.configuration;

import com.elyashevich.communication_ms.otp.OtpProperties;
import com.elyashevich.communication_ms.otp.RedisOtpService;
import com.elyashevich.utills.communication.CommunicationProperties;
import com.elyashevich.utills.communication.NotificationPublisher;
import com.elyashevich.utills.communication.RabbitNotificationPublisher;
import com.elyashevich.utills.otp.OtpService;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.core.StringRedisTemplate;

@Configuration
@EnableConfigurationProperties(OtpProperties.class)
public class OtpConfiguration {

    @Bean
    public NotificationPublisher notificationPublisher(@Qualifier("communicationRabbitTemplate") RabbitTemplate rabbitTemplate,
                                                        CommunicationProperties properties) {
        return new RabbitNotificationPublisher(rabbitTemplate, properties);
    }

    @Bean
    public OtpService otpService(StringRedisTemplate redis, NotificationPublisher publisher, OtpProperties properties) {
        return new RedisOtpService(redis, publisher, properties);
    }
}
