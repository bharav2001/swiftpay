package com.swiftpay.common.event;

import java.math.BigDecimal;
import java.time.Instant;

public record PaymentInitiatedEvent(
    String transactionId,
    String senderId,
    String receiverId,
    BigDecimal amount,
    String currency,
    Instant timestamp
) {}
