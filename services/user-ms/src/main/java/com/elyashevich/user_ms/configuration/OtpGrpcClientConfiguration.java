package com.elyashevich.user_ms.configuration;

import com.elyashevich.user_ms.client.OtpGrpcClient;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
class OtpGrpcClientConfiguration {

    @Bean(destroyMethod = "close")
    OtpGrpcClient otpGrpcClient(@Value("${app.grpc.communication-target}") String target,
                                 @Value("${app.grpc.token}") String token) {
        return new OtpGrpcClient(target, token);
    }
}
