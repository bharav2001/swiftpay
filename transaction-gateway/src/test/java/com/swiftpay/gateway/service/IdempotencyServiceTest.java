package com.swiftpay.gateway.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.time.Duration;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class IdempotencyServiceTest {

    private StringRedisTemplate redisTemplate;
    private ValueOperations<String, String> valueOperations;
    private IdempotencyService idempotencyService;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        redisTemplate = mock(StringRedisTemplate.class);
        valueOperations = mock(ValueOperations.class);
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        idempotencyService = new IdempotencyService(redisTemplate);
    }

    @Test
    void testTryReserveSuccess() {
        when(valueOperations.setIfAbsent(anyString(), anyString(), any(Duration.class))).thenReturn(true);

        boolean reserved = idempotencyService.tryReserve("tx-123");

        assertTrue(reserved);
        verify(valueOperations).setIfAbsent(eq("idempotency:payment:tx-123"), eq("PROCESSING"), eq(Duration.ofHours(24)));
    }

    @Test
    void testTryReserveFailure() {
        when(valueOperations.setIfAbsent(anyString(), anyString(), any(Duration.class))).thenReturn(false);

        boolean reserved = idempotencyService.tryReserve("tx-123");

        assertFalse(reserved);
    }

    @Test
    void testMarkComplete() {
        idempotencyService.markComplete("tx-123");
        verify(valueOperations).set(eq("idempotency:payment:tx-123"), eq("COMPLETED"), eq(Duration.ofHours(24)));
    }

    @Test
    void testRemove() {
        idempotencyService.remove("tx-123");
        verify(redisTemplate).delete(eq("idempotency:payment:tx-123"));
    }
}
