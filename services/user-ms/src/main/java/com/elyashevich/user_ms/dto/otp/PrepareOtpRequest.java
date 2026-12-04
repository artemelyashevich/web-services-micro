package com.elyashevich.user_ms.dto.otp;

import com.elyashevich.utills.otp.OtpType;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.util.UUID;

public record PrepareOtpRequest(@NotNull UUID userId, @NotBlank @Email String email, @NotNull OtpType type) {
}
