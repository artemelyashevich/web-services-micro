package com.elyashevich.user_ms.dto.otp;

import com.elyashevich.utills.otp.OtpType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

public record VerifyOtpRequest(@NotBlank String requestId, @NotBlank @Pattern(regexp = "[0-9]{6}") String code,
                                @NotNull OtpType type) {
}
