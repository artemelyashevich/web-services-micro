package com.elyashevich.utills.lock.impl;

import com.elyashevich.dto.exception.AppException;
import com.elyashevich.dto.exception.AppExceptionCode;
import com.elyashevich.utills.lock.LockService;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;

@Slf4j
@RequiredArgsConstructor
public class RedissonLockServiceImpl implements LockService {

    private static final String KEY_PREFIX = "real-estate:lock:";

    private final RedissonClient redissonClient;

    @Override
    public <T> T tryWithLock(String lockName, Supplier<T> action, long waitMillis, long leaseMillis) {
        RLock lock = redissonClient.getLock(KEY_PREFIX + lockName);

        boolean acquired;
        try {
            acquired = lock.tryLock(waitMillis, leaseMillis, TimeUnit.MILLISECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while waiting for lock: " + lockName, e);
        }

        if (!acquired) {
            throw new AppException("Could not acquire lock: " + lockName, AppExceptionCode.EX409);
        }

        try {
            return action.get();
        } finally {
            try {
                if (lock.isHeldByCurrentThread()) {
                    lock.unlock();
                }
            } catch (Exception e) {
                log.warn("Failed to unlock {}, lease will expire", lockName, e);
            }
        }
    }
}
