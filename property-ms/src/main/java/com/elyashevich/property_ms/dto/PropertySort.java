package com.elyashevich.property_ms.dto;

import org.springframework.data.domain.Sort;
import org.springframework.data.domain.Sort.Direction;

public enum PropertySort {
    NEWEST("createdAt", Direction.DESC),
    PRICE_ASC("dailyPriceCents", Direction.ASC),
    PRICE_DESC("dailyPriceCents", Direction.DESC);

    private final Sort order;

    PropertySort(String field, Direction direction) {
        order = Sort.by(direction, field).and(Sort.by("id"));
    }

    public Sort order() {
        return order;
    }
}
