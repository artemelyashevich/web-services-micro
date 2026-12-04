package com.elyashevich.utills.communication;

import com.elyashevich.utills.otp.CheckOtpRequest;
import com.elyashevich.utills.otp.OtpType;
import java.util.UUID;

/** Internal RPC command; deadline prevents queued mutations after the caller times out. */
public record OtpCommand(Operation operation, UUID userId, String email, OtpType type,
                         CheckOtpRequest request, String confirmationToken, long deadlineEpochMillis) {
    public enum Operation { PREPARE, VERIFY, CONFIRM, CONSUME }
}
