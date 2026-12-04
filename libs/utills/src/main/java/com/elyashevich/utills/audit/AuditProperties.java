package com.elyashevich.utills.audit;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

@ConfigurationProperties("app.audit")
public record AuditProperties(@DefaultValue("5s") Duration rpcTimeout,
                              @DefaultValue("5s") Duration publishTimeout,
                              @DefaultValue("5m") Duration eventTtl) {}
