package com.elyashevich.utills.otp;

import java.util.UUID;
/** Single-use OTP challenges and confirmation tokens backed by Redis. */
public interface OtpService {
    OtpResponse prepare(UUID userId, String email, OtpType type);
    UUID verify(CheckOtpRequest request, OtpType type);
    OtpConfirmationResponse confirm(CheckOtpRequest request);
    UUID consumeConfirmation(String token, OtpType type);
}
