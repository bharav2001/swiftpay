package com.swiftpay.ledger.kafka;

import com.swiftpay.common.event.PaymentCompletedEvent;
import com.swiftpay.common.event.PaymentFailedEvent;
import com.swiftpay.common.event.PaymentInitiatedEvent;
import com.swiftpay.ledger.service.LedgerService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;

@Component
public class PaymentInitiatedConsumer {

    private static final Logger log = LoggerFactory.getLogger(PaymentInitiatedConsumer.class);
    private static final String BALANCE_KEY_PREFIX = "balance:";

    private final LedgerService ledgerService;
    private final LedgerEventProducer eventProducer;
    private final StringRedisTemplate redisTemplate;

    public PaymentInitiatedConsumer(LedgerService ledgerService,
                                    LedgerEventProducer eventProducer,
                                    StringRedisTemplate redisTemplate) {
        this.ledgerService = ledgerService;
        this.eventProducer = eventProducer;
        this.redisTemplate = redisTemplate;
    }

    @KafkaListener(
        topics = "payment-initiated",
        groupId = "ledger-group",
        containerFactory = "kafkaListenerContainerFactory"
    )
    public void consumePaymentInitiated(PaymentInitiatedEvent event) {
        String txId = event.transactionId();
        log.info("Consuming PaymentInitiatedEvent for transaction: {}", txId);

        try {
            // 1. Process transfer in DB (atomic & transactional)
            ledgerService.processTransfer(event);

            // 2. Fetch new balances and update Redis cache
            updateRedisBalanceCache(event.senderId());
            updateRedisBalanceCache(event.receiverId());

            // 3. Emit PaymentCompleted event
            PaymentCompletedEvent completedEvent = new PaymentCompletedEvent(
                    txId,
                    event.senderId(),
                    event.receiverId(),
                    event.amount(),
                    event.currency(),
                    Instant.now()
            );
            eventProducer.sendPaymentCompleted(completedEvent);
            log.info("Transaction {} processed successfully, completion event emitted", txId);

        } catch (IllegalArgumentException e) {
            log.warn("Business validation error for transaction {}: {}", txId, e.getMessage());
            
            // Emit PaymentFailed event for business failures (e.g. Insufficient Funds)
            PaymentFailedEvent failedEvent = new PaymentFailedEvent(
                    txId,
                    event.senderId(),
                    event.receiverId(),
                    event.amount(),
                    event.currency(),
                    e.getMessage(),
                    Instant.now()
            );
            eventProducer.sendPaymentFailed(failedEvent);

        } catch (Exception e) {
            log.error("Transient/System error processing transaction {}: {}. Throwing exception to trigger Kafka retry.", 
                    txId, e.getMessage(), e);
            // Throw exception to trigger Kafka consumer retry mechanism (DB down, etc.)
            throw e;
        }
    }

    private void updateRedisBalanceCache(String userId) {
        try {
            BigDecimal balance = ledgerService.getBalance(userId);
            String key = BALANCE_KEY_PREFIX + userId;
            redisTemplate.opsForValue().set(key, balance.toPlainString(), Duration.ofMinutes(10));
            log.debug("Updated Redis balance cache for user {} to {}", userId, balance);
        } catch (Exception e) {
            log.error("Failed to update Redis balance cache for user {}: {}", userId, e.getMessage());
            // Do not fail the transaction if cache update fails; database is the source of truth
        }
    }
}
