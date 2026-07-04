package com.swiftpay.gateway.kafka;

import com.swiftpay.common.event.PaymentInitiatedEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

@Component
public class PaymentEventProducer {

    private static final Logger log = LoggerFactory.getLogger(PaymentEventProducer.class);
    private static final String INITIATED_TOPIC = "payment-initiated";

    private final KafkaTemplate<String, Object> kafkaTemplate;

    public PaymentEventProducer(KafkaTemplate<String, Object> kafkaTemplate) {
        this.kafkaTemplate = kafkaTemplate;
    }

    public void sendPaymentInitiated(PaymentInitiatedEvent event) {
        log.info("Publishing PaymentInitiatedEvent to Kafka topic '{}' for transaction: {}", INITIATED_TOPIC, event.transactionId());
        // Use transactionId as the message key to guarantee order preservation in Kafka partitions
        kafkaTemplate.send(INITIATED_TOPIC, event.transactionId(), event);
    }
}
