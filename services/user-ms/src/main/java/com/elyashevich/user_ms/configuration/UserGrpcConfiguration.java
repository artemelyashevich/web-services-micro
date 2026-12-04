package com.elyashevich.user_ms.configuration;

import com.elyashevich.internal.GrpcServers;
import com.elyashevich.internal.grpc.UserDirectoryGrpc;
import com.elyashevich.internal.grpc.UserReply;
import com.elyashevich.internal.grpc.UserRequest;
import com.elyashevich.user_ms.repository.UserRepository;
import io.grpc.Server;
import io.grpc.Status;
import io.grpc.stub.StreamObserver;
import java.io.IOException;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
public class UserGrpcConfiguration {

    @Bean(destroyMethod = "shutdown")
    Server userGrpcServer(
        @Value("${app.grpc.port:9091}") int port,
        @Value("${app.grpc.token}") String token,
        UserRepository users
    ) throws IOException {
        return GrpcServers.start(port, token, new UserDirectoryGrpc.UserDirectoryImplBase() {
            @Override
            public void getUser(UserRequest request, StreamObserver<UserReply> response) {
                UUID userId;
                try {
                    userId = UUID.fromString(request.getUserId());
                } catch (IllegalArgumentException exception) {
                    response.onError(Status.INVALID_ARGUMENT.withDescription("Invalid user ID").asRuntimeException());
                    return;
                }
                if (!users.existsById(userId)) {
                    response.onError(Status.NOT_FOUND.withDescription("User not found").asRuntimeException());
                    return;
                }
                response.onNext(UserReply.newBuilder().setUserId(userId.toString()).build());
                response.onCompleted();
            }
        });
    }
}
