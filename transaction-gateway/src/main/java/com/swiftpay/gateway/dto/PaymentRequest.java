package com.swiftpay.gateway.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.math.BigDecimal;

public record PaymentRequest(
    @JsonProperty("transaction_id")
    String transactionId, // Can be sent in body, or fall back to Idempotency-Key header

    @NotBlank(message = "sender_id is required")
    @JsonProperty("sender_id")
    String senderId,

    @NotBlank(message = "receiver_id is required")
    @JsonProperty("receiver_id")
    String receiverId,

    @NotNull(message = "amount is required")
    @Positive(message = "amount must be greater than zero")
    @JsonProperty("amount")
    BigDecimal amount,

    @NotBlank(message = "currency is required")
    @JsonProperty("currency")
    String currency
) {}
