package com.elyashevich.rabbit_utills.consumer;

import com.elyashevich.rabbit_utills.codec.RabbitJsonCodec;
import java.time.Duration;
import java.util.Objects;
import java.util.UUID;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.core.Message;

public abstract class AbstractIdempotentRabbitConsumer<T> {
    private final RabbitJsonCodec codec;
    private final Class<T> type;
    private final IdempotencyStore store;
    private final String namespace;
    private final Duration lease;

    protected AbstractIdempotentRabbitConsumer(RabbitJsonCodec codec, Class<T> type, IdempotencyStore store,
                                                String namespace, Duration lease) {
        this.codec = Objects.requireNonNull(codec);
        this.type = Objects.requireNonNull(type);
        this.store = Objects.requireNonNull(store);
        if (namespace == null || namespace.isBlank() || lease.toMillis() <= 0) {
            throw new IllegalArgumentException("A consumer namespace and positive lease are required");
        }
        this.namespace = namespace;
        this.lease = lease;
    }

    protected abstract String messageId(T value);
    protected abstract long expiresAtEpochMillis(T value);
    protected void validate(T value) {}
    protected abstract void process(T value);

    public final void consume(Message message) {
        String key = null;
        String owner = UUID.randomUUID().toString();
        boolean acquired = false;
        try {
            T value = decode(message);
            validate(value);
            String id = messageId(value);
            if (id == null || id.isBlank() || id.length() > 255) throw new IllegalArgumentException();
            String headerId = message.getMessageProperties().getMessageId();
            if (headerId != null && !headerId.equals(id)) throw new IllegalArgumentException();
            long expiry = expiresAtEpochMillis(value);
            if (expiry <= System.currentTimeMillis()) return;
            key = namespace + ":" + id;
            IdempotencyStore.Claim claim = store.claim(key, owner, lease);
            if (claim == IdempotencyStore.Claim.COMPLETED) return;
            if (claim != IdempotencyStore.Claim.ACQUIRED) throw new IllegalStateException();
            acquired = true;
            process(value);
            Duration retention = Duration.ofMillis(Math.max(1, expiry - System.currentTimeMillis()));
            if (!store.complete(key, owner, retention)) throw new IllegalStateException();
            acquired = false;
        } catch (RuntimeException exception) {
            if (acquired) {
                try {
                    store.release(key, owner);
                } catch (RuntimeException ignored) {
                    // The lease expires independently; never expose storage/message details.
                }
            }
            throw new AmqpRejectAndDontRequeueException("RabbitMQ message processing failed", exception);
        }
    }

    private T decode(Message message) {
        try {
            return Objects.requireNonNull(codec.decode(message.getBody(), type));
        } catch (RuntimeException exception) {
            throw new IllegalArgumentException(exception);
        }
    }
}
