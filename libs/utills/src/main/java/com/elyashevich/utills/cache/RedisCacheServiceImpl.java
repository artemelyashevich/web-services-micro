package com.elyashevich.utills.cache;

import com.elyashevich.dto.cache.CacheKey;
import com.elyashevich.dto.cache.CacheType;
import com.elyashevich.dto.exception.AppException;
import com.elyashevich.dto.exception.AppExceptionCode;
import com.elyashevich.dto.user.UserSession;
import com.elyashevich.utills.JsonHelper;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.connection.RedisConnection;
import org.springframework.data.redis.core.Cursor;
import org.springframework.data.redis.core.ScanOptions;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.data.redis.core.script.RedisScript;

@Slf4j
@RequiredArgsConstructor
public class RedisCacheServiceImpl implements CacheService {

    private static final String KEY_PREFIX = "lapa:";

    private static final Duration DEFAULT_TTL = Duration.ofMinutes(30);

    private static final RedisScript<Long> INCREMENT_SCRIPT = new DefaultRedisScript<>(
        "local count = redis.call('incr', KEYS[1]) if count == 1 then redis.call('pexpire', KEYS[1], ARGV[1]) end return count",
        Long.class
    );

    private static final RedisScript<String> REPLACE_SESSION = new DefaultRedisScript<>("""
        local previous = redis.call('get', KEYS[1])
        redis.call('psetex', KEYS[1], ARGV[1], ARGV[2])
        redis.call('psetex', KEYS[2], ARGV[1], ARGV[3])
        return previous
        """, String.class);

    private static final RedisScript<String> DELETE_SESSION = new DefaultRedisScript<>("""
        local previous = redis.call('get', KEYS[1])
        if ARGV[1] and previous ~= ARGV[1] then return nil end
        redis.call('del', KEYS[1], KEYS[2])
        return previous
        """, String.class);

    private static final RedisScript<Long> REFRESH_SESSION = new DefaultRedisScript<>("""
        if redis.call('get', KEYS[1]) ~= ARGV[1] then return 0 end
        local ttl = redis.call('pttl', KEYS[2])
        if ttl <= 0 then return 0 end
        redis.call('psetex', KEYS[2], ttl, ARGV[2])
        return 1
        """, Long.class);

    private final StringRedisTemplate redisTemplate;

    @Override
    @SuppressWarnings("unchecked")
    public <T> Optional<T> get(CacheType cacheType, Object key) {
        String redisKey = buildKey(cacheType, key);
        return (Optional<T>) read(cacheType, key, redisKey, redisTemplate.opsForValue().get(redisKey));
    }

    @Override
    public List<Optional<?>> getAll(Object key, CacheType... cacheTypes) {
        List<String> redisKeys = Arrays.stream(cacheTypes).map(cacheType -> buildKey(cacheType, key)).toList();
        List<String> values = redisTemplate.opsForValue().multiGet(redisKeys);
        List<Optional<?>> result = new ArrayList<>(cacheTypes.length);
        for (int i = 0; i < cacheTypes.length; i++) {
            result.add(read(cacheTypes[i], key, redisKeys.get(i), values == null ? null : values.get(i)));
        }
        return result;
    }

    private Optional<?> read(CacheType cacheType, Object key, String redisKey, String json) {
        if (json == null) {
            log.trace("Cache MISS. cache={}, key={}", cacheType, key);
            return Optional.empty();
        }
        try {
            Object value = JsonHelper.fromJson(json, cacheType.getType());
            log.trace("Cache HIT. cache={}, key={}", cacheType, key);
            return Optional.ofNullable(value);
        } catch (AppException e) {
            // An entry written by an older class version must not break the request: treat it as a miss
            log.warn("Cache entry is unreadable, evicting. cache={}, key={}", cacheType, key);
            redisTemplate.delete(redisKey);
            return Optional.empty();
        }
    }

    @Override
    @SuppressWarnings("unchecked")
    public <T> Optional<T> getAndDelete(CacheType cacheType, Object key) {
        String json = redisTemplate.opsForValue().getAndDelete(buildKey(cacheType, key));
        if (json == null) {
            return Optional.empty();
        }
        try {
            return Optional.ofNullable((T) JsonHelper.fromJson(json, cacheType.getType()));
        } catch (AppException e) {
            log.warn("Cache entry is unreadable. cache={}, key={}", cacheType, key);
            return Optional.empty();
        }
    }

    @Override
    public <T> T getOrElse(CacheType cacheType, Object key, Supplier<T> loader) {
        Optional<T> cached = get(cacheType, key);
        if (cached.isPresent()) {
            return cached.get();
        }

        T loaded = loader.get();
        if (loaded == null) {
            throw new AppException(AppExceptionCode.EX500);
        }
        put(cacheType, key, loaded);
        return loaded;
    }

    @Override
    public <T> T getOrLoad(CacheType cacheType, Object key, Duration ttl, Supplier<T> loader) {
        Optional<T> cached;
        try {
            cached = get(cacheType, key);
        } catch (DataAccessException e) {
            log.warn("Cache is unavailable, loading from the source. cache={}, key={}: {}", cacheType, key, e.toString());
            return loader.get();
        }
        if (cached.isPresent()) {
            return cached.get();
        }
        T loaded = loader.get();
        try {
            put(cacheType, key, loaded, ttl);
        } catch (DataAccessException e) {
            log.warn("Cache is unavailable, value is not stored. cache={}, key={}: {}", cacheType, key, e.toString());
        }
        return loaded;
    }

    @Override
    public void put(CacheType cacheType, Object key, Object value) {
        put(cacheType, key, value, DEFAULT_TTL);
    }

    @Override
    public void put(CacheType cacheType, Object key, Object value, Duration ttl) {
        requireNonNullValue(cacheType, key, value);

        String redisKey = buildKey(cacheType, key);

        String json = JsonHelper.toJson(value);

        redisTemplate.opsForValue().set(redisKey, json, ttl);

        log.trace("Cache PUT. cache={}, key={}, ttl={}", cacheType, key, ttl);
    }

    @Override
    public void evict(CacheType cacheType, Object key) {
        redisTemplate.delete(buildKey(cacheType, key));
        log.trace("Cache EVICT. cache={}, key={}", cacheType, key);
    }

    @Override
    public Optional<String> replaceUserSession(String userId, String token, UserSession session, Duration ttl) {
        String previous = redisTemplate.execute(REPLACE_SESSION, sessionKeys(userId),
            Long.toString(ttl.toMillis()), JsonHelper.toJson(token), JsonHelper.toJson(session));
        return Optional.ofNullable(previous).map(value -> (String) JsonHelper.fromJson(value, String.class));
    }

    @Override
    public Optional<String> deleteUserSession(String userId) {
        String previous = redisTemplate.execute(DELETE_SESSION, sessionKeys(userId));
        return Optional.ofNullable(previous).map(value -> (String) JsonHelper.fromJson(value, String.class));
    }

    @Override
    public Optional<String> deleteUserSession(String userId, String expectedToken) {
        String previous = redisTemplate.execute(DELETE_SESSION, sessionKeys(userId), JsonHelper.toJson(expectedToken));
        return Optional.ofNullable(previous).map(value -> (String) JsonHelper.fromJson(value, String.class));
    }

    @Override
    public boolean refreshUserSession(String userId, String expectedToken, UserSession session) {
        return Long.valueOf(1).equals(redisTemplate.execute(REFRESH_SESSION, sessionKeys(userId),
            JsonHelper.toJson(expectedToken), JsonHelper.toJson(session)));
    }

    private List<String> sessionKeys(String userId) {
        return List.of(buildKey(CacheType.USER_ACTIVE_TOKEN, userId), buildKey(CacheType.USER_SESSION, userId));
    }

    @Override
    public void clear(CacheType cacheType) {
        redisTemplate.delete(KEY_PREFIX + cacheType.name());

        ScanOptions options = ScanOptions.scanOptions()
            .match(KEY_PREFIX + cacheType.name() + ":*")
            .count(1000)
            .build();

        try (RedisConnection connection = Objects.requireNonNull(
            redisTemplate.getConnectionFactory()
        ).getConnection()) {

            List<byte[]> keysToDelete = new ArrayList<>();

            try (Cursor<byte[]> cursor = connection.scan(options)) {
                cursor.forEachRemaining(keysToDelete::add);
            }

            if (!keysToDelete.isEmpty()) {
                connection.keyCommands().del(keysToDelete.toArray(byte[][]::new));
            }

        } catch (Exception e) {
            log.error("Cache CLEAR failed. cache={}", cacheType, e);
            throw new RuntimeException("Failed to clear cache: " + cacheType, e);
        }

        log.trace("Cache CLEAR. cache={}", cacheType);
    }

    @Override
    public boolean putIfAbsent(CacheType cacheType, Object key, Object value, Duration ttl) {
        requireNonNullValue(cacheType, key, value);

        String redisKey = buildKey(cacheType, key);

        String json = JsonHelper.toJson(value);

        Boolean success = redisTemplate.opsForValue().setIfAbsent(redisKey, json, ttl);

        if (Boolean.TRUE.equals(success)) {
            log.trace("Cache ACQUIRED. cache={}, key={}", cacheType, key);
        }

        return Boolean.TRUE.equals(success);
    }

    @Override
    public boolean putIfAbsent(CacheType cacheType, Object key, Object value) {
        return putIfAbsent(cacheType, key, value, DEFAULT_TTL);
    }

    @Override
    public boolean contains(CacheType cacheType, Object key) {
        return Boolean.TRUE.equals(
            redisTemplate.hasKey(
                buildKey(cacheType, key)
            )
        );
    }

    @Override
    public long increment(CacheType cacheType, Object key, Duration window) {
        String redisKey = buildKey(cacheType, key);

        Long count = redisTemplate.execute(INCREMENT_SCRIPT, List.of(redisKey), String.valueOf(window.toMillis()));
        if (count == null) {
            log.warn("Cache INCR returned null, failing open. cache={}, key={}", cacheType, key);
            return 0L;
        }

        log.trace("Cache INCR. cache={}, key={}, count={}", cacheType, key, count);
        return count;
    }

    @Override
    public Duration getRemainingTtl(CacheType cacheType, Object key) {
        Long seconds = redisTemplate.getExpire(buildKey(cacheType, key), TimeUnit.SECONDS);
        if (seconds == null || seconds < 0) {
            return Duration.ZERO;
        }
        return Duration.ofSeconds(seconds);
    }

    @Override
    public Optional<String> findJson(CacheType cacheType, Object key) {
        return Optional.ofNullable(redisTemplate.opsForValue().get(buildKey(cacheType, key)));
    }

    @Override
    public List<CacheKey> findKeys(CacheType cacheType, int limit) {
        ScanOptions options = ScanOptions.scanOptions()
            .match(KEY_PREFIX + (cacheType == null ? "*" : cacheType.name() + ":*"))
            .count(1000)
            .build();
        List<CacheKey> keys = new ArrayList<>();
        try (Cursor<String> cursor = redisTemplate.scan(options)) {
            while (cursor.hasNext() && keys.size() < limit) {
                parseKey(cursor.next()).ifPresent(keys::add);
            }
        }
        return keys;
    }

    private Optional<CacheKey> parseKey(String redisKey) {
        String withoutPrefix = redisKey.substring(KEY_PREFIX.length());
        int separator = withoutPrefix.indexOf(':');
        if (separator < 0) {
            return Optional.empty();
        }
        String typeName = withoutPrefix.substring(0, separator);
        return Arrays.stream(CacheType.values())
            .filter(type -> type.name().equals(typeName))
            .findFirst()
            .map(type -> new CacheKey(type, withoutPrefix.substring(separator + 1)));
    }

    private String buildKey(CacheType cacheType, Object key) {
        return KEY_PREFIX + cacheType.name() + ":" + key;
    }

    private void requireNonNullValue(CacheType cacheType, Object key, Object value) {
        if (value == null) {
            throw new IllegalArgumentException(
                String.format(
                    "Cache value must not be null. cache=%s, key=%s",
                    cacheType,
                    key
                )
            );
        }
    }
}
