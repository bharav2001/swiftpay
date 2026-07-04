package com.swiftpay.gateway.controller;

import com.swiftpay.common.event.PaymentInitiatedEvent;
import com.swiftpay.gateway.dto.PaymentRequest;
import com.swiftpay.gateway.dto.PaymentResponse;
import com.swiftpay.gateway.model.Payment;
import com.swiftpay.gateway.repository.PaymentRepository;
import com.swiftpay.gateway.service.BalanceCacheService;
import com.swiftpay.gateway.service.IdempotencyService;
import com.swiftpay.gateway.kafka.PaymentEventProducer;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;

@RestController
@RequestMapping("/v1/payments")
@Tag(name = "Payment Gateway", description = "Endpoints for initiating and tracking P2P transactions")
public class PaymentController {

    private static final Logger log = LoggerFactory.getLogger(PaymentController.class);

    private final IdempotencyService idempotencyService;
    private final BalanceCacheService balanceCacheService;
    private final PaymentRepository paymentRepository;
    private final PaymentEventProducer eventProducer;

    public PaymentController(IdempotencyService idempotencyService,
                             BalanceCacheService balanceCacheService,
                             PaymentRepository paymentRepository,
                             PaymentEventProducer eventProducer) {
        this.idempotencyService = idempotencyService;
        this.balanceCacheService = balanceCacheService;
        this.paymentRepository = paymentRepository;
        this.eventProducer = eventProducer;
    }

    @PostMapping
    @Operation(
        summary = "Initiate P2P Payment",
        description = "Submits a new peer-to-peer payment transaction. Validates balance, ensures idempotency, and begins processing."
    )
    @ApiResponse(responseCode = "202", description = "Payment accepted and processing", content = @Content(schema = @Schema(implementation = PaymentResponse.class)))
    @ApiResponse(responseCode = "400", description = "Bad request, missing parameters, or insufficient balance", content = @Content(schema = @Schema(implementation = PaymentResponse.class)))
    @ApiResponse(responseCode = "409", description = "Duplicate transaction ID", content = @Content(schema = @Schema(implementation = PaymentResponse.class)))
    public ResponseEntity<PaymentResponse> initiatePayment(
            @Valid @RequestBody PaymentRequest request,
            @Parameter(description = "Optional idempotency key header. Fallback if transaction_id is missing in body.")
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKeyHeader) {

        // Resolve transaction ID from body or header
        String txId = request.transactionId();
        if (txId == null || txId.isBlank()) {
            txId = idempotencyKeyHeader;
        }

        if (txId == null || txId.isBlank()) {
            log.warn("Payment request rejected: Missing transaction_id in body and Idempotency-Key header");
            return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                    .body(new PaymentResponse(null, "REJECTED", "transaction_id or Idempotency-Key header is required"));
        }

        log.info("Received payment request for transaction: {}, sender: {}, receiver: {}, amount: {}", 
                txId, request.senderId(), request.receiverId(), request.amount());

        // 1. Idempotency Check in Redis
        if (!idempotencyService.tryReserve(txId)) {
            log.warn("Idempotency breach: Transaction {} already processed or is processing", txId);
            return ResponseEntity.status(HttpStatus.CONFLICT)
                    .body(new PaymentResponse(txId, "DUPLICATE", "Transaction is already being processed or has completed"));
        }

        // Double check database to prevent duplicates on Redis flush/expire
        Optional<Payment> existingPayment = paymentRepository.findByTransactionId(txId);
        if (existingPayment.isPresent()) {
            log.warn("Database duplicate check failed: Transaction {} exists in Postgres", txId);
            idempotencyService.markComplete(txId); // sync state back to Redis
            return ResponseEntity.status(HttpStatus.CONFLICT)
                    .body(new PaymentResponse(txId, "DUPLICATE", "Transaction has already been recorded in database"));
        }

        try {
            // 2. Validate Sender Balance
            BigDecimal balance = balanceCacheService.getBalance(request.senderId());
            if (balance.compareTo(request.amount()) < 0) {
                log.warn("Insufficient funds for user {}: balance is {}, requested amount is {}", 
                        request.senderId(), balance, request.amount());
                // Release the lock to allow retry with a different amount or after depositing funds
                idempotencyService.remove(txId);
                return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                        .body(new PaymentResponse(txId, "INSUFFICIENT_FUNDS", 
                                String.format("Insufficient funds. Available balance: %s", balance.toPlainString())));
            }

            // 3. Save to database with PENDING status
            Payment payment = new Payment();
            payment.setTransactionId(txId);
            payment.setSenderId(request.senderId());
            payment.setReceiverId(request.receiverId());
            payment.setAmount(request.amount());
            payment.setCurrency(request.currency());
            payment.setStatus("PENDING");
            paymentRepository.save(payment);

            // 4. Emit PaymentInitiated event to Kafka
            PaymentInitiatedEvent event = new PaymentInitiatedEvent(
                    txId,
                    request.senderId(),
                    request.receiverId(),
                    request.amount(),
                    request.currency(),
                    Instant.now()
            );
            eventProducer.sendPaymentInitiated(event);

            log.info("Payment transaction {} initiated successfully, status: PENDING", txId);
            return ResponseEntity.status(HttpStatus.ACCEPTED)
                    .body(new PaymentResponse(txId, "PENDING", "Payment processing initiated"));

        } catch (Exception e) {
            log.error("Failed to initiate payment for transaction {}: {}", txId, e.getMessage(), e);
            // Evict idempotency lock to allow retries
            idempotencyService.remove(txId);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(new PaymentResponse(txId, "FAILED", "System error: " + e.getMessage()));
        }
    }

    @GetMapping("/{transactionId}")
    @Operation(summary = "Get Payment Status", description = "Retrieves the status of a specific payment request.")
    public ResponseEntity<Payment> getPaymentStatus(@PathVariable String transactionId) {
        return paymentRepository.findByTransactionId(transactionId)
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }
}
