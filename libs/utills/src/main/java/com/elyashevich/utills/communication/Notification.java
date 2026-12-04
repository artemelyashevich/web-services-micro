package com.elyashevich.utills.communication;

import java.util.Map;
import java.util.UUID;

/** Internal email command. Body and template parameters may contain an OTP and must never be logged. */
public record Notification(UUID id, String recipient, String subject, String body, long expiresAtEpochMillis,
                           String eventType, Map<String, Object> params, String locale, UUID userId) {
    /** Retains support for commands containing a ready-made text email. */
    public Notification(UUID id, String recipient, String subject, String body, long expiresAtEpochMillis) {
        this(id, recipient, subject, body, expiresAtEpochMillis, null, Map.of(), "ru", null);
    }
}
