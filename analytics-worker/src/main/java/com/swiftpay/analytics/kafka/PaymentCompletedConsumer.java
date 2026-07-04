package com.swiftpay.analytics.kafka;

import com.swiftpay.common.event.PaymentCompletedEvent;
import com.swiftpay.analytics.model.VolumeMetrics;
import com.swiftpay.analytics.repository.VolumeMetricsRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;

@Component
public class PaymentCompletedConsumer {

    private static final Logger log = LoggerFactory.getLogger(PaymentCompletedConsumer.class);
    private final VolumeMetricsRepository metricsRepository;

    public PaymentCompletedConsumer(VolumeMetricsRepository metricsRepository) {
        this.metricsRepository = metricsRepository;
    }

    @KafkaListener(topics = "payment-completed", groupId = "analytics-group")
    @Transactional
    public void consumePaymentCompleted(PaymentCompletedEvent event) {
        String currency = event.currency().toUpperCase();
        BigDecimal amount = event.amount();
        String txId = event.transactionId();

        log.info("Analytics consuming PaymentCompletedEvent for Tx={}, amount={} {}", txId, amount, currency);

        Optional<VolumeMetrics> optionalMetrics = metricsRepository.findById(currency);

        if (optionalMetrics.isPresent()) {
            VolumeMetrics metrics = optionalMetrics.get();
            metrics.setTotalVolume(metrics.getTotalVolume().add(amount));
            metrics.setTransactionCount(metrics.getTransactionCount() + 1);
            metrics.setLastTransactionAt(Instant.now());
            metricsRepository.save(metrics);
            log.info("Updated analytics for currency {}: volume={}, count={}", 
                    currency, metrics.getTotalVolume(), metrics.getTransactionCount());
        } else {
            VolumeMetrics metrics = new VolumeMetrics(currency, amount, 1L, Instant.now());
            metricsRepository.save(metrics);
            log.info("Created analytics record for new currency {}: volume={}, count=1", currency, amount);
        }
    }
}
