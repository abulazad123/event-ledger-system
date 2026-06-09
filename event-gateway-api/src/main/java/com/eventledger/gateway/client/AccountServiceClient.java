package com.eventledger.gateway.client;

import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import io.github.resilience4j.timelimiter.annotation.TimeLimiter;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;

import java.util.concurrent.CompletableFuture;

@Component
@Slf4j
public class AccountServiceClient {

    private final RestTemplate restTemplate;
    private final String accountServiceUrl;

    public AccountServiceClient(
            RestTemplate restTemplate,
            @Value("${account.service.url:http://localhost:8081}") String accountServiceUrl) {
        this.restTemplate = restTemplate;
        this.accountServiceUrl = accountServiceUrl;
    }

    @CircuitBreaker(name = "accountService", fallbackMethod = "applyTransactionFallback")
    @TimeLimiter(name = "accountService")
    public CompletableFuture<TransactionResponse> applyTransaction(
            String accountId, TransactionRequest request, String traceId) {
        
        return CompletableFuture.supplyAsync(() -> {
            log.info("Calling Account Service for account: {} with traceId: {}", accountId, traceId);
            
            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);
            headers.set("X-Trace-Id", traceId);
            
            HttpEntity<TransactionRequest> entity = new HttpEntity<>(request, headers);
            
            String url = accountServiceUrl + "/accounts/" + accountId + "/transactions";
            
            try {
                ResponseEntity<TransactionResponse> response = restTemplate.exchange(
                    url,
                    HttpMethod.POST,
                    entity,
                    TransactionResponse.class
                );
                
                log.info("Account Service response: {} for traceId: {}", 
                    response.getStatusCode(), traceId);
                
                return response.getBody();
            } catch (Exception e) {
                log.error("Error calling Account Service for traceId: {}: {}", traceId, e.getMessage());
                throw new AccountServiceException("Failed to apply transaction to account", e);
            }
        });
    }

    private CompletableFuture<TransactionResponse> applyTransactionFallback(
            String accountId, TransactionRequest request, String traceId, Exception e) {
        
        log.error("Circuit breaker activated for Account Service. TraceId: {}, Error: {}", 
            traceId, e.getMessage());
        
        return CompletableFuture.completedFuture(
            TransactionResponse.builder()
                .eventId(request.getEventId())
                .accountId(accountId)
                .status("PENDING")
                .message("Account Service temporarily unavailable. Transaction will be processed later.")
                .build()
        );
    }

    public static class AccountServiceException extends RuntimeException {
        public AccountServiceException(String message, Throwable cause) {
            super(message, cause);
        }
    }
}
