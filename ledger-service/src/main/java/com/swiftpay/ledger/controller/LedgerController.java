package com.swiftpay.ledger.controller;

import com.swiftpay.ledger.model.LedgerEntry;
import com.swiftpay.ledger.service.LedgerService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.List;

@RestController
@RequestMapping("/v1/ledger")
@Tag(name = "Ledger Service", description = "Endpoints for balance inquiries and transaction auditing")
public class LedgerController {

    private static final Logger log = LoggerFactory.getLogger(LedgerController.class);
    private final LedgerService ledgerService;

    public LedgerController(LedgerService ledgerService) {
        this.ledgerService = ledgerService;
    }

    @GetMapping("/balance/{userId}")
    @Operation(summary = "Get User Balance", description = "Retrieves the current balance of a specific user. Auto-creates account with default balance if not found.")
    public ResponseEntity<BigDecimal> getBalance(@PathVariable String userId) {
        log.info("REST Request to get balance for user: {}", userId);
        BigDecimal balance = ledgerService.getBalance(userId);
        return ResponseEntity.ok(balance);
    }

    @GetMapping("/history/{userId}")
    @Operation(summary = "Get Transaction History", description = "Retrieves a list of all debits and credits for a specific user, sorted by timestamp descending.")
    public ResponseEntity<List<LedgerEntry>> getHistory(@PathVariable String userId) {
        log.info("REST Request to get history for user: {}", userId);
        List<LedgerEntry> history = ledgerService.getHistory(userId);
        return ResponseEntity.ok(history);
    }
}
