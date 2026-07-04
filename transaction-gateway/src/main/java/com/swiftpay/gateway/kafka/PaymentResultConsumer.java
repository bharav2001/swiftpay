package com.swiftpay.gateway.kafka;

import com.swiftpay.common.event.PaymentCompletedEvent;
import com.swiftpay.common.event.PaymentFailedEvent;
import com.swiftpay.gateway.model.Payment;
import com.swiftpay.gateway.repository.PaymentRepository;
import com.swiftpay.gateway.service.IdempotencyService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

import java.util.Optional;

@Component
public class PaymentResultConsumer {

    private static final Logger log = LoggerFactory.getLogger(PaymentResultConsumer.class);

    private final PaymentRepository paymentRepository;
    private final IdempotencyService idempotencyService;

    public PaymentResultConsumer(PaymentRepository paymentRepository, IdempotencyService idempotencyService) {
        this.paymentRepository = paymentRepository;
        this.idempotencyService = idempotencyService;
    }

    @KafkaListener(topics = "payment-completed", groupId = "gateway-group")
    public void consumePaymentCompleted(PaymentCompletedEvent event) {
        log.info("Consuming PaymentCompletedEvent for transaction: {}", event.transactionId());
        
        Optional<Payment> optionalPayment = paymentRepository.findByTransactionId(event.transactionId());
        if (optionalPayment.isPresent()) {
            Payment payment = optionalPayment.get();
            payment.setStatus("COMPLETED");
            paymentRepository.save(payment);
            log.info("Payment transaction {} updated to COMPLETED in database", event.transactionId());
        } else {
            log.warn("Payment transaction {} not found in gateway database for completion", event.transactionId());
        }

        // Sync Redis idempotency state to completed
        idempotencyService.markComplete(event.transactionId());
    }

    @KafkaListener(topics = "payment-failed", groupId = "gateway-group")
    public void consumePaymentFailed(PaymentFailedEvent event) {
        log.warn("Consuming PaymentFailedEvent for transaction: {}, reason: {}", event.transactionId(), event.reason());

        Optional<Payment> optionalPayment = paymentRepository.findByTransactionId(event.transactionId());
        if (optionalPayment.isPresent()) {
            Payment payment = optionalPayment.get();
            payment.setStatus("FAILED");
            paymentRepository.save(payment);
            log.info("Payment transaction {} updated to FAILED in database", event.transactionId());
        } else {
            log.warn("Payment transaction {} not found in gateway database for failure update", event.transactionId());
        }

        // Sync Redis idempotency state to failed
        idempotencyService.markFailed(event.transactionId());
    }
}
