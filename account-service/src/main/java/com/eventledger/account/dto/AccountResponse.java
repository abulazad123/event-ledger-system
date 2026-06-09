package com.eventledger.account.dto;

import com.eventledger.account.model.Account;
import com.eventledger.account.model.Transaction;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.util.List;
import java.util.stream.Collectors;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AccountResponse {

    private String accountId;
    private BigDecimal balance;
    private String currency;
    private String createdAt;
    private String updatedAt;
    private List<TransactionSummary> recentTransactions;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class TransactionSummary {
        private String eventId;
        private String type;
        private BigDecimal amount;
        private String eventTimestamp;
        private String processedAt;
    }

    public static AccountResponse from(Account account, int maxTransactions) {
        List<TransactionSummary> recentTxns = account.getTransactions().stream()
            .sorted((t1, t2) -> t2.getProcessedAt().compareTo(t1.getProcessedAt()))
            .limit(maxTransactions)
            .map(t -> TransactionSummary.builder()
                .eventId(t.getEventId())
                .type(t.getType().name())
                .amount(t.getAmount())
                .eventTimestamp(t.getEventTimestamp().toString())
                .processedAt(t.getProcessedAt().toString())
                .build())
            .collect(Collectors.toList());

        return AccountResponse.builder()
            .accountId(account.getAccountId())
            .balance(account.getBalance())
            .currency(account.getCurrency())
            .createdAt(account.getCreatedAt().toString())
            .updatedAt(account.getUpdatedAt().toString())
            .recentTransactions(recentTxns)
            .build();
    }
}
