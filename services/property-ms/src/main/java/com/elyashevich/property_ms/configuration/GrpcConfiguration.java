package com.elyashevich.property_ms.configuration;

import com.elyashevich.internal.GrpcServers;
import com.elyashevich.property_ms.service.PropertyCatalogEndpoint;
import io.grpc.Server;
import java.io.IOException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
class GrpcConfiguration {

    @Bean(destroyMethod = "shutdown")
    Server propertyGrpcServer(@Value("${app.grpc.port}") int port, @Value("${app.grpc.token}") String token,
                              PropertyCatalogEndpoint endpoint) throws IOException {
        return GrpcServers.start(port, token, endpoint);
    }
}
