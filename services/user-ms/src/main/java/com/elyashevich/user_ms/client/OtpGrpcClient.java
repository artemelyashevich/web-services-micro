package com.elyashevich.user_ms.client;

import com.elyashevich.internal.GrpcServers;
import com.elyashevich.internal.grpc.ConfirmOtpReply;
import com.elyashevich.internal.grpc.ConfirmOtpRequest;
import com.elyashevich.internal.grpc.ConsumeOtpReply;
import com.elyashevich.internal.grpc.ConsumeOtpRequest;
import com.elyashevich.internal.grpc.OtpGrpc;
import com.elyashevich.internal.grpc.PrepareOtpReply;
import com.elyashevich.internal.grpc.PrepareOtpRequest;
import com.elyashevich.internal.grpc.VerifyOtpReply;
import com.elyashevich.internal.grpc.VerifyOtpRequest;
import com.elyashevich.utills.otp.OtpType;
import io.grpc.ManagedChannel;
import io.grpc.ManagedChannelBuilder;
import io.grpc.Metadata;
import io.grpc.stub.MetadataUtils;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

public final class OtpGrpcClient implements AutoCloseable {

    private final ManagedChannel channel;
    private final OtpGrpc.OtpBlockingStub otp;

    public OtpGrpcClient(String target, String token) {
        GrpcServers.requireToken(token);
        Metadata headers = new Metadata();
        headers.put(GrpcServers.TOKEN, token);
        channel = ManagedChannelBuilder.forTarget(target).usePlaintext()
            .intercept(MetadataUtils.newAttachHeadersInterceptor(headers)).build();
        otp = OtpGrpc.newBlockingStub(channel);
    }

    public PrepareOtpReply prepare(UUID userId, String email, OtpType type) {
        return otp.withDeadlineAfter(2, TimeUnit.SECONDS).prepare(PrepareOtpRequest.newBuilder()
            .setUserId(userId.toString()).setEmail(email).setType(toProto(type)).build());
    }

    public VerifyOtpReply verify(String requestId, String code, OtpType type) {
        return otp.withDeadlineAfter(2, TimeUnit.SECONDS).verify(VerifyOtpRequest.newBuilder()
            .setRequestId(requestId).setCode(code).setType(toProto(type)).build());
    }

    public ConfirmOtpReply confirm(String requestId, String code) {
        return otp.withDeadlineAfter(2, TimeUnit.SECONDS).confirm(ConfirmOtpRequest.newBuilder()
            .setRequestId(requestId).setCode(code).build());
    }

    public ConsumeOtpReply consume(String confirmationToken, OtpType type) {
        return otp.withDeadlineAfter(2, TimeUnit.SECONDS).consume(ConsumeOtpRequest.newBuilder()
            .setConfirmationToken(confirmationToken).setType(toProto(type)).build());
    }

    private static com.elyashevich.internal.grpc.OtpType toProto(OtpType type) {
        return switch (type) {
            case EMAIL_VERIFICATION -> com.elyashevich.internal.grpc.OtpType.EMAIL_VERIFICATION;
            case LOGIN -> com.elyashevich.internal.grpc.OtpType.LOGIN;
        };
    }

    @Override
    public void close() {
        channel.shutdownNow();
    }
}
