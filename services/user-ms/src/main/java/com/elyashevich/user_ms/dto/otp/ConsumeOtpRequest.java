package com.elyashevich.user_ms.dto.otp;

import com.elyashevich.utills.otp.OtpType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record ConsumeOtpRequest(@NotBlank String confirmationToken, @NotNull OtpType type) {
}
