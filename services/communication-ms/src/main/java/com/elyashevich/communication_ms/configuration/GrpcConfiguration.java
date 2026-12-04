package com.elyashevich.communication_ms.configuration;

import com.elyashevich.communication_ms.grpc.OtpEndpoint;
import com.elyashevich.internal.GrpcServers;
import io.grpc.Server;
import java.io.IOException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
class GrpcConfiguration {

    @Bean(destroyMethod = "shutdown")
    Server otpGrpcServer(@Value("${app.grpc.port}") int port, @Value("${app.grpc.token}") String token,
                          OtpEndpoint endpoint) throws IOException {
        return GrpcServers.start(port, token, endpoint);
    }
}
