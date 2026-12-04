package com.elyashevich.rental_ms;

import com.elyashevich.internal.InternalClients;
import com.elyashevich.internal.JwtSecurity;
import java.time.Clock;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
@Import(JwtSecurity.class)
public class RentalApplication {

    public static void main(String[] args) {
        SpringApplication.run(RentalApplication.class, args);
    }

    @Bean(destroyMethod = "close")
    InternalClients internalClients(
        @Value("${app.grpc.users-target}") String usersTarget,
        @Value("${app.grpc.properties-target}") String propertiesTarget,
        @Value("${app.grpc.token}") String token
    ) {
        return new InternalClients(usersTarget, propertiesTarget, token);
    }

    @Bean
    Clock clock() {
        return Clock.systemUTC();
    }
}
