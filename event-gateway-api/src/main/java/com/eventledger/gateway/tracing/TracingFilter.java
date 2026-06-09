package com.eventledger.gateway.tracing;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

@Component
@Slf4j
@RequiredArgsConstructor
public class TracingFilter extends OncePerRequestFilter {

    private final TracingService tracingService;
    private static final String TRACE_ID_HEADER = "X-Trace-Id";

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, 
                                     FilterChain filterChain) throws ServletException, IOException {
        try {
            // Check if trace ID exists in header, otherwise generate new one
            String traceId = request.getHeader(TRACE_ID_HEADER);
            if (traceId == null || traceId.isEmpty()) {
                traceId = tracingService.generateTraceId();
                log.info("Generated new trace ID: {} for request: {}", traceId, request.getRequestURI());
            } else {
                tracingService.setTraceId(traceId);
                log.info("Using existing trace ID: {} for request: {}", traceId, request.getRequestURI());
            }

            // Add trace ID to response header
            response.setHeader(TRACE_ID_HEADER, traceId);

            // Continue filter chain
            filterChain.doFilter(request, response);
        } finally {
            // Clean up thread local
            tracingService.clearTraceId();
        }
    }
}
