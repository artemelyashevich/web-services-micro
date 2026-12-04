package com.elyashevich.rental_ms;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

record Rental(
    UUID id,
    UUID propertyId,
    UUID ownerId,
    UUID tenantId,
    LocalDate startDate,
    LocalDate endDate,
    long dailyPriceCents,
    long totalCents,
    Status status,
    UUID paymentId,
    Instant createdAt
) {
    enum Status {
        RESERVED,
        PAYMENT_PENDING,
        PAID,
        CANCELLED
    }
}
