package com.elyashevich.user_ms.dto.auth;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CompleteRegistrationRequest(
    @NotBlank String confirmationToken,
    @NotBlank @Size(min = 8, max = 72) String password,
    @NotBlank @Size(max = 100) String firstName,
    @NotBlank @Size(max = 100) String lastName,
    @Size(max = 20) String phone,
    String avatarUrl
) {
}
