package com.eventledger.gateway.controller;

import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.actuate.health.Health;
import org.springframework.boot.actuate.health.HealthIndicator;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import javax.sql.DataSource;
import java.sql.Connection;
import java.util.HashMap;
import java.util.Map;

@RestController
@Slf4j
@RequiredArgsConstructor
public class HealthController {

    private final DataSource dataSource;
    private final CircuitBreakerRegistry circuitBreakerRegistry;

    @GetMapping("/health")
    public ResponseEntity<Map<String, Object>> health() {
        Map<String, Object> health = new HashMap<>();
        
        // Service status
        health.put("status", "UP");
        health.put("service", "event-gateway-api");
        health.put("timestamp", System.currentTimeMillis());

        // Database health
        boolean dbHealthy = checkDatabaseHealth();
        health.put("database", dbHealthy ? "UP" : "DOWN");

        // Circuit breaker status
        try {
            var accountServiceCB = circuitBreakerRegistry.circuitBreaker("accountService");
            health.put("accountServiceCircuitBreaker", accountServiceCB.getState().toString());
        } catch (Exception e) {
            health.put("accountServiceCircuitBreaker", "UNKNOWN");
        }

        boolean isHealthy = dbHealthy;
        return ResponseEntity
            .status(isHealthy ? 200 : 503)
            .body(health);
    }

    private boolean checkDatabaseHealth() {
        try (Connection connection = dataSource.getConnection()) {
            return connection.isValid(2);
        } catch (Exception e) {
            log.error("Database health check failed", e);
            return false;
        }
    }
}
