package com.swiftpay.gateway.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.math.BigDecimal;
import java.time.Duration;

@Service
public class BalanceCacheService {

    private static final Logger log = LoggerFactory.getLogger(BalanceCacheService.class);
    private static final String BALANCE_KEY_PREFIX = "balance:";

    private final StringRedisTemplate redisTemplate;
    private final RestClient restClient;

    public BalanceCacheService(StringRedisTemplate redisTemplate, 
                               @Value("${ledger.service.url}") String ledgerServiceUrl) {
        this.redisTemplate = redisTemplate;
        this.restClient = RestClient.builder()
                .baseUrl(ledgerServiceUrl)
                .build();
    }

    /**
     * Checks the balance of a user. Checks Redis first; if miss, queries Ledger Service.
     */
    public BigDecimal getBalance(String userId) {
        String key = BALANCE_KEY_PREFIX + userId;
        String cachedValue = redisTemplate.opsForValue().get(key);

        if (cachedValue != null) {
            log.debug("Cache hit for user {} balance: {}", userId, cachedValue);
            return new BigDecimal(cachedValue);
        }

        log.debug("Cache miss for user {}, querying Ledger Service...", userId);
        try {
            BigDecimal balance = restClient.get()
                    .uri("/v1/ledger/balance/{userId}", userId)
                    .retrieve()
                    .body(BigDecimal.class);

            if (balance != null) {
                // Cache the retrieved balance in Redis for 10 minutes.
                redisTemplate.opsForValue().set(key, balance.toPlainString(), Duration.ofMinutes(10));
                return balance;
            }
        } catch (Exception e) {
            log.error("Failed to fetch balance from Ledger Service for user {}: {}", userId, e.getMessage());
            // In a real production system we would fail. 
            // For hackathon/demo resilience, we can fallback to a cached value if available 
            // or throw an exception. Let's throw a service unavailable exception.
            throw new RuntimeException("Ledger Service is unavailable to verify balance: " + e.getMessage(), e);
        }

        throw new RuntimeException("Could not retrieve balance for user: " + userId);
    }

    /**
     * Evicts or updates the cached balance in Redis.
     */
    public void evictBalance(String userId) {
        String key = BALANCE_KEY_PREFIX + userId;
        redisTemplate.delete(key);
        log.debug("Evicted balance cache for user {}", userId);
    }
}
