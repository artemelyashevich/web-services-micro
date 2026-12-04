package com.elyashevich.utills.cache;

import com.elyashevich.dto.cache.CacheKey;
import com.elyashevich.dto.cache.CacheType;
import com.elyashevich.dto.user.UserSession;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;


public interface CacheService {

    <T> Optional<T> get(CacheType cacheType, Object key);

    <T> Optional<T> getAndDelete(CacheType cacheType, Object key);

    List<Optional<?>> getAll(Object key, CacheType... cacheTypes);

    <T> T getOrElse(CacheType cacheType, Object key, Supplier<T> loader);

    <T> T getOrLoad(CacheType cacheType, Object key, Duration ttl, Supplier<T> loader);

    void put(CacheType cacheType, Object key, Object value);

    void put(CacheType cacheType, Object key, Object value, Duration ttl);

    void evict(CacheType cacheType, Object key);

    Optional<String> replaceUserSession(String userId, String token, UserSession session, Duration ttl);

    Optional<String> deleteUserSession(String userId);

    Optional<String> deleteUserSession(String userId, String expectedToken);

    boolean refreshUserSession(String userId, String expectedToken, UserSession session);

    void clear(CacheType cacheType);

    boolean putIfAbsent(CacheType cacheType, Object key, Object value, Duration ttl);

    boolean putIfAbsent(CacheType cacheType, Object key, Object value);

    boolean contains(CacheType cacheType, Object key);

    long increment(CacheType cacheType, Object key, Duration window);

    Duration getRemainingTtl(CacheType cacheType, Object key);

    Optional<String> findJson(CacheType cacheType, Object key);

    List<CacheKey> findKeys(CacheType cacheType, int limit);
}