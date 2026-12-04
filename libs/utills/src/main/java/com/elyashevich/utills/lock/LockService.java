package com.elyashevich.utills.lock;

import java.util.function.Supplier;

public interface LockService {

    <T> T tryWithLock(String lockName, Supplier<T> action, long waitMillis, long leaseMillis);
}
