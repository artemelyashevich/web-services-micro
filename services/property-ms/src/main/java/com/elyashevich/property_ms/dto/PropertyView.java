package com.elyashevich.property_ms.dto;

import com.elyashevich.property_ms.model.Property;
import java.time.Instant;
import java.util.UUID;

public record PropertyView(
    UUID id,
    UUID ownerId,
    String title,
    String description,
    String city,
    String address,
    long dailyPriceCents,
    Instant createdAt,
    Instant updatedAt
) {
    public static PropertyView from(Property property) {
        return new PropertyView(property.getId(), property.getOwnerId(), property.getTitle(),
            property.getDescription(), property.getCity(), property.getAddress(), property.getDailyPriceCents(),
            property.getCreatedAt(), property.getUpdatedAt());
    }
}
