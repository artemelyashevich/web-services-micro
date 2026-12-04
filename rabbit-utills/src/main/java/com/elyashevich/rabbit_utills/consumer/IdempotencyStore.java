package com.elyashevich.rabbit_utills.consumer;

import java.time.Duration;

public interface IdempotencyStore {
    enum Claim { ACQUIRED, COMPLETED, BUSY }
    Claim claim(String key, String owner, Duration lease);
    boolean complete(String key, String owner, Duration retention);
    boolean release(String key, String owner);
}
