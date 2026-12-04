package com.elyashevich.internal;

import io.grpc.BindableService;
import io.grpc.Metadata;
import io.grpc.Server;
import io.grpc.ServerCall;
import io.grpc.ServerCallHandler;
import io.grpc.ServerInterceptor;
import io.grpc.Status;
import io.grpc.netty.shaded.io.grpc.netty.NettyServerBuilder;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

public final class GrpcServers {

    public static final Metadata.Key<String> TOKEN = Metadata.Key.of("x-internal-token", Metadata.ASCII_STRING_MARSHALLER);

    private GrpcServers() {
    }

    public static Server start(int port, String token, BindableService service) throws IOException {
        requireToken(token);
        byte[] expected = token.getBytes(StandardCharsets.US_ASCII);
        return NettyServerBuilder.forPort(port)
            .intercept(new ServerInterceptor() {
                @Override
                public <ReqT, RespT> ServerCall.Listener<ReqT> interceptCall(ServerCall<ReqT, RespT> call,
                        Metadata headers, ServerCallHandler<ReqT, RespT> next) {
                    String supplied = headers.get(TOKEN);
                    if (supplied == null ||
                            !MessageDigest.isEqual(expected, supplied.getBytes(StandardCharsets.US_ASCII))) {
                        call.close(Status.UNAUTHENTICATED, new Metadata());
                        return new ServerCall.Listener<>() { };
                    }
                    return next.startCall(call, headers);
                }
            })
            .addService(service)
            .build()
            .start();
    }

    public static void requireToken(String token) {
        if (token == null || !token.matches("[!-~]{24,}")) {
            throw new IllegalArgumentException("app.grpc.token must contain at least 24 printable ASCII characters");
        }
    }
}
