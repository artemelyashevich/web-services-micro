package com.elyashevich.communication_ms.grpc;

import com.elyashevich.dto.exception.AppException;
import com.elyashevich.internal.grpc.ConfirmOtpReply;
import com.elyashevich.internal.grpc.ConfirmOtpRequest;
import com.elyashevich.internal.grpc.ConsumeOtpReply;
import com.elyashevich.internal.grpc.ConsumeOtpRequest;
import com.elyashevich.internal.grpc.OtpGrpc;
import com.elyashevich.internal.grpc.PrepareOtpReply;
import com.elyashevich.internal.grpc.PrepareOtpRequest;
import com.elyashevich.internal.grpc.VerifyOtpReply;
import com.elyashevich.internal.grpc.VerifyOtpRequest;
import com.elyashevich.utills.otp.CheckOtpRequest;
import com.elyashevich.utills.otp.OtpConfirmationResponse;
import com.elyashevich.utills.otp.OtpResponse;
import com.elyashevich.utills.otp.OtpService;
import io.grpc.Status;
import io.grpc.StatusRuntimeException;
import io.grpc.stub.StreamObserver;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class OtpEndpoint extends OtpGrpc.OtpImplBase {

    private final OtpService otpService;

    @Override
    public void prepare(PrepareOtpRequest request, StreamObserver<PrepareOtpReply> observer) {
        UUID userId;
        try {
            userId = UUID.fromString(request.getUserId());
        } catch (IllegalArgumentException exception) {
            observer.onError(Status.INVALID_ARGUMENT.withDescription("Invalid user ID").asRuntimeException());
            return;
        }
        try {
            OtpResponse response = otpService.prepare(userId, request.getEmail(), toDomain(request.getType()));
            observer.onNext(PrepareOtpReply.newBuilder()
                .setRequestId(response.requestId())
                .setExpiresInSeconds(response.expiresInSeconds())
                .setResendAfterSeconds(response.resendAfterSeconds())
                .build());
            observer.onCompleted();
        } catch (AppException exception) {
            observer.onError(toStatus(exception));
        }
    }

    @Override
    public void verify(VerifyOtpRequest request, StreamObserver<VerifyOtpReply> observer) {
        try {
            UUID userId = otpService.verify(new CheckOtpRequest(request.getRequestId(), request.getCode()),
                toDomain(request.getType()));
            observer.onNext(VerifyOtpReply.newBuilder().setUserId(userId.toString()).build());
            observer.onCompleted();
        } catch (AppException exception) {
            observer.onError(toStatus(exception));
        }
    }

    @Override
    public void confirm(ConfirmOtpRequest request, StreamObserver<ConfirmOtpReply> observer) {
        try {
            OtpConfirmationResponse response = otpService.confirm(
                new CheckOtpRequest(request.getRequestId(), request.getCode()));
            observer.onNext(ConfirmOtpReply.newBuilder()
                .setConfirmationToken(response.confirmationToken())
                .setType(toProto(response.type()))
                .setExpiresInSeconds(response.expiresInSeconds())
                .build());
            observer.onCompleted();
        } catch (AppException exception) {
            observer.onError(toStatus(exception));
        }
    }

    @Override
    public void consume(ConsumeOtpRequest request, StreamObserver<ConsumeOtpReply> observer) {
        try {
            UUID userId = otpService.consumeConfirmation(request.getConfirmationToken(), toDomain(request.getType()));
            observer.onNext(ConsumeOtpReply.newBuilder().setUserId(userId.toString()).build());
            observer.onCompleted();
        } catch (AppException exception) {
            observer.onError(toStatus(exception));
        }
    }

    private static StatusRuntimeException toStatus(AppException exception) {
        Status status = switch (exception.getAppExceptionCode()) {
            case EX400, EX400_MALFORMED -> Status.INVALID_ARGUMENT;
            case EX401, EX429, EX429_IP_BLOCKED -> Status.FAILED_PRECONDITION;
            case EX404 -> Status.NOT_FOUND;
            default -> Status.UNAVAILABLE;
        };
        return status.withDescription(exception.getMessage()).asRuntimeException();
    }

    private static com.elyashevich.utills.otp.OtpType toDomain(com.elyashevich.internal.grpc.OtpType type) {
        return switch (type) {
            case EMAIL_VERIFICATION -> com.elyashevich.utills.otp.OtpType.EMAIL_VERIFICATION;
            case LOGIN -> com.elyashevich.utills.otp.OtpType.LOGIN;
            case UNRECOGNIZED -> throw Status.INVALID_ARGUMENT.withDescription("Invalid OTP type").asRuntimeException();
        };
    }

    private static com.elyashevich.internal.grpc.OtpType toProto(com.elyashevich.utills.otp.OtpType type) {
        return switch (type) {
            case EMAIL_VERIFICATION -> com.elyashevich.internal.grpc.OtpType.EMAIL_VERIFICATION;
            case LOGIN -> com.elyashevich.internal.grpc.OtpType.LOGIN;
        };
    }
}
