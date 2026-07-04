package com.swiftpay.ledger.service;

import com.swiftpay.common.event.PaymentInitiatedEvent;
import com.swiftpay.ledger.model.Account;
import com.swiftpay.ledger.model.LedgerEntry;
import com.swiftpay.ledger.repository.AccountRepository;
import com.swiftpay.ledger.repository.LedgerEntryRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;

@Service
public class LedgerService {

    private static final Logger log = LoggerFactory.getLogger(LedgerService.class);
    private static final BigDecimal DEFAULT_INITIAL_BALANCE = new BigDecimal("1000.0000");

    private final AccountRepository accountRepository;
    private final LedgerEntryRepository ledgerEntryRepository;

    public LedgerService(AccountRepository accountRepository, LedgerEntryRepository ledgerEntryRepository) {
        this.accountRepository = accountRepository;
        this.ledgerEntryRepository = ledgerEntryRepository;
    }

    /**
     * Executes the P2P balance transfer atomically.
     * Pessimistic locking is used to prevent race conditions on balances.
     */
    @Transactional
    public void processTransfer(PaymentInitiatedEvent event) {
        String txId = event.transactionId();
        String senderId = event.senderId();
        String receiverId = event.receiverId();
        BigDecimal amount = event.amount();
        String currency = event.currency();

        log.info("Processing transfer in database: Tx={}, Sender={}, Receiver={}, Amount={} {}", 
                txId, senderId, receiverId, amount, currency);

        // Check if this Kafka event was already processed in the ledger (idempotence at ledger layer)
        List<LedgerEntry> existingEntries = ledgerEntryRepository.findByTransactionId(txId);
        if (!existingEntries.isEmpty()) {
            log.info("Ledger entry already exists for transaction {}, skipping duplicate processing.", txId);
            return;
        }

        // Lock accounts in a deterministic order to prevent deadlocks (lock smaller userId first)
        String firstLockUser = senderId.compareTo(receiverId) < 0 ? senderId : receiverId;
        String secondLockUser = senderId.compareTo(receiverId) < 0 ? receiverId : senderId;

        Account firstAccount = getOrCreateAccountWithLock(firstLockUser, currency);
        Account secondAccount = getOrCreateAccountWithLock(secondLockUser, currency);

        // Map back to sender and receiver
        Account sender = firstAccount.getUserId().equals(senderId) ? firstAccount : secondAccount;
        Account receiver = firstAccount.getUserId().equals(receiverId) ? firstAccount : secondAccount;

        // Perform balance validation inside the transaction
        if (sender.getBalance().compareTo(amount) < 0) {
            log.error("Insufficient funds in DB for user {}: balance is {}, required is {}", 
                    senderId, sender.getBalance(), amount);
            throw new IllegalArgumentException("Insufficient funds in account.");
        }

        // Check currency compatibility (basic check: currency must match)
        if (!sender.getCurrency().equalsIgnoreCase(currency) || !receiver.getCurrency().equalsIgnoreCase(currency)) {
            log.error("Currency mismatch: sender currency={}, receiver currency={}, payment currency={}", 
                    sender.getCurrency(), receiver.getCurrency(), currency);
            throw new IllegalArgumentException("Currency mismatch.");
        }

        // Execute Debit and Credit
        sender.setBalance(sender.getBalance().subtract(amount));
        receiver.setBalance(receiver.getBalance().add(amount));

        accountRepository.save(sender);
        accountRepository.save(receiver);

        // Save Audit Ledger Entries
        LedgerEntry debitEntry = new LedgerEntry(txId, senderId, "DEBIT", amount, currency);
        LedgerEntry creditEntry = new LedgerEntry(txId, receiverId, "CREDIT", amount, currency);

        ledgerEntryRepository.save(debitEntry);
        ledgerEntryRepository.save(creditEntry);

        log.info("Transfer completed successfully in DB for Tx={}. New Sender Bal={}, New Receiver Bal={}", 
                txId, sender.getBalance(), receiver.getBalance());
    }

    @Transactional(readOnly = true)
    public BigDecimal getBalance(String userId) {
        // Automatically create account with default balance if it doesn't exist
        return accountRepository.findByUserId(userId)
                .map(Account::getBalance)
                .orElseGet(() -> {
                    log.info("User {} not found, returning default initial balance: {}", userId, DEFAULT_INITIAL_BALANCE);
                    return DEFAULT_INITIAL_BALANCE;
                });
    }

    @Transactional(readOnly = true)
    public List<LedgerEntry> getHistory(String userId) {
        return ledgerEntryRepository.findByUserIdOrderByTimestampDesc(userId);
    }

    private Account getOrCreateAccountWithLock(String userId, String currency) {
        return accountRepository.findByUserIdWithLock(userId)
                .orElseGet(() -> {
                    log.info("Creating new account for user {} with initial balance {} {}", 
                            userId, DEFAULT_INITIAL_BALANCE, currency);
                    Account newAccount = new Account(userId, DEFAULT_INITIAL_BALANCE, currency);
                    return accountRepository.save(newAccount);
                });
    }
}
