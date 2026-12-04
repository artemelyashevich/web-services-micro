package com.elyashevich.utills.audit;

import java.util.Map;
import java.util.UUID;

public record AuditEvent(UUID id, String action, String actorId, String targetId, Outcome outcome,
                         Map<String, Object> metadata, long occurredAtEpochMillis, long expiresAtEpochMillis) {
    public enum Outcome {
        SUCCESS, FAILURE
    }
}
