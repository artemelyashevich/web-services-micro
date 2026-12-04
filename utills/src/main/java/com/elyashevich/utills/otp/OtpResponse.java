package com.elyashevich.utills.otp;

public record OtpResponse(String requestId, long expiresInSeconds, long resendAfterSeconds) {}
