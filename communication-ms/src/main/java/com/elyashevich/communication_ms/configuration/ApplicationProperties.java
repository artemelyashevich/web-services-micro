package com.elyashevich.communication_ms.configuration;

import java.time.Duration;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

@Getter
@Setter
@ConfigurationProperties(prefix = "app")
public class ApplicationProperties {

    private Notification notification = new Notification();

    @Getter
    @Setter
    public static class Notification {

        private String emailFrom = "no-reply@localhost";
        private Duration dispatchDelay = Duration.ofSeconds(2);
        private Duration cleanupDelay = Duration.ofHours(1);
        private int batchSize = 20;
        private int maxAttempts = 5;
        private Duration retryDelay = Duration.ofSeconds(30);
        private Duration leaseDuration = Duration.ofMinutes(5);
        private Duration retention = Duration.ofDays(30);
        private String templatesLocation = "classpath:notification/";
        private Duration templatesRefresh = Duration.ofMinutes(5);
    }
}
