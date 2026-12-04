package com.elyashevich.utills.configuration;

import com.elyashevich.utills.communication.RabbitOtpService;
import com.elyashevich.utills.communication.CommunicationProperties;
import com.elyashevich.utills.otp.OtpService;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;

@AutoConfiguration(after = CommunicationAutoConfiguration.class)
@ConditionalOnProperty("app.otp.enabled")
public class OtpAutoConfiguration {
    @Bean
    @ConditionalOnMissingBean(OtpService.class)
    public OtpService otpService(@Qualifier("communicationRabbitTemplate") RabbitTemplate rabbit,
                                 CommunicationProperties properties) {
        return new RabbitOtpService(rabbit, properties);
    }
}
