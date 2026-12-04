package com.elyashevich.utills.audit;

public interface AuditPublisher {
    void publish(AuditEvent event);
}
