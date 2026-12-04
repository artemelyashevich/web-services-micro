package com.elyashevich.user_ms.configuration;

import com.elyashevich.utills.communication.CommunicationProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Configuration
@EnableConfigurationProperties({
    CommunicationProperties.class
})
public class CommonConfiguration {

}
