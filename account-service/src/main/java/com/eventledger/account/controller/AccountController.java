package com.eventledger.account.controller;

import com.eventledger.account.dto.AccountResponse;
import com.eventledger.account.dto.TransactionRequest;
import com.eventledger.account.dto.TransactionResponse;
import com.eventledger.account.service.AccountService;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/accounts")
@Slf4j
public class AccountController {

    private final AccountService accountService;
    private final Counter transactionCounter;

    public AccountController(AccountService accountService, MeterRegistry meterRegistry) {
        this.accountService = accountService;
        this.transactionCounter = Counter.builder("transactions.processed")
            .description("Number of transactions processed")
            .register(meterRegistry);
    }

    @PostMapping("/{accountId}/transactions")
    public ResponseEntity<TransactionResponse> applyTransaction(
            @PathVariable String accountId,
            @Valid @RequestBody TransactionRequest request,
            HttpServletRequest httpRequest) {
        
        // Extract trace ID from header
        String traceId = httpRequest.getHeader("X-Trace-Id");
        if (traceId != null) {
            request.setTraceId(traceId);
            MDC.put("traceId", traceId);
        }
        
        log.info("Received transaction request for account: {} with traceId: {}", accountId, traceId);
        
        TransactionResponse response = accountService.applyTransaction(accountId, request);
        transactionCounter.increment();
        
        MDC.clear();
        return ResponseEntity.status(HttpStatus.OK).body(response);
    }

    @GetMapping("/{accountId}/balance")
    public ResponseEntity<AccountResponse> getBalance(@PathVariable String accountId) {
        log.info("Fetching balance for account: {}", accountId);
        AccountResponse response = accountService.getAccountBalance(accountId);
        return ResponseEntity.ok(response);
    }

    @GetMapping("/{accountId}")
    public ResponseEntity<AccountResponse> getAccountDetails(@PathVariable String accountId) {
        log.info("Fetching details for account: {}", accountId);
        AccountResponse response = accountService.getAccountDetails(accountId);
        return ResponseEntity.ok(response);
    }
}
