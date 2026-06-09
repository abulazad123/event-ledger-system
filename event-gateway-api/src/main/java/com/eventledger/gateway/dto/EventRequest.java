package com.eventledger.gateway.dto;

import com.eventledger.gateway.model.Event;
import jakarta.validation.constraints.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.util.Map;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class EventRequest {

    @NotBlank(message = "Event ID is required")
    @Size(max = 100, message = "Event ID must not exceed 100 characters")
    private String eventId;

    @NotBlank(message = "Account ID is required")
    @Size(max = 100, message = "Account ID must not exceed 100 characters")
    private String accountId;

    @NotNull(message = "Event type is required")
    @Pattern(regexp = "CREDIT|DEBIT", message = "Type must be either CREDIT or DEBIT")
    private String type;

    @NotNull(message = "Amount is required")
    @DecimalMin(value = "0.01", message = "Amount must be greater than 0")
    @Digits(integer = 15, fraction = 4, message = "Amount format is invalid")
    private BigDecimal amount;

    @NotBlank(message = "Currency is required")
    @Size(min = 3, max = 3, message = "Currency must be a 3-letter code")
    private String currency;

    @NotBlank(message = "Event timestamp is required")
    private String eventTimestamp;

    private Map<String, Object> metadata;

    public Event.EventType getEventType() {
        return Event.EventType.valueOf(type);
    }
}
