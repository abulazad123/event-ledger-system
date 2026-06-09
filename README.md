# Event Ledger System

A distributed microservices system for processing financial transaction events with idempotency, out-of-order tolerance, distributed tracing, and resilience patterns.

## Architecture Overview

The Event Ledger system consists of two independently deployable microservices:

```
┌─────────────────────────────────────────────────────────┐
│                    Client/Browser                        │
└─────────────────────┬───────────────────────────────────┘
                      │ REST API
                      ▼
┌─────────────────────────────────────────────────────────┐
│               Event Gateway API (Port 8080)              │
│  ┌────────────────────────────────────────────────────┐ │
│  │ • Event ingestion & validation                     │ │
│  │ • Idempotency enforcement                          │ │
│  │ • Trace ID generation & propagation                │ │
│  │ • Circuit breaker for Account Service calls        │ │
│  │ • H2 in-memory database (events)                   │ │
│  └────────────────────────────────────────────────────┘ │
└─────────────────────┬───────────────────────────────────┘
                      │ REST (synchronous)
                      │ with trace ID propagation
                      ▼
┌─────────────────────────────────────────────────────────┐
│             Account Service (Port 8081)                  │
│  ┌────────────────────────────────────────────────────┐ │
│  │ • Account balance management                       │ │
│  │ • Transaction processing                           │ │
│  │ • Trace ID extraction from headers                 │ │
│  │ • H2 in-memory database (accounts & transactions)  │ │
│  └────────────────────────────────────────────────────┘ │
└─────────────────────────────────────────────────────────┘
```

### Service Responsibilities

#### Event Gateway API (Public-Facing)
- **Entry point** for all client requests
- **Validates** transaction event payloads
- **Enforces idempotency** - prevents duplicate event processing
- **Stores** event records in local database
- **Calls** Account Service to apply transactions
- **Generates** trace IDs for distributed tracing
- **Implements** circuit breaker pattern for resilience

#### Account Service (Internal)
- **Manages** account state and balances
- **Processes** transactions (CREDIT/DEBIT)
- **Maintains** transaction history
- **Receives** trace IDs from Gateway via HTTP headers
- **Returns** account balance information

### Key Features

✅ **Idempotency**: Same `eventId` submitted multiple times creates only one event  
✅ **Out-of-Order Tolerance**: Events listed chronologically by `eventTimestamp` regardless of arrival order  
✅ **Distributed Tracing**: Trace ID flows from Gateway → Account Service  
✅ **Circuit Breaker**: Gateway fails fast when Account Service is unavailable  
✅ **Graceful Degradation**: Event queries work even when Account Service is down  
✅ **Health Checks**: Both services expose `/health` endpoints  
✅ **Structured Logging**: JSON logs with trace IDs  
✅ **Metrics**: Custom metrics via Micrometer  
✅ **Automated Tests**: Comprehensive test coverage including resilience testing

---

## Prerequisites

- **Java 17** or higher
- **Maven 3.6+** 
- **Docker** and **Docker Compose** (optional, for containerized deployment)
- **curl** or **Postman** (for API testing)

---

## Quick Start

### Option 1: Using Docker Compose (Recommended)

```bash
# Navigate to project directory
cd event-ledger-system

# Build and start both services
docker-compose up --build

# Services will be available at:
# - Event Gateway API: http://localhost:8080
# - Account Service: http://localhost:8081
```

### Option 2: Manual Startup

#### Terminal 1 - Start Account Service
```bash
cd account-service
mvn clean install
mvn spring-boot:run

# Account Service starts on http://localhost:8081
```

#### Terminal 2 - Start Event Gateway API
```bash
cd event-gateway-api
mvn clean install
mvn spring-boot:run

# Event Gateway starts on http://localhost:8080
```

### Verify Services are Running

```bash
# Check Event Gateway health
curl http://localhost:8080/health

# Check Account Service health
curl http://localhost:8081/health
```

Expected response:
```json
{
  "status": "UP",
  "service": "event-gateway-api",
  "timestamp": 1746550000000,
  "database": "UP",
  "accountServiceCircuitBreaker": "CLOSED"
}
```

---

## API Usage Examples

### 1. Create a Transaction Event (CREDIT)

```bash
curl -X POST http://localhost:8080/events \
  -H "Content-Type: application/json" \
  -d '{
    "eventId": "evt-001",
    "accountId": "acct-123",
    "type": "CREDIT",
    "amount": 150.00,
    "currency": "USD",
    "eventTimestamp": "2026-05-15T14:02:11Z",
    "metadata": {
      "source": "mainframe-batch",
      "batchId": "B-9042"
    }
  }'
```

**Response (201 Created):**
```json
{
  "eventId": "evt-001",
  "accountId": "acct-123",
  "type": "CREDIT",
  "amount": 150.00,
  "currency": "USD",
  "eventTimestamp": "2026-05-15T14:02:11Z",
  "createdAt": "2026-06-09T12:00:00Z",
  "traceId": "a1b2c3d4-e5f6-7890-abcd-ef1234567890",
  "duplicate": false
}
```

### 2. Submit Duplicate Event (Idempotency Test)

```bash
# Submit the same event again (same eventId)
curl -X POST http://localhost:8080/events \
  -H "Content-Type: application/json" \
  -d '{
    "eventId": "evt-001",
    "accountId": "acct-123",
    "type": "CREDIT",
    "amount": 150.00,
    "currency": "USD",
    "eventTimestamp": "2026-05-15T14:02:11Z"
  }'
```

**Response (200 OK):**
```json
{
  "eventId": "evt-001",
  "accountId": "acct-123",
  "type": "CREDIT",
  "amount": 150.00,
  "currency": "USD",
  "eventTimestamp": "2026-05-15T14:02:11Z",
  "createdAt": "2026-06-09T12:00:00Z",
  "traceId": "a1b2c3d4-e5f6-7890-abcd-ef1234567890",
  "duplicate": true
}
```

### 3. Create DEBIT Event

```bash
curl -X POST http://localhost:8080/events \
  -H "Content-Type: application/json" \
  -d '{
    "eventId": "evt-002",
    "accountId": "acct-123",
    "type": "DEBIT",
    "amount": 50.00,
    "currency": "USD",
    "eventTimestamp": "2026-05-15T15:30:00Z"
  }'
```

### 4. Get Single Event by ID

```bash
curl http://localhost:8080/events/evt-001
```

### 5. List All Events for an Account (Ordered by Timestamp)

```bash
curl "http://localhost:8080/events?account=acct-123"
```

**Response:**
```json
[
  {
    "eventId": "evt-001",
    "accountId": "acct-123",
    "type": "CREDIT",
    "amount": 150.00,
    "eventTimestamp": "2026-05-15T14:02:11Z"
  },
  {
    "eventId": "evt-002",
    "accountId": "acct-123",
    "type": "DEBIT",
    "amount": 50.00,
    "eventTimestamp": "2026-05-15T15:30:00Z"
  }
]
```

### 6. Get Account Balance (via Account Service)

```bash
curl http://localhost:8081/accounts/acct-123/balance
```

**Response:**
```json
{
  "accountId": "acct-123",
  "balance": 100.00,
  "currency": "USD",
  "createdAt": "2026-06-09T12:00:00Z",
  "updatedAt": "2026-06-09T12:05:00Z"
}
```

### 7. Get Account Details with Transaction History

```bash
curl http://localhost:8081/accounts/acct-123
```

---

## Out-of-Order Event Handling

The system correctly handles events that arrive out of chronological order:

```bash
# Submit event with later timestamp first
curl -X POST http://localhost:8080/events \
  -H "Content-Type: application/json" \
  -d '{
    "eventId": "evt-100",
    "accountId": "acct-456",
    "type": "CREDIT",
    "amount": 200.00,
    "currency": "USD",
    "eventTimestamp": "2026-05-15T16:00:00Z"
  }'

# Submit event with earlier timestamp
curl -X POST http://localhost:8080/events \
  -H "Content-Type: application/json" \
  -d '{
    "eventId": "evt-101",
    "accountId": "acct-456",
    "type": "DEBIT",
    "amount": 50.00,
    "currency": "USD",
    "eventTimestamp": "2026-05-15T15:00:00Z"
  }'

# Retrieve events - they will be ordered by eventTimestamp
curl "http://localhost:8080/events?account=acct-456"
```

**Response (ordered by eventTimestamp):**
```json
[
  {
    "eventId": "evt-101",
    "eventTimestamp": "2026-05-15T15:00:00Z",
    "type": "DEBIT",
    "amount": 50.00
  },
  {
    "eventId": "evt-100",
    "eventTimestamp": "2026-05-15T16:00:00Z",
    "type": "CREDIT",
    "amount": 200.00
  }
]
```

**Note:** Balance is always computed correctly as `SUM(CREDITS) - SUM(DEBITS)` regardless of arrival order.

---

## Distributed Tracing

Trace IDs flow through the entire system for debugging and observability.

### Automatic Trace ID Generation

```bash
# Gateway generates trace ID if not provided
curl -X POST http://localhost:8080/events \
  -H "Content-Type: application/json" \
  -d '{
    "eventId": "evt-trace-001",
    "accountId": "acct-789",
    "type": "CREDIT",
    "amount": 100.00,
    "currency": "USD",
    "eventTimestamp": "2026-05-15T14:00:00Z"
  }'
```

**Response includes trace ID:**
```json
{
  "eventId": "evt-trace-001",
  "traceId": "auto-generated-uuid",
  ...
}
```

### Custom Trace ID

```bash
# Provide your own trace ID
curl -X POST http://localhost:8080/events \
  -H "Content-Type: application/json" \
  -H "X-Trace-Id: my-custom-trace-12345" \
  -d '{
    "eventId": "evt-trace-002",
    "accountId": "acct-789",
    "type": "CREDIT",
    "amount": 50.00,
    "currency": "USD",
    "eventTimestamp": "2026-05-15T14:05:00Z"
  }'
```

### Trace ID in Logs

Both services log the trace ID:

**Event Gateway logs:**
```
2026-06-09 12:00:00 [http-nio-8080-exec-1] INFO  c.e.g.service.EventService - TraceId:my-custom-trace-12345 - Processing event: evt-trace-002
2026-06-09 12:00:01 [http-nio-8080-exec-1] INFO  c.e.g.client.AccountServiceClient - TraceId:my-custom-trace-12345 - Calling Account Service
```

**Account Service logs:**
```
2026-06-09 12:00:01 [http-nio-8081-exec-1] INFO  c.e.a.controller.AccountController - TraceId:my-custom-trace-12345 - Received transaction request
2026-06-09 12:00:01 [http-nio-8081-exec-1] INFO  c.e.a.service.AccountService - TraceId:my-custom-trace-12345 - Transaction applied successfully
```

---

## Resilience and Fault Tolerance

### Circuit Breaker Pattern

The Event Gateway implements a **Circuit Breaker** to protect against Account Service failures.

#### Configuration

```yaml
resilience4j:
  circuitbreaker:
    instances:
      accountService:
        slidingWindowSize: 10
        minimumNumberOfCalls: 5
        failureRateThreshold: 50
        waitDurationInOpenState: 10s
```

#### Behavior

1. **CLOSED (Normal)**: Requests pass through to Account Service
2. **OPEN (Failing)**: After 50% failure rate, circuit opens and requests fail fast
3. **HALF_OPEN (Testing)**: After 10 seconds, circuit allows limited requests to test recovery

### Testing Circuit Breaker

```bash
# Stop Account Service to simulate failure
docker stop account-service

# Submit event - circuit will eventually open
curl -X POST http://localhost:8080/events \
  -H "Content-Type: application/json" \
  -d '{
    "eventId": "evt-cb-001",
    "accountId": "acct-999",
    "type": "CREDIT",
    "amount": 100.00,
    "currency": "USD",
    "eventTimestamp": "2026-05-15T14:00:00Z"
  }'
```

**Response (event still created, but Account Service not called):**
```json
{
  "eventId": "evt-cb-001",
  "accountId": "acct-999",
  "type": "CREDIT",
  "amount": 100.00,
  "createdAt": "2026-06-09T12:00:00Z",
  "traceId": "...",
  "duplicate": false
}
```

### Graceful Degradation

When Account Service is unavailable:

✅ **POST /events** - Events are still saved locally (idempotency preserved)  
✅ **GET /events/{id}** - Works (reads from Gateway's database)  
✅ **GET /events?account=...** - Works (reads from Gateway's database)  
❌ **GET /accounts/{id}/balance** - Returns 503 (requires Account Service)

### Check Circuit Breaker Status

```bash
curl http://localhost:8080/health
```

**Response:**
```json
{
  "status": "UP",
  "service": "event-gateway-api",
  "timestamp": 1746550000000,
  "database": "UP",
  "accountServiceCircuitBreaker": "OPEN"
}
```

---

## Running Tests

### Run All Tests

```bash
# Event Gateway tests
cd event-gateway-api
mvn test

# Account Service tests
cd account-service
mvn test
```

### Test Coverage

#### Event Gateway Tests
- ✅ Event creation
- ✅ Idempotency (duplicate event detection)
- ✅ Out-of-order event handling
- ✅ Validation (missing fields, invalid amounts, invalid types)
- ✅ Event retrieval by ID
- ✅ Event listing by account
- ✅ Trace ID generation and propagation
- ✅ Circuit breaker behavior
- ✅ Fallback mechanism
- ✅ Health check

#### Account Service Tests
- ✅ Transaction application (CREDIT/DEBIT)
- ✅ Balance calculation
- ✅ Idempotency (duplicate transaction detection)
- ✅ Multiple transactions
- ✅ Account creation
- ✅ Account balance retrieval
- ✅ Account details with transaction history
- ✅ Trace ID extraction from headers
- ✅ Health check

### Run Specific Test

```bash
cd event-gateway-api
mvn test -Dtest=ResilienceTest#testCircuitBreaker_OpensAfterFailures
```

---

## Validation and Error Handling

### Required Fields

All fields marked as required in the Event payload are validated:

```bash
# Missing required field
curl -X POST http://localhost:8080/events \
  -H "Content-Type: application/json" \
  -d '{
    "eventId": "evt-invalid",
    "accountId": "acct-123"
  }'
```

**Response (400 Bad Request):**
```json
{
  "error": "Validation failed",
  "fields": {
    "type": "Event type is required",
    "amount": "Amount is required",
    "currency": "Currency is required",
    "eventTimestamp": "Event timestamp is required"
  }
}
```

### Invalid Amount

```bash
curl -X POST http://localhost:8080/events \
  -H "Content-Type: application/json" \
  -d '{
    "eventId": "evt-invalid-2",
    "accountId": "acct-123",
    "type": "CREDIT",
    "amount": 0,
    "currency": "USD",
    "eventTimestamp": "2026-05-15T14:00:00Z"
  }'
```

**Response (400 Bad Request):**
```json
{
  "error": "Validation failed",
  "fields": {
    "amount": "Amount must be greater than 0"
  }
}
```

### Invalid Event Type

```bash
curl -X POST http://localhost:8080/events \
  -H "Content-Type: application/json" \
  -d '{
    "eventId": "evt-invalid-3",
    "accountId": "acct-123",
    "type": "WITHDRAW",
    "amount": 100.00,
    "currency": "USD",
    "eventTimestamp": "2026-05-15T14:00:00Z"
  }'
```

**Response (400 Bad Request):**
```json
{
  "error": "Validation failed",
  "fields": {
    "type": "Type must be either CREDIT or DEBIT"
  }
}
```

### Event Not Found

```bash
curl http://localhost:8080/events/non-existent-id
```

**Response (404 Not Found):**
```json
{
  "error": "Event not found: non-existent-id"
}
```

---

## Observability

### Metrics

Both services expose Prometheus-compatible metrics:

```bash
# Event Gateway metrics
curl http://localhost:8080/actuator/metrics

# Account Service metrics
curl http://localhost:8081/actuator/metrics
```

**Custom Metrics:**
- `events.created` - Counter for successfully created events
- `events.duplicate` - Counter for duplicate events received
- `transactions.processed` - Counter for transactions processed

**View specific metric:**
```bash
curl http://localhost:8080/actuator/metrics/events.created
```

### Circuit Breaker Metrics

```bash
curl http://localhost:8080/actuator/circuitbreakers
curl http://localhost:8080/actuator/circuitbreakerevents
```

### Structured Logging

Logs are structured with trace IDs for correlation:

```json
{
  "timestamp": "2026-06-09T12:00:00",
  "level": "INFO",
  "thread": "http-nio-8080-exec-1",
  "logger": "com.eventledger.gateway.service.EventService",
  "traceId": "a1b2c3d4-e5f6-7890-abcd-ef1234567890",
  "message": "Processing event: evt-001 for account: acct-123"
}
```

---

## Database Access

Both services use H2 in-memory databases with web consoles:

### Event Gateway Database
```
URL: http://localhost:8080/h2-console
JDBC URL: jdbc:h2:mem:eventdb
Username: sa
Password: (leave empty)
```

### Account Service Database
```
URL: http://localhost:8081/h2-console
JDBC URL: jdbc:h2:mem:accountdb
Username: sa
Password: (leave empty)
```

**Tables:**
- Event Gateway: `events`
- Account Service: `accounts`, `transactions`

---

## Technology Stack

| Component | Technology |
|-----------|------------|
| **Language** | Java 17 |
| **Framework** | Spring Boot 3.2.5 |
| **Database** | H2 (in-memory) |
| **Resilience** | Resilience4j (Circuit Breaker, Time Limiter) |
| **Metrics** | Micrometer + Prometheus |
| **Tracing** | OpenTelemetry |
| **Build Tool** | Maven |
| **Containerization** | Docker + Docker Compose |
| **Testing** | JUnit 5, Spring Test, MockMvc, Mockito |

---

## Design Decisions and Trade-offs

### 1. Circuit Breaker Choice

**Decision:** Implemented Circuit Breaker pattern using Resilience4j

**Rationale:**
- Prevents cascading failures when Account Service is down
- Fails fast rather than wasting resources on repeated failed calls
- Allows Gateway to continue accepting events even when Account Service is unavailable
- Provides automatic recovery testing via half-open state

**Alternative Considered:** Bulkhead pattern
- Would isolate thread pools but doesn't prevent failed calls
- Circuit breaker provides better fail-fast behavior

### 2. Synchronous Communication

**Decision:** REST synchronous calls between services

**Rationale:**
- Simpler to implement and debug
- Meets requirement for immediate consistency
- Circuit breaker handles failures gracefully

**Trade-off:**
- Not as scalable as async messaging
- Account Service becomes a dependency for event processing
- **Mitigation:** Circuit breaker ensures Gateway remains available

### 3. In-Memory Databases

**Decision:** Each service has its own H2 in-memory database

**Rationale:**
- Meets requirement for independent services
- No shared database coupling
- Fast for MVP and testing
- Easy setup with no external dependencies

**Trade-off:**
- Data lost on restart
- Not production-ready
- **Production Alternative:** PostgreSQL or MySQL with separate instances

### 4. Idempotency Implementation

**Decision:** Idempotency enforced at both Gateway and Account Service levels

**Rationale:**
- Gateway level: Prevents duplicate events in event log
- Account Service level: Prevents duplicate balance updates
- Defense in depth approach

### 5. Trace ID Propagation

**Decision:** Custom trace ID in HTTP headers (`X-Trace-Id`)

**Rationale:**
- Simple to implement
- Works with standard HTTP
- Easy to debug in logs and responses
- Can be upgraded to OpenTelemetry later

---

## Future Enhancements (Bonus Features)

### Implemented in This MVP
✅ Circuit Breaker  
✅ Distributed Tracing  
✅ Structured Logging  
✅ Custom Metrics  
✅ Docker Compose  
✅ Comprehensive Tests

### Not Implemented (Future Work)
- [ ] OpenTelemetry Collector + Jaeger/Zipkin visualization
- [ ] Prometheus metrics endpoint integration
- [ ] Retry with exponential backoff + jitter
- [ ] Rate limiting on Gateway
- [ ] Contract tests (Pact)
- [ ] Async fallback queue (process events when Account Service recovers)
- [ ] Persistent databases (PostgreSQL)
- [ ] API Gateway (Kong/NGINX)
- [ ] Kubernetes deployment

---

## Troubleshooting

### Issue: Connection refused to Account Service

**Symptom:**
```
java.net.ConnectException: Connection refused
```

**Solution:**
1. Verify Account Service is running:
   ```bash
   curl http://localhost:8081/health
   ```
2. Check Docker network if using containers:
   ```bash
   docker network inspect event-ledger-system_event-ledger-network
   ```

### Issue: Circuit breaker is OPEN

**Symptom:**
```json
{
  "accountServiceCircuitBreaker": "OPEN"
}
```

**Solution:**
1. Restart Account Service
2. Wait 10 seconds for circuit to transition to HALF_OPEN
3. Send a successful request to close the circuit

### Issue: Duplicate events not detected

**Symptom:** Same eventId creates multiple events

**Solution:**
1. Check database constraints:
   ```sql
   SELECT * FROM events WHERE event_id = 'evt-001';
   ```
2. Verify unique index on `event_id` column

### Issue: Events returned out of order

**Symptom:** Events not sorted by eventTimestamp

**Solution:**
1. Verify `eventTimestamp` is valid ISO-8601 format
2. Check query includes `ORDER BY eventTimestamp`

---

## Contact and Support

For questions or issues:
- Review test cases for usage examples
- Check logs with trace ID for debugging
- Consult API endpoints section for expected behavior

---

## License

This project is created as a design exercise MVP.

---

**Built with ❤️ using Spring Boot, Resilience4j, and distributed systems best practices.**
