package com.swiftpay.gateway.service;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;

@Service
public class IdempotencyService {

    private static final String KEY_PREFIX = "idempotency:payment:";
    private final StringRedisTemplate redisTemplate;

    public IdempotencyService(StringRedisTemplate redisTemplate) {
        this.redisTemplate = redisTemplate;
    }

    /**
     * Tries to reserve a transaction ID.
     * Returns true if successfully reserved, false if it has already been processed or is currently processing.
     */
    public boolean tryReserve(String transactionId) {
        String key = KEY_PREFIX + transactionId;
        // Atomically set the key only if it doesn't exist, expiring after 24 hours.
        Boolean success = redisTemplate.opsForValue().setIfAbsent(key, "PROCESSING", Duration.ofHours(24));
        return success != null && success;
    }

    /**
     * Marks the transaction status as COMPLETED in Redis.
     */
    public void markComplete(String transactionId) {
        String key = KEY_PREFIX + transactionId;
        redisTemplate.opsForValue().set(key, "COMPLETED", Duration.ofHours(24));
    }

    /**
     * Marks the transaction status as FAILED in Redis.
     */
    public void markFailed(String transactionId) {
        String key = KEY_PREFIX + transactionId;
        redisTemplate.opsForValue().set(key, "FAILED", Duration.ofHours(24));
    }

    /**
     * Deletes the idempotency key, allowing retries.
     */
    public void remove(String transactionId) {
        String key = KEY_PREFIX + transactionId;
        redisTemplate.delete(key);
    }
}
