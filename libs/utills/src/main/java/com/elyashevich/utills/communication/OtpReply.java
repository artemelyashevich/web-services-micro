package com.elyashevich.utills.communication;

import com.elyashevich.dto.exception.AppExceptionCode;
import com.elyashevich.utills.otp.OtpConfirmationResponse;
import com.elyashevich.utills.otp.OtpResponse;
import java.util.UUID;

/** Only stable error codes cross the broker; exception details never do. */
public record OtpReply(AppExceptionCode error, OtpResponse prepared, UUID userId,
                       OtpConfirmationResponse confirmation) {}
