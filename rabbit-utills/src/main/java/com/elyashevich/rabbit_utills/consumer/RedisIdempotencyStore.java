package com.elyashevich.rabbit_utills.consumer;

import java.time.Duration;
import java.util.List;
import java.util.Objects;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.data.redis.core.script.RedisScript;

public class RedisIdempotencyStore implements IdempotencyStore {
    private static final RedisScript<Long> CLAIM = new DefaultRedisScript<>("""
        local value = redis.call('get', KEYS[1])
        if value == 'done' then return 2 end
        if value then return 0 end
        redis.call('psetex', KEYS[1], ARGV[2], 'processing:' .. ARGV[1])
        return 1
        """, Long.class);
    private static final RedisScript<Long> COMPLETE = new DefaultRedisScript<>("""
        if redis.call('get', KEYS[1]) ~= 'processing:' .. ARGV[1] then return 0 end
        redis.call('psetex', KEYS[1], ARGV[2], 'done')
        return 1
        """, Long.class);
    private static final RedisScript<Long> RELEASE = new DefaultRedisScript<>("""
        if redis.call('get', KEYS[1]) ~= 'processing:' .. ARGV[1] then return 0 end
        return redis.call('del', KEYS[1])
        """, Long.class);

    private final StringRedisTemplate redis;

    public RedisIdempotencyStore(StringRedisTemplate redis) {
        this.redis = Objects.requireNonNull(redis);
    }

    @Override
    public Claim claim(String key, String owner, Duration lease) {
        validate(key, owner);
        Long result = redis.execute(CLAIM, List.of(key), owner, millis(lease));
        if (result == null) throw new IllegalStateException("Idempotency store unavailable");
        return switch (result.intValue()) {
            case 1 -> Claim.ACQUIRED;
            case 2 -> Claim.COMPLETED;
            case 0 -> Claim.BUSY;
            default -> throw new IllegalStateException("Invalid claim response");
        };
    }

    @Override
    public boolean complete(String key, String owner, Duration retention) {
        validate(key, owner);
        Long result = redis.execute(COMPLETE, List.of(key), owner, millis(retention));
        if (result == null) throw new IllegalStateException("Idempotency store unavailable");
        return result == 1;
    }

    @Override
    public boolean release(String key, String owner) {
        validate(key, owner);
        Long result = redis.execute(RELEASE, List.of(key), owner);
        if (result == null) throw new IllegalStateException("Idempotency store unavailable");
        return result == 1;
    }

    private static String millis(Duration duration) {
        long millis = Objects.requireNonNull(duration).toMillis();
        if (millis <= 0) throw new IllegalArgumentException("Claim duration must be positive");
        return Long.toString(millis);
    }

    private static void validate(String key, String owner) {
        if (key == null || key.isBlank() || owner == null || owner.isBlank()) {
            throw new IllegalArgumentException("Claim key and owner are required");
        }
    }
}
