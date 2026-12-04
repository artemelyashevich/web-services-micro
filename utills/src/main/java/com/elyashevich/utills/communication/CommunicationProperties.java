package com.elyashevich.utills.communication;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

@ConfigurationProperties("app.communication")
public record CommunicationProperties(@DefaultValue("5s") Duration rpcTimeout,
                                       @DefaultValue("5s") Duration publishTimeout) {}
