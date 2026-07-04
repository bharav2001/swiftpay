package com.swiftpay.gateway.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

public record PaymentResponse(
    @JsonProperty("transaction_id")
    String transactionId,
    
    @JsonProperty("status")
    String status,
    
    @JsonProperty("message")
    String message
) {}
