package com.elyashevich.internal;

import java.util.UUID;

public record PaymentRequest(UUID paymentId, UUID rentalId, UUID tenantId, UUID ownerId, long amountCents) {
    public static final String QUEUE = "payments.request.v1";
}
