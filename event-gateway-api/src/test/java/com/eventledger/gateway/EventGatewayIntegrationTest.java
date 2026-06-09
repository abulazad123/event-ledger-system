package com.eventledger.gateway;

import com.eventledger.gateway.dto.EventRequest;
import com.eventledger.gateway.dto.EventResponse;
import com.eventledger.gateway.repository.EventRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;

import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
public class EventGatewayIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private EventRepository eventRepository;

    @BeforeEach
    public void setUp() {
        eventRepository.deleteAll();
    }

    @Test
    public void testCreateEvent_Success() throws Exception {
        EventRequest request = createEventRequest("evt-001", "acct-123", "CREDIT", "100.50");

        mockMvc.perform(post("/events")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request)))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.eventId").value("evt-001"))
            .andExpect(jsonPath("$.accountId").value("acct-123"))
            .andExpect(jsonPath("$.type").value("CREDIT"))
            .andExpect(jsonPath("$.amount").value(100.50))
            .andExpect(jsonPath("$.duplicate").value(false))
            .andExpect(jsonPath("$.traceId").isNotEmpty());
    }

    @Test
    public void testCreateEvent_Idempotency() throws Exception {
        EventRequest request = createEventRequest("evt-002", "acct-123", "CREDIT", "50.00");

        // First request - should create
        mockMvc.perform(post("/events")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request)))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.duplicate").value(false));

        // Second request with same eventId - should return duplicate
        mockMvc.perform(post("/events")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.eventId").value("evt-002"))
            .andExpect(jsonPath("$.duplicate").value(true));
    }

    @Test
    public void testCreateEvent_OutOfOrder() throws Exception {
        // Create events out of chronological order
        EventRequest event1 = createEventRequest("evt-003", "acct-456", "CREDIT", "100.00");
        event1.setEventTimestamp(Instant.parse("2026-05-15T14:00:00Z").toString());

        EventRequest event2 = createEventRequest("evt-004", "acct-456", "DEBIT", "50.00");
        event2.setEventTimestamp(Instant.parse("2026-05-15T13:00:00Z").toString());

        // Submit later event first
        mockMvc.perform(post("/events")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(event1)))
            .andExpect(status().isCreated());

        // Submit earlier event
        mockMvc.perform(post("/events")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(event2)))
            .andExpect(status().isCreated());

        // Verify events are returned in chronological order
        mockMvc.perform(get("/events")
                .param("account", "acct-456"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[0].eventId").value("evt-004")) // Earlier timestamp first
            .andExpect(jsonPath("$[1].eventId").value("evt-003"));
    }

    @Test
    public void testCreateEvent_Validation_MissingFields() throws Exception {
        EventRequest request = new EventRequest();
        request.setEventId("evt-005");
        // Missing required fields

        mockMvc.perform(post("/events")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request)))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.error").value("Validation failed"));
    }

    @Test
    public void testCreateEvent_Validation_InvalidAmount() throws Exception {
        EventRequest request = createEventRequest("evt-006", "acct-123", "CREDIT", "0");

        mockMvc.perform(post("/events")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request)))
            .andExpect(status().isBadRequest());
    }

    @Test
    public void testCreateEvent_Validation_InvalidType() throws Exception {
        EventRequest request = createEventRequest("evt-007", "acct-123", "INVALID", "100.00");

        mockMvc.perform(post("/events")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request)))
            .andExpect(status().isBadRequest());
    }

    @Test
    public void testGetEventById_Success() throws Exception {
        EventRequest request = createEventRequest("evt-008", "acct-789", "DEBIT", "75.25");

        // Create event
        mockMvc.perform(post("/events")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request)))
            .andExpect(status().isCreated());

        // Retrieve event
        mockMvc.perform(get("/events/evt-008"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.eventId").value("evt-008"))
            .andExpect(jsonPath("$.accountId").value("acct-789"))
            .andExpect(jsonPath("$.amount").value(75.25));
    }

    @Test
    public void testGetEventById_NotFound() throws Exception {
        mockMvc.perform(get("/events/non-existent"))
            .andExpect(status().isNotFound());
    }

    @Test
    public void testGetEventsByAccount() throws Exception {
        // Create multiple events for same account
        for (int i = 0; i < 3; i++) {
            EventRequest request = createEventRequest("evt-" + (100 + i), "acct-999", 
                i % 2 == 0 ? "CREDIT" : "DEBIT", "50.00");
            mockMvc.perform(post("/events")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated());
        }

        // Retrieve all events for account
        mockMvc.perform(get("/events")
                .param("account", "acct-999"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$", hasSize(3)));
    }

    @Test
    public void testTraceIdPropagation() throws Exception {
        EventRequest request = createEventRequest("evt-trace-001", "acct-123", "CREDIT", "100.00");
        String traceId = "test-trace-12345";

        mockMvc.perform(post("/events")
                .header("X-Trace-Id", traceId)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request)))
            .andExpect(status().isCreated())
            .andExpect(header().string("X-Trace-Id", traceId))
            .andExpect(jsonPath("$.traceId").value(traceId));
    }

    @Test
    public void testHealthEndpoint() throws Exception {
        mockMvc.perform(get("/health"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.status").value("UP"))
            .andExpect(jsonPath("$.service").value("event-gateway-api"))
            .andExpect(jsonPath("$.database").value("UP"));
    }

    private EventRequest createEventRequest(String eventId, String accountId, 
                                             String type, String amount) {
        Map<String, Object> metadata = new HashMap<>();
        metadata.put("source", "test");
        
        return EventRequest.builder()
            .eventId(eventId)
            .accountId(accountId)
            .type(type)
            .amount(new BigDecimal(amount))
            .currency("USD")
            .eventTimestamp(Instant.now().toString())
            .metadata(metadata)
            .build();
    }
}
