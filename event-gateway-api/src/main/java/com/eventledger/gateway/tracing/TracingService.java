package com.eventledger.gateway.tracing;

import io.opentelemetry.api.trace.Span;
import io.opentelemetry.api.trace.Tracer;
import io.opentelemetry.context.Context;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.UUID;

@Service
@Slf4j
public class TracingService {

    private final ThreadLocal<String> currentTraceId = new ThreadLocal<>();

    public String generateTraceId() {
        String traceId = UUID.randomUUID().toString();
        currentTraceId.set(traceId);
        log.debug("Generated trace ID: {}", traceId);
        return traceId;
    }

    public void setTraceId(String traceId) {
        currentTraceId.set(traceId);
    }

    public String getCurrentTraceId() {
        String traceId = currentTraceId.get();
        if (traceId == null) {
            traceId = generateTraceId();
        }
        return traceId;
    }

    public void clearTraceId() {
        currentTraceId.remove();
    }
}
