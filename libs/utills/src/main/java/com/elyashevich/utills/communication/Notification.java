package com.elyashevich.utills.communication;

import java.util.Map;
import java.util.UUID;

public record Notification(UUID id, String recipient, String subject, String body, long expiresAtEpochMillis,
                           String eventType, Map<String, Object> params, String locale, UUID userId) {

    public Notification(UUID id, String recipient, String subject, String body, long expiresAtEpochMillis) {
        this(id, recipient, subject, body, expiresAtEpochMillis, null, Map.of(), "ru", null);
    }
}
