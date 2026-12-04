package com.elyashevich.property_ms.dto;

import com.elyashevich.property_ms.model.Property;
import java.util.List;
import org.springframework.data.domain.Page;

public record PropertyPage(List<PropertyView> items, int page, int size, long totalElements, int totalPages) {

    public static PropertyPage from(Page<Property> result) {
        return new PropertyPage(result.map(PropertyView::from).getContent(), result.getNumber(), result.getSize(),
            result.getTotalElements(), result.getTotalPages());
    }
}
