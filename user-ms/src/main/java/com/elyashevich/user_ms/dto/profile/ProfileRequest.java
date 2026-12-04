package com.elyashevich.user_ms.dto.profile;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ProfileRequest(
    @NotBlank @Size(max = 100) String firstName,
    @NotBlank @Size(max = 100) String lastName,
    @Size(max = 20) String phone,
    @Size(max = 2048) String avatarUrl,
    @Size(max = 5000) String bio
) {
}
