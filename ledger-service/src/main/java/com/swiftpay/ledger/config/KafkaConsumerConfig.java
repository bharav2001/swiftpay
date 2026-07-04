package com.swiftpay.ledger.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.ConcurrentKafkaListenerContainerFactory;
import org.springframework.kafka.core.ConsumerFactory;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.util.backoff.BackOff;
import org.springframework.util.backoff.FixedBackOff;

@Configuration
public class KafkaConsumerConfig {

    private static final Logger log = LoggerFactory.getLogger(KafkaConsumerConfig.class);

    @Bean
    public ConcurrentKafkaListenerContainerFactory<String, Object> kafkaListenerContainerFactory(
            ConsumerFactory<String, Object> consumerFactory) {
        
        ConcurrentKafkaListenerContainerFactory<String, Object> factory =
                new ConcurrentKafkaListenerContainerFactory<>();
        factory.setConsumerFactory(consumerFactory);
        
        // Configure Custom Retry Error Handler for Resilience
        factory.setCommonErrorHandler(customErrorHandler());
        
        return factory;
    }

    @Bean
    public DefaultErrorHandler customErrorHandler() {
        // BackOff: 2 seconds interval, max 3 retries (total 4 attempts)
        BackOff backOff = new FixedBackOff(2000L, 3);
        
        DefaultErrorHandler errorHandler = new DefaultErrorHandler((record, exception) -> {
            log.error("Kafka consumer exhausted all retries for record key: {} on partition: {}. Error: {}",
                    record.key(), record.partition(), exception.getMessage());
        }, backOff);

        // Add non-retryable exception types so we fail fast and don't retry them
        errorHandler.addNotRetryableExceptions(IllegalArgumentException.class);
        errorHandler.addNotRetryableExceptions(NullPointerException.class);

        return errorHandler;
    }
}
