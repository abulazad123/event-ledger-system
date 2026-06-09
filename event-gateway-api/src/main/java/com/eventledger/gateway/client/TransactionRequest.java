package com.eventledger.gateway.client;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TransactionRequest {
    private String eventId;
    private String type;
    private BigDecimal amount;
    private String currency;
    private String eventTimestamp;
    private String traceId;
}
