package com.elyashevich.user_ms.controller;

import com.elyashevich.user_ms.client.OtpGrpcClient;
import com.elyashevich.user_ms.dto.otp.ConsumeOtpRequest;
import com.elyashevich.user_ms.dto.otp.PrepareOtpRequest;
import com.elyashevich.user_ms.dto.otp.UserIdResponse;
import com.elyashevich.user_ms.dto.otp.VerifyOtpRequest;
import com.elyashevich.utills.otp.CheckOtpRequest;
import com.elyashevich.utills.otp.OtpConfirmationResponse;
import com.elyashevich.utills.otp.OtpResponse;
import io.grpc.Status;
import io.grpc.StatusRuntimeException;
import jakarta.validation.Valid;
import java.util.UUID;
import java.util.function.Supplier;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/v1/otp")
@RequiredArgsConstructor
public class OtpController {

    private final OtpGrpcClient otp;

    @PostMapping("/prepare")
    public OtpResponse prepare(@Valid @RequestBody PrepareOtpRequest request) {
        var reply = call(() -> otp.prepare(request.userId(), request.email(), request.type()));
        return new OtpResponse(reply.getRequestId(), reply.getExpiresInSeconds(), reply.getResendAfterSeconds());
    }

    @PostMapping("/verify")
    public UserIdResponse verify(@Valid @RequestBody VerifyOtpRequest request) {
        var reply = call(() -> otp.verify(request.requestId(), request.code(), request.type()));
        return new UserIdResponse(UUID.fromString(reply.getUserId()));
    }

    @PostMapping("/confirm")
    public OtpConfirmationResponse confirm(@Valid @RequestBody CheckOtpRequest request) {
        var reply = call(() -> otp.confirm(request.requestId(), request.code()));
        return new OtpConfirmationResponse(reply.getConfirmationToken(),
            reply.getType() == com.elyashevich.internal.grpc.OtpType.LOGIN
                ? com.elyashevich.utills.otp.OtpType.LOGIN
                : com.elyashevich.utills.otp.OtpType.EMAIL_VERIFICATION,
            reply.getExpiresInSeconds());
    }

    @PostMapping("/consume")
    public UserIdResponse consume(@Valid @RequestBody ConsumeOtpRequest request) {
        var reply = call(() -> otp.consume(request.confirmationToken(), request.type()));
        return new UserIdResponse(UUID.fromString(reply.getUserId()));
    }

    private static <T> T call(Supplier<T> call) {
        try {
            return call.get();
        } catch (StatusRuntimeException exception) {
            throw new ResponseStatusException(httpStatus(exception.getStatus().getCode()),
                exception.getStatus().getDescription(), exception);
        }
    }

    private static HttpStatus httpStatus(Status.Code code) {
        return switch (code) {
            case INVALID_ARGUMENT -> HttpStatus.BAD_REQUEST;
            case NOT_FOUND -> HttpStatus.NOT_FOUND;
            case FAILED_PRECONDITION -> HttpStatus.CONFLICT;
            case UNAVAILABLE -> HttpStatus.SERVICE_UNAVAILABLE;
            default -> HttpStatus.INTERNAL_SERVER_ERROR;
        };
    }
}
