package com.elyashevich.utills.otp;

public record OtpConfirmationResponse(String confirmationToken, OtpType type, long expiresInSeconds) {}
