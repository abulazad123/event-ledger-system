package com.eventledger.gateway.controller;

import com.eventledger.gateway.dto.EventRequest;
import com.eventledger.gateway.dto.EventResponse;
import com.eventledger.gateway.service.EventService;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import jakarta.validation.Valid;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/events")
@Slf4j
public class EventController {

    private final EventService eventService;
    private final Counter eventCreatedCounter;
    private final Counter eventDuplicateCounter;

    public EventController(EventService eventService, MeterRegistry meterRegistry) {
        this.eventService = eventService;
        this.eventCreatedCounter = Counter.builder("events.created")
            .description("Number of events created")
            .register(meterRegistry);
        this.eventDuplicateCounter = Counter.builder("events.duplicate")
            .description("Number of duplicate events received")
            .register(meterRegistry);
    }

    @PostMapping
    public ResponseEntity<EventResponse> createEvent(@Valid @RequestBody EventRequest request) {
        log.info("Received event creation request: {}", request.getEventId());
        
        EventResponse response = eventService.createEvent(request);
        
        if (response.isDuplicate()) {
            eventDuplicateCounter.increment();
            log.info("Duplicate event returned: {}", request.getEventId());
            return ResponseEntity.status(HttpStatus.OK).body(response);
        }
        
        eventCreatedCounter.increment();
        log.info("Event created successfully: {}", request.getEventId());
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @GetMapping("/{id}")
    public ResponseEntity<EventResponse> getEvent(@PathVariable("id") String eventId) {
        log.info("Fetching event: {}", eventId);
        EventResponse response = eventService.getEventById(eventId);
        return ResponseEntity.ok(response);
    }

    @GetMapping
    public ResponseEntity<List<EventResponse>> getEventsByAccount(
            @RequestParam("account") String accountId) {
        log.info("Fetching events for account: {}", accountId);
        List<EventResponse> events = eventService.getEventsByAccount(accountId);
        return ResponseEntity.ok(events);
    }
}
