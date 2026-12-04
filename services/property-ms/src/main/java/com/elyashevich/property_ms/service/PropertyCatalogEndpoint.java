package com.elyashevich.property_ms.service;

import com.elyashevich.internal.grpc.PropertyCatalogGrpc;
import com.elyashevich.internal.grpc.PropertyReply;
import com.elyashevich.internal.grpc.PropertyRequest;
import io.grpc.Status;
import io.grpc.stub.StreamObserver;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class PropertyCatalogEndpoint extends PropertyCatalogGrpc.PropertyCatalogImplBase {

    private final PropertyService service;

    @Override
    public void getProperty(PropertyRequest request, StreamObserver<PropertyReply> observer) {
        UUID id;
        try {
            id = UUID.fromString(request.getPropertyId());
        } catch (IllegalArgumentException exception) {
            observer.onError(Status.INVALID_ARGUMENT.withDescription("Invalid property ID").asRuntimeException());
            return;
        }
        service.findActive(id).ifPresentOrElse(property -> {
            observer.onNext(PropertyReply.newBuilder()
                .setPropertyId(property.getId().toString())
                .setOwnerId(property.getOwnerId().toString())
                .setDailyPriceCents(property.getDailyPriceCents())
                .build());
            observer.onCompleted();
        }, () -> observer.onError(Status.NOT_FOUND.withDescription("Property not found").asRuntimeException()));
    }
}
