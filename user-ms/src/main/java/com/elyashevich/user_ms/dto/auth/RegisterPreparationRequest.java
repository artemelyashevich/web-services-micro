package com.elyashevich.user_ms.dto.auth;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record RegisterPreparationRequest(@NotBlank @Email @Size(max = 255) String email) {
}
