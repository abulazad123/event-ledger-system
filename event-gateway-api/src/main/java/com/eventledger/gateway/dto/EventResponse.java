package com.eventledger.gateway.dto;

import com.eventledger.gateway.model.Event;
import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Map;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class EventResponse {

    private String eventId;
    private String accountId;
    private String type;
    private BigDecimal amount;
    private String currency;
    private String eventTimestamp;
    private Map<String, Object> metadata;
    private String createdAt;
    private String traceId;
    private boolean duplicate;

    public static EventResponse from(Event event) {
        return EventResponse.builder()
            .eventId(event.getEventId())
            .accountId(event.getAccountId())
            .type(event.getType().name())
            .amount(event.getAmount())
            .currency(event.getCurrency())
            .eventTimestamp(event.getEventTimestamp().toString())
            .metadata(parseMetadata(event.getMetadata()))
            .createdAt(event.getCreatedAt().toString())
            .traceId(event.getTraceId())
            .duplicate(false)
            .build();
    }

    public static EventResponse duplicate(Event event) {
        EventResponse response = from(event);
        response.setDuplicate(true);
        return response;
    }

    private static Map<String, Object> parseMetadata(String metadata) {
        // Simplified - in production, use Jackson ObjectMapper
        return null;
    }
}
