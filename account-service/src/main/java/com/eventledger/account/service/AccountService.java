package com.eventledger.account.service;

import com.eventledger.account.dto.AccountResponse;
import com.eventledger.account.dto.TransactionRequest;
import com.eventledger.account.dto.TransactionResponse;
import com.eventledger.account.model.Account;
import com.eventledger.account.model.Transaction;
import com.eventledger.account.repository.AccountRepository;
import com.eventledger.account.repository.TransactionRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;

@Service
@Slf4j
@RequiredArgsConstructor
public class AccountService {

    private final AccountRepository accountRepository;
    private final TransactionRepository transactionRepository;

    @Transactional
    public TransactionResponse applyTransaction(String accountId, TransactionRequest request) {
        String traceId = request.getTraceId();
        log.info("Applying transaction: {} to account: {} with traceId: {}", 
            request.getEventId(), accountId, traceId);

        // Check for duplicate transaction (idempotency at account service level)
        if (transactionRepository.existsByEventId(request.getEventId())) {
            log.info("Duplicate transaction detected: {} with traceId: {}", 
                request.getEventId(), traceId);
            
            Transaction existingTxn = transactionRepository.findByEventId(request.getEventId())
                .orElseThrow();
            Account account = existingTxn.getAccount();
            
            return TransactionResponse.builder()
                .eventId(request.getEventId())
                .accountId(accountId)
                .balance(account.getBalance())
                .status("DUPLICATE")
                .message("Transaction already processed")
                .traceId(traceId)
                .build();
        }

        // Get or create account
        Account account = accountRepository.findByAccountId(accountId)
            .orElseGet(() -> createAccount(accountId, request.getCurrency()));

        // Create transaction
        Transaction transaction = Transaction.builder()
            .eventId(request.getEventId())
            .account(account)
            .type(Transaction.TransactionType.valueOf(request.getType()))
            .amount(request.getAmount())
            .currency(request.getCurrency())
            .eventTimestamp(Instant.parse(request.getEventTimestamp()))
            .traceId(traceId)
            .build();

        // Apply transaction to account balance
        account.applyTransaction(transaction);
        account.addTransaction(transaction);

        // Save
        accountRepository.save(account);
        log.info("Transaction applied successfully. New balance: {} for account: {} with traceId: {}", 
            account.getBalance(), accountId, traceId);

        return TransactionResponse.builder()
            .eventId(request.getEventId())
            .accountId(accountId)
            .balance(account.getBalance())
            .status("SUCCESS")
            .message("Transaction processed successfully")
            .traceId(traceId)
            .build();
    }

    public AccountResponse getAccountBalance(String accountId) {
        log.info("Fetching balance for account: {}", accountId);
        
        Account account = accountRepository.findByAccountId(accountId)
            .orElseThrow(() -> new AccountNotFoundException("Account not found: " + accountId));

        return AccountResponse.from(account, 0);
    }

    public AccountResponse getAccountDetails(String accountId) {
        log.info("Fetching details for account: {}", accountId);
        
        Account account = accountRepository.findByAccountId(accountId)
            .orElseThrow(() -> new AccountNotFoundException("Account not found: " + accountId));

        return AccountResponse.from(account, 10); // Return last 10 transactions
    }

    private Account createAccount(String accountId, String currency) {
        log.info("Creating new account: {}", accountId);
        
        Account account = Account.builder()
            .accountId(accountId)
            .balance(BigDecimal.ZERO)
            .currency(currency)
            .build();
        
        return accountRepository.save(account);
    }

    public static class AccountNotFoundException extends RuntimeException {
        public AccountNotFoundException(String message) {
            super(message);
        }
    }
}
