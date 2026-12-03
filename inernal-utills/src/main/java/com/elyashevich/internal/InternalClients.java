package com.elyashevich.internal;

import com.elyashevich.internal.grpc.PropertyCatalogGrpc;
import com.elyashevich.internal.grpc.PropertyReply;
import com.elyashevich.internal.grpc.PropertyRequest;
import com.elyashevich.internal.grpc.UserDirectoryGrpc;
import com.elyashevich.internal.grpc.UserReply;
import com.elyashevich.internal.grpc.UserRequest;
import io.grpc.ManagedChannel;
import io.grpc.ManagedChannelBuilder;
import io.grpc.Metadata;
import io.grpc.stub.MetadataUtils;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

public final class InternalClients implements AutoCloseable {

    private final ManagedChannel usersChannel;
    private final ManagedChannel propertiesChannel;
    private final UserDirectoryGrpc.UserDirectoryBlockingStub users;
    private final PropertyCatalogGrpc.PropertyCatalogBlockingStub properties;

    public InternalClients(String usersTarget, String propertiesTarget, String token) {
        GrpcServers.requireToken(token);
        Metadata headers = new Metadata();
        headers.put(GrpcServers.TOKEN, token);
        var interceptor = MetadataUtils.newAttachHeadersInterceptor(headers);
        usersChannel = ManagedChannelBuilder.forTarget(usersTarget).usePlaintext().intercept(interceptor).build();
        propertiesChannel = ManagedChannelBuilder.forTarget(propertiesTarget).usePlaintext().intercept(interceptor).build();
        users = UserDirectoryGrpc.newBlockingStub(usersChannel);
        properties = PropertyCatalogGrpc.newBlockingStub(propertiesChannel);
    }

    public UserReply getUser(UUID id) {
        return users.withDeadlineAfter(2, TimeUnit.SECONDS)
            .getUser(UserRequest.newBuilder().setUserId(id.toString()).build());
    }

    public PropertyReply getProperty(UUID id) {
        return properties.withDeadlineAfter(2, TimeUnit.SECONDS)
            .getProperty(PropertyRequest.newBuilder().setPropertyId(id.toString()).build());
    }

    @Override
    public void close() {
        usersChannel.shutdownNow();
        propertiesChannel.shutdownNow();
    }
}
