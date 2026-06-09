package com.eventledger.gateway;

import com.eventledger.gateway.client.AccountServiceClient;
import com.eventledger.gateway.client.TransactionRequest;
import com.eventledger.gateway.client.TransactionResponse;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestTemplate;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.concurrent.CompletableFuture;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

@SpringBootTest
public class ResilienceTest {

    @Autowired
    private AccountServiceClient accountServiceClient;

    @MockBean
    private RestTemplate restTemplate;

    @Autowired
    private CircuitBreakerRegistry circuitBreakerRegistry;

    @Test
    public void testCircuitBreaker_OpensAfterFailures() throws Exception {
        // Mock Account Service to fail
        when(restTemplate.exchange(anyString(), any(), any(), any(Class.class)))
            .thenThrow(new ResourceAccessException("Service unavailable"));

        TransactionRequest request = TransactionRequest.builder()
            .eventId("evt-cb-001")
            .type("CREDIT")
            .amount(BigDecimal.valueOf(100))
            .currency("USD")
            .eventTimestamp(Instant.now().toString())
            .traceId("trace-001")
            .build();

        // Trigger failures to open circuit breaker
        for (int i = 0; i < 10; i++) {
            try {
                CompletableFuture<TransactionResponse> future = 
                    accountServiceClient.applyTransaction("acct-123", request, "trace-001");
                TransactionResponse response = future.join();
                
                // Fallback should return PENDING status
                assertEquals("PENDING", response.getStatus());
            } catch (Exception e) {
                // Some calls may throw exceptions before circuit opens
            }
        }

        // Verify circuit breaker opened
        CircuitBreaker circuitBreaker = circuitBreakerRegistry.circuitBreaker("accountService");
        // Circuit should be in OPEN or HALF_OPEN state after failures
        assertTrue(
            circuitBreaker.getState() == CircuitBreaker.State.OPEN ||
            circuitBreaker.getState() == CircuitBreaker.State.HALF_OPEN,
            "Circuit breaker should be open after multiple failures"
        );
    }

    @Test
    public void testCircuitBreaker_FallbackResponse() {
        // Mock Account Service to fail
        when(restTemplate.exchange(anyString(), any(), any(), any(Class.class)))
            .thenThrow(new ResourceAccessException("Connection timeout"));

        TransactionRequest request = TransactionRequest.builder()
            .eventId("evt-fb-001")
            .type("CREDIT")
            .amount(BigDecimal.valueOf(50))
            .currency("USD")
            .eventTimestamp(Instant.now().toString())
            .traceId("trace-fallback")
            .build();

        CompletableFuture<TransactionResponse> future = 
            accountServiceClient.applyTransaction("acct-456", request, "trace-fallback");
        TransactionResponse response = future.join();

        // Verify fallback response
        assertNotNull(response);
        assertEquals("PENDING", response.getStatus());
        assertEquals("evt-fb-001", response.getEventId());
        assertTrue(response.getMessage().contains("temporarily unavailable"));
    }
}
