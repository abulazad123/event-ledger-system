package com.eventledger.gateway.service;

import com.eventledger.gateway.client.AccountServiceClient;
import com.eventledger.gateway.client.TransactionRequest;
import com.eventledger.gateway.client.TransactionResponse;
import com.eventledger.gateway.dto.EventRequest;
import com.eventledger.gateway.dto.EventResponse;
import com.eventledger.gateway.model.Event;
import com.eventledger.gateway.repository.EventRepository;
import com.eventledger.gateway.tracing.TracingService;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Collectors;

@Service
@Slf4j
@RequiredArgsConstructor
public class EventService {

    private final EventRepository eventRepository;
    private final AccountServiceClient accountServiceClient;
    private final TracingService tracingService;
    private final ObjectMapper objectMapper = new ObjectMapper();

    @Transactional
    public EventResponse createEvent(EventRequest request) {
        String traceId = tracingService.getCurrentTraceId();
        log.info("Processing event: {} for account: {} with traceId: {}", 
            request.getEventId(), request.getAccountId(), traceId);

        // Check for duplicate (idempotency)
        Optional<Event> existingEvent = eventRepository.findByEventId(request.getEventId());
        if (existingEvent.isPresent()) {
            log.info("Duplicate event detected: {} with traceId: {}", request.getEventId(), traceId);
            return EventResponse.duplicate(existingEvent.get());
        }

        // Create and save event
        Event event = Event.builder()
            .eventId(request.getEventId())
            .accountId(request.getAccountId())
            .type(request.getEventType())
            .amount(request.getAmount())
            .currency(request.getCurrency())
            .eventTimestamp(Instant.parse(request.getEventTimestamp()))
            .metadata(serializeMetadata(request.getMetadata()))
            .traceId(traceId)
            .build();

        event = eventRepository.save(event);
        log.info("Event saved: {} with traceId: {}", event.getEventId(), traceId);

        // Apply transaction to Account Service asynchronously
        TransactionRequest transactionRequest = TransactionRequest.builder()
            .eventId(request.getEventId())
            .type(request.getType())
            .amount(request.getAmount())
            .currency(request.getCurrency())
            .eventTimestamp(request.getEventTimestamp())
            .traceId(traceId)
            .build();

        try {
            CompletableFuture<TransactionResponse> future = accountServiceClient.applyTransaction(
                request.getAccountId(), transactionRequest, traceId);
            
            TransactionResponse transactionResponse = future.join();
            log.info("Transaction applied successfully for event: {} with traceId: {}", 
                event.getEventId(), traceId);
        } catch (Exception e) {
            log.error("Failed to apply transaction for event: {} with traceId: {}: {}", 
                event.getEventId(), traceId, e.getMessage());
            // Event is still saved - this provides idempotency
        }

        return EventResponse.from(event);
    }

    public EventResponse getEventById(String eventId) {
        String traceId = tracingService.getCurrentTraceId();
        log.info("Fetching event: {} with traceId: {}", eventId, traceId);

        Event event = eventRepository.findByEventId(eventId)
            .orElseThrow(() -> new EventNotFoundException("Event not found: " + eventId));

        return EventResponse.from(event);
    }

    public List<EventResponse> getEventsByAccount(String accountId) {
        String traceId = tracingService.getCurrentTraceId();
        log.info("Fetching events for account: {} with traceId: {}", accountId, traceId);

        List<Event> events = eventRepository.findByAccountIdOrderByEventTimestamp(accountId);
        return events.stream()
            .map(EventResponse::from)
            .collect(Collectors.toList());
    }

    private String serializeMetadata(Object metadata) {
        if (metadata == null) {
            return null;
        }
        try {
            return objectMapper.writeValueAsString(metadata);
        } catch (Exception e) {
            log.error("Failed to serialize metadata", e);
            return null;
        }
    }

    public static class EventNotFoundException extends RuntimeException {
        public EventNotFoundException(String message) {
            super(message);
        }
    }
}
