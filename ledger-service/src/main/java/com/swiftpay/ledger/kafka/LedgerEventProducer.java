package com.swiftpay.ledger.kafka;

import com.swiftpay.common.event.PaymentCompletedEvent;
import com.swiftpay.common.event.PaymentFailedEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

@Component
public class LedgerEventProducer {

    private static final Logger log = LoggerFactory.getLogger(LedgerEventProducer.class);

    private static final String COMPLETED_TOPIC = "payment-completed";
    private static final String FAILED_TOPIC = "payment-failed";

    private final KafkaTemplate<String, Object> kafkaTemplate;

    public LedgerEventProducer(KafkaTemplate<String, Object> kafkaTemplate) {
        this.kafkaTemplate = kafkaTemplate;
    }

    public void sendPaymentCompleted(PaymentCompletedEvent event) {
        log.info("Publishing PaymentCompletedEvent to Kafka for transaction: {}", event.transactionId());
        kafkaTemplate.send(COMPLETED_TOPIC, event.transactionId(), event);
    }

    public void sendPaymentFailed(PaymentFailedEvent event) {
        log.warn("Publishing PaymentFailedEvent to Kafka for transaction: {}, reason: {}", event.transactionId(), event.reason());
        kafkaTemplate.send(FAILED_TOPIC, event.transactionId(), event);
    }
}
