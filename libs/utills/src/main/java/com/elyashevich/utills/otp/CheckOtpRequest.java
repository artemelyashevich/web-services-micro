package com.elyashevich.utills.otp;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
public record CheckOtpRequest(@NotBlank String requestId, @NotBlank @Pattern(regexp = "[0-9]{6}") String code) {}
