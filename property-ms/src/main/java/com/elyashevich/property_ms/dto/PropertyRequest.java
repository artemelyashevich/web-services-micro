package com.elyashevich.property_ms.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record PropertyRequest(
    @NotBlank @Size(max = 160) String title,
    @NotBlank @Size(max = 4000) String description,
    @NotBlank @Size(max = 120) String city,
    @NotBlank @Size(max = 255) String address,
    @Min(50) @Max(99_999_999) long dailyPriceCents
) {
}
