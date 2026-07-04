package com.swiftpay.ledger.service;

import com.swiftpay.common.event.PaymentInitiatedEvent;
import com.swiftpay.ledger.model.Account;
import com.swiftpay.ledger.model.LedgerEntry;
import com.swiftpay.ledger.repository.AccountRepository;
import com.swiftpay.ledger.repository.LedgerEntryRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Collections;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

class LedgerServiceTest {

    private AccountRepository accountRepository;
    private LedgerEntryRepository ledgerEntryRepository;
    private LedgerService ledgerService;

    @BeforeEach
    void setUp() {
        accountRepository = mock(AccountRepository.class);
        ledgerEntryRepository = mock(LedgerEntryRepository.class);
        ledgerService = new LedgerService(accountRepository, ledgerEntryRepository);
    }

    @Test
    void testProcessTransferSuccess() {
        // Prepare mock accounts
        Account sender = new Account("user_1", new BigDecimal("500.00"), "USD");
        Account receiver = new Account("user_2", new BigDecimal("100.00"), "USD");

        when(ledgerEntryRepository.findByTransactionId(anyString())).thenReturn(Collections.emptyList());
        when(accountRepository.findByUserIdWithLock("user_1")).thenReturn(Optional.of(sender));
        when(accountRepository.findByUserIdWithLock("user_2")).thenReturn(Optional.of(receiver));
        
        when(accountRepository.save(any(Account.class))).thenAnswer(invocation -> invocation.getArgument(0));

        PaymentInitiatedEvent event = new PaymentInitiatedEvent(
                "tx-123", "user_1", "user_2", new BigDecimal("200.00"), "USD", Instant.now()
        );

        ledgerService.processTransfer(event);

        // Assert balances updated
        assertEquals(new BigDecimal("300.00"), sender.getBalance());
        assertEquals(new BigDecimal("300.00"), receiver.getBalance());

        // Verify ledger entries recorded
        ArgumentCaptor<LedgerEntry> entryCaptor = ArgumentCaptor.forClass(LedgerEntry.class);
        verify(ledgerEntryRepository, times(2)).save(entryCaptor.capture());

        LedgerEntry debitEntry = entryCaptor.getAllValues().get(0);
        LedgerEntry creditEntry = entryCaptor.getAllValues().get(1);

        assertEquals("DEBIT", debitEntry.getType());
        assertEquals("user_1", debitEntry.getUserId());
        assertEquals(new BigDecimal("200.00"), debitEntry.getAmount());

        assertEquals("CREDIT", creditEntry.getType());
        assertEquals("user_2", creditEntry.getUserId());
        assertEquals(new BigDecimal("200.00"), creditEntry.getAmount());
    }

    @Test
    void testProcessTransferInsufficientFunds() {
        Account sender = new Account("user_1", new BigDecimal("50.00"), "USD");
        Account receiver = new Account("user_2", new BigDecimal("100.00"), "USD");

        when(ledgerEntryRepository.findByTransactionId(anyString())).thenReturn(Collections.emptyList());
        when(accountRepository.findByUserIdWithLock("user_1")).thenReturn(Optional.of(sender));
        when(accountRepository.findByUserIdWithLock("user_2")).thenReturn(Optional.of(receiver));

        PaymentInitiatedEvent event = new PaymentInitiatedEvent(
                "tx-123", "user_1", "user_2", new BigDecimal("200.00"), "USD", Instant.now()
        );

        assertThrows(IllegalArgumentException.class, () -> ledgerService.processTransfer(event));

        // Balances should not be updated
        assertEquals(new BigDecimal("50.00"), sender.getBalance());
        assertEquals(new BigDecimal("100.00"), receiver.getBalance());

        // Repositories should not have saved
        verify(accountRepository, never()).save(any(Account.class));
        verify(ledgerEntryRepository, never()).save(any(LedgerEntry.class));
    }
}
