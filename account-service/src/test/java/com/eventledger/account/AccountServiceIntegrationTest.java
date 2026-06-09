package com.eventledger.account;

import com.eventledger.account.dto.TransactionRequest;
import com.eventledger.account.dto.TransactionResponse;
import com.eventledger.account.model.Account;
import com.eventledger.account.repository.AccountRepository;
import com.eventledger.account.repository.TransactionRepository;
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

import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
public class AccountServiceIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private AccountRepository accountRepository;

    @Autowired
    private TransactionRepository transactionRepository;

    @BeforeEach
    public void setUp() {
        transactionRepository.deleteAll();
        accountRepository.deleteAll();
    }

    @Test
    public void testApplyTransaction_Credit() throws Exception {
        TransactionRequest request = createTransactionRequest("evt-001", "CREDIT", "100.00");

        mockMvc.perform(post("/accounts/acct-001/transactions")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.eventId").value("evt-001"))
            .andExpect(jsonPath("$.accountId").value("acct-001"))
            .andExpect(jsonPath("$.balance").value(100.00))
            .andExpect(jsonPath("$.status").value("SUCCESS"));
    }

    @Test
    public void testApplyTransaction_Debit() throws Exception {
        // First credit the account
        TransactionRequest credit = createTransactionRequest("evt-002", "CREDIT", "200.00");
        mockMvc.perform(post("/accounts/acct-002/transactions")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(credit)))
            .andExpect(status().isOk());

        // Then debit
        TransactionRequest debit = createTransactionRequest("evt-003", "DEBIT", "75.00");
        mockMvc.perform(post("/accounts/acct-002/transactions")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(debit)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.balance").value(125.00));
    }

    @Test
    public void testApplyTransaction_Idempotency() throws Exception {
        TransactionRequest request = createTransactionRequest("evt-004", "CREDIT", "50.00");

        // First request
        mockMvc.perform(post("/accounts/acct-003/transactions")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.balance").value(50.00))
            .andExpect(jsonPath("$.status").value("SUCCESS"));

        // Second request with same eventId
        mockMvc.perform(post("/accounts/acct-003/transactions")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.balance").value(50.00)) // Balance unchanged
            .andExpect(jsonPath("$.status").value("DUPLICATE"));
    }

    @Test
    public void testApplyTransaction_MultipleTransactions() throws Exception {
        String accountId = "acct-004";

        // Apply multiple transactions
        mockMvc.perform(post("/accounts/" + accountId + "/transactions")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(
                    createTransactionRequest("evt-005", "CREDIT", "100.00"))))
            .andExpect(status().isOk());

        mockMvc.perform(post("/accounts/" + accountId + "/transactions")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(
                    createTransactionRequest("evt-006", "CREDIT", "50.00"))))
            .andExpect(status().isOk());

        mockMvc.perform(post("/accounts/" + accountId + "/transactions")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(
                    createTransactionRequest("evt-007", "DEBIT", "30.00"))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.balance").value(120.00));
    }

    @Test
    public void testGetAccountBalance() throws Exception {
        String accountId = "acct-005";

        // Create transactions
        mockMvc.perform(post("/accounts/" + accountId + "/transactions")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(
                    createTransactionRequest("evt-008", "CREDIT", "250.00"))))
            .andExpect(status().isOk());

        // Get balance
        mockMvc.perform(get("/accounts/" + accountId + "/balance"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.accountId").value(accountId))
            .andExpect(jsonPath("$.balance").value(250.00))
            .andExpect(jsonPath("$.currency").value("USD"));
    }

    @Test
    public void testGetAccountDetails() throws Exception {
        String accountId = "acct-006";

        // Create transactions
        mockMvc.perform(post("/accounts/" + accountId + "/transactions")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(
                    createTransactionRequest("evt-009", "CREDIT", "100.00"))))
            .andExpect(status().isOk());

        // Get account details
        mockMvc.perform(get("/accounts/" + accountId))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.accountId").value(accountId))
            .andExpect(jsonPath("$.balance").value(100.00))
            .andExpect(jsonPath("$.recentTransactions", hasSize(greaterThan(0))));
    }

    @Test
    public void testGetAccountBalance_NotFound() throws Exception {
        mockMvc.perform(get("/accounts/non-existent/balance"))
            .andExpect(status().isNotFound());
    }

    @Test
    public void testTraceIdPropagation() throws Exception {
        TransactionRequest request = createTransactionRequest("evt-trace-001", "CREDIT", "100.00");
        String traceId = "test-trace-12345";

        mockMvc.perform(post("/accounts/acct-trace/transactions")
                .header("X-Trace-Id", traceId)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.traceId").value(traceId));
    }

    @Test
    public void testHealthEndpoint() throws Exception {
        mockMvc.perform(get("/health"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.status").value("UP"))
            .andExpect(jsonPath("$.service").value("account-service"))
            .andExpect(jsonPath("$.database").value("UP"));
    }

    private TransactionRequest createTransactionRequest(String eventId, String type, String amount) {
        return TransactionRequest.builder()
            .eventId(eventId)
            .type(type)
            .amount(new BigDecimal(amount))
            .currency("USD")
            .eventTimestamp(Instant.now().toString())
            .build();
    }
}
