package com.elyashevich.communication_ms.otp;

import java.time.Duration;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
@Getter
@Setter
@ConfigurationProperties("app.otp")
public class OtpProperties {
    private Duration ttl = Duration.ofMinutes(5);
    private Duration resendCooldown = Duration.ofMinutes(1);
    private Duration confirmationTtl = Duration.ofMinutes(10);
    private Duration dailyWindow = Duration.ofDays(1);
    private int maxAttempts = 5;
    private int dailyRequestLimit = 20;
    private int dailyFailureLimit = 20;
}
