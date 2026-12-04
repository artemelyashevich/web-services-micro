package com.elyashevich.internal;

import java.util.UUID;

public record PaymentResult(UUID paymentId, UUID rentalId, boolean paid) {
    public static final String QUEUE = "payments.result.v1";
}
