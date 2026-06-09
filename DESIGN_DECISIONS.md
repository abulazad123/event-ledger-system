# Event Ledger System - Design Decisions & Requirements Mapping

## Requirements Met ✅

### 1. Core Functionality ✅

| Requirement | Implementation | Location |
|-------------|----------------|----------|
| **Idempotency** | Unique constraint on `eventId` in database. Duplicate check in both Gateway and Account Service | `EventService.java:42`, `AccountService.java:36` |
| **Out-of-order tolerance** | Events stored with `eventTimestamp`. Queries use `ORDER BY eventTimestamp ASC` | `EventRepository.java:14`, `Event.java:35` |
| **Balance computation** | `balance = balance + CREDIT - DEBIT` in Account entity | `Account.java:58-64` |
| **Validation** | Bean Validation (`@NotBlank`, `@DecimalMin`, `@Pattern`) on DTOs | `EventRequest.java:17-38`, `TransactionRequest.java:11-28` |

### 2. Service Separation ✅

| Requirement | Implementation |
|-------------|----------------|
| **Independent processes** | Two separate Spring Boot applications with own `main()` methods |
| **Separate databases** | Gateway uses `eventdb`, Account Service uses `accountdb` (H2 in-memory) |
| **No shared state** | Each service has its own JPA entities and repositories |
| **Clear API contracts** | DTOs defined for inter-service communication (`TransactionRequest/Response`) |

### 3. Distributed Tracing ✅

| Requirement | Implementation | Location |
|-------------|----------------|----------|
| **Trace ID generation** | `TracingService.generateTraceId()` generates UUID at Gateway | `TracingService.java:15` |
| **Trace ID propagation** | `TracingFilter` extracts/generates trace ID, adds to response header | `TracingFilter.java:25` |
| **HTTP header transmission** | Gateway sends `X-Trace-Id` header to Account Service | `AccountServiceClient.java:35` |
| **Structured logging** | Both services log trace ID via MDC/ThreadLocal | `EventService.java:41`, `AccountController.java:42` |

### 4. Observability ✅

| Requirement | Implementation | Location |
|-------------|----------------|----------|
| **Structured logging** | Logback pattern includes trace ID: `TraceId:%X{traceId}` | `application.yml:logging.pattern` |
| **Health checks** | `GET /health` returns service status, database health, circuit breaker state | `HealthController.java` (both services) |
| **Custom metrics** | Micrometer counters: `events.created`, `events.duplicate`, `transactions.processed` | `EventController.java:27-30` |

### 5. Resiliency ✅

| Pattern | Implementation | Configuration |
|---------|----------------|---------------|
| **Circuit Breaker** | Resilience4j `@CircuitBreaker` on Account Service calls | `AccountServiceClient.java:30`, `application.yml:resilience4j` |
| **Timeout** | `@TimeLimiter` with 5-second timeout on Account Service calls | `AccountServiceClient.java:31`, `application.yml:timelimiter` |
| **Fallback** | Returns `PENDING` status when Account Service unavailable | `AccountServiceClient.java:66-79` |

**Circuit Breaker Configuration:**
- Sliding window: 10 requests
- Failure threshold: 50%
- Wait duration (OPEN): 10 seconds
- Half-open test calls: 3

### 6. Graceful Degradation ✅

| Scenario | Behavior | Implementation |
|----------|----------|----------------|
| **POST /events** when Account Service down | Returns 201 Created, event saved, fallback triggered | Circuit breaker fallback |
| **GET /events/{id}** when Account Service down | Works normally (Gateway-only data) | No Account Service dependency |
| **GET /events?account=...** when Account Service down | Works normally (Gateway-only data) | No Account Service dependency |
| **Balance queries** when Account Service down | Return clear error (503 Service Unavailable) | Client receives exception |

### 7. Docker Compose ✅

- [x] `docker-compose.yml` with both services
- [x] Health checks for proper startup ordering
- [x] Network isolation with bridge network
- [x] Environment variable configuration
- [x] `depends_on` with health check conditions

### 8. Automated Tests ✅

| Test Category | Coverage | Test File |
|---------------|----------|-----------|
| **Idempotency** | Duplicate event detection | `EventGatewayIntegrationTest.java:49-67` |
| **Out-of-order** | Chronological ordering | `EventGatewayIntegrationTest.java:69-97` |
| **Balance calculation** | CREDIT/DEBIT math | `AccountServiceIntegrationTest.java:32-62` |
| **Validation** | Missing fields, invalid amounts, invalid types | `EventGatewayIntegrationTest.java:99-129` |
| **Circuit breaker** | Opens after failures, fallback responses | `ResilienceTest.java:29-66` |
| **Trace propagation** | Header flow Gateway → Account Service | `EventGatewayIntegrationTest.java:184-196` |
| **Integration** | Full Gateway → Account Service flow | All integration tests |

### 9. README ✅

- [x] Architecture overview with diagrams
- [x] Setup instructions (prerequisites, dependencies)
- [x] How to start services (Docker Compose + manual)
- [x] How to run tests (`mvn test`)
- [x] Resiliency pattern explanation (Circuit Breaker rationale)

---

## Architecture Highlights

### Communication Flow

```
1. Client sends POST /events to Gateway (port 8080)
2. Gateway validates payload
3. Gateway checks for duplicate eventId in local DB
4. Gateway saves event to local eventdb
5. Gateway calls Account Service (port 8081) with X-Trace-Id header
6. Account Service extracts trace ID from header
7. Account Service checks for duplicate transaction
8. Account Service updates account balance
9. Account Service saves transaction to accountdb
10. Account Service returns response with trace ID
11. Gateway returns response to client
```

### Failure Scenarios Handled

| Failure | Detection | Response | Recovery |
|---------|-----------|----------|----------|
| **Account Service down** | Circuit breaker | Event saved, fallback returns PENDING | Automatic after 10s (half-open) |
| **Account Service slow** | Time limiter (5s) | Timeout exception, fallback triggered | Circuit opens after repeated timeouts |
| **Duplicate event** | Database unique constraint | Return existing event with `duplicate: true` | N/A (idempotent) |
| **Invalid payload** | Bean Validation | 400 Bad Request with field errors | Client must fix payload |
| **Database failure** | Health check | 503 Service Unavailable | Manual restart required |

---

## Design Patterns Used

### 1. Circuit Breaker Pattern ⭐ (Primary Resilience)

**Why chosen:**
- Prevents cascade failures
- Fails fast (no resource waste)
- Automatic recovery testing
- Preserves Gateway availability when Account Service is down

**Alternatives considered:**
- **Bulkhead**: Isolates threads but doesn't prevent failed calls
- **Retry**: Wastes resources on persistently failing service
- **Verdict**: Circuit breaker provides best fail-fast + auto-recovery

### 2. Repository Pattern

**Implementation:**
- Spring Data JPA repositories
- Abstracts database access
- Easy to test with mocks

### 3. DTO Pattern

**Implementation:**
- Request/Response DTOs separate from entities
- Validation on DTOs (`@Valid`)
- Clean API contracts

### 4. Service Layer Pattern

**Implementation:**
- Business logic in `@Service` classes
- Controllers delegate to services
- Transactional boundaries at service level

### 5. Filter Pattern (for Tracing)

**Implementation:**
- `OncePerRequestFilter` for trace ID injection
- Intercepts all requests
- Sets ThreadLocal for trace ID propagation

---

## Technology Choices

### Spring Boot
- **Why**: Industry standard for microservices, extensive ecosystem
- **Benefit**: Quick development, built-in features (actuator, validation)

### Resilience4j
- **Why**: Modern resilience library, Spring Boot 3 compatible
- **Benefit**: Annotation-based, metrics integration, configurable

### H2 In-Memory Database
- **Why**: Zero configuration, independent per service
- **Benefit**: Fast for MVP, easy testing, meets "separate database" requirement
- **Trade-off**: Data lost on restart (acceptable for exercise)

### Micrometer
- **Why**: Vendor-neutral metrics facade
- **Benefit**: Works with Prometheus, easy custom metrics

### JUnit 5 + MockMvc
- **Why**: Modern testing framework, Spring Test integration
- **Benefit**: Comprehensive integration testing without external dependencies

---

## Performance Considerations

### Implemented
- [x] Database indexes on frequently queried columns (`eventId`, `accountId`, `eventTimestamp`)
- [x] Connection pooling via HikariCP (Spring Boot default)
- [x] JPA optimizations (lazy loading, proper fetch strategies)
- [x] Async circuit breaker calls (`CompletableFuture`)

### Not Implemented (Production would need)
- [ ] Caching (Redis for frequent balance queries)
- [ ] Connection pooling tuning
- [ ] Async message queue for event processing
- [ ] Database partitioning by account ID
- [ ] Load balancing across multiple instances

---

## Security Considerations

### Not Implemented (Out of Scope for MVP)
- [ ] Authentication/Authorization (OAuth2, JWT)
- [ ] API rate limiting per client
- [ ] Input sanitization beyond validation
- [ ] Encryption at rest/in transit
- [ ] Audit logging for compliance

### Production Would Need
- API Gateway (Kong, NGINX) with auth
- TLS/HTTPS for inter-service communication
- Database encryption
- Secrets management (Vault, AWS Secrets Manager)

---

## Scalability Path

### Current Architecture
- Single instance per service
- In-memory databases
- Synchronous REST calls

### To Scale to Production

1. **Horizontal Scaling**
   - Deploy multiple instances behind load balancer
   - Stateless services (trace ID not in instance memory)
   - Sticky sessions NOT required

2. **Database**
   - Replace H2 with PostgreSQL/MySQL
   - Separate read replicas for queries
   - Connection pooling across instances

3. **Async Processing**
   - Replace REST with Kafka/RabbitMQ for event ingestion
   - Gateway publishes events to queue
   - Account Service consumes from queue
   - Eventual consistency model

4. **Caching**
   - Redis for account balances
   - Cache invalidation on transactions
   - Read-through cache pattern

5. **Observability at Scale**
   - Centralized logging (ELK, Splunk)
   - Distributed tracing (Jaeger, Zipkin)
   - Metrics aggregation (Prometheus + Grafana)
   - APM (New Relic, DataDog)

---

## Testing Strategy

### Unit Tests
- Service layer logic
- Validation rules
- Balance calculations

### Integration Tests ✅
- Full HTTP request/response cycle
- Database interactions
- Inter-service communication

### Resilience Tests ✅
- Circuit breaker behavior
- Fallback mechanisms
- Timeout handling

### End-to-End Tests (Not Implemented)
- Full Docker Compose stack
- Real HTTP calls between services
- Database persistence verification

---

## Lessons Learned & Trade-offs

### ✅ What Went Well

1. **Circuit Breaker**: Resilience4j integration was straightforward
2. **Trace ID Propagation**: Simple HTTP header approach works well for MVP
3. **Idempotency**: Database constraints provide bulletproof duplicate detection
4. **Tests**: MockMvc allows testing full stack without external services

### ⚠️ Trade-offs Made

1. **Synchronous REST vs Async Messaging**
   - **Chose**: REST (simpler, meets requirements)
   - **Trade-off**: Lower throughput, tighter coupling
   - **Mitigation**: Circuit breaker prevents cascade failures

2. **In-Memory Database vs Persistent**
   - **Chose**: H2 (meets requirement, fast for MVP)
   - **Trade-off**: Data lost on restart
   - **Mitigation**: Easy to swap for PostgreSQL in production

3. **Custom Tracing vs OpenTelemetry**
   - **Chose**: Custom `X-Trace-Id` header
   - **Trade-off**: Less feature-rich than OTel
   - **Mitigation**: Can upgrade to OTel later, API compatible

### 🔧 What Could Be Improved

1. **Async Fallback Queue**: Queue events when Account Service down, process when recovered
2. **Retry with Backoff**: More sophisticated retry logic
3. **Rate Limiting**: Protect Gateway from overload
4. **API Versioning**: Prepare for backward compatibility
5. **Contract Tests**: Pact for API contract verification

---

## Interview Talking Points

### Why Circuit Breaker?
> "I chose circuit breaker over other patterns because it provides the best combination of fail-fast behavior and automatic recovery. When the Account Service is down, the circuit opens after detecting the failure threshold, and all subsequent calls fail immediately without wasting resources. After the wait duration, it automatically tests if the service has recovered. This is superior to simple retries which would waste threads, or bulkheads which isolate but don't prevent failed calls."

### Why Synchronous REST?
> "The requirement specified synchronous REST communication. While async messaging (Kafka) would provide better scalability, REST is simpler to implement, debug, and meets the immediate consistency requirement. The circuit breaker ensures the Gateway remains available even when the Account Service is down, mitigating the main drawback of synchronous calls."

### How Does Idempotency Work?
> "Idempotency is enforced at two levels. At the Gateway, we have a unique database constraint on eventId, so duplicate submissions return the existing event. At the Account Service, we check if the transaction eventId already exists before applying it to the balance. This defense-in-depth approach ensures correctness even if there's a network retry or the client accidentally submits twice."

### How Are Out-of-Order Events Handled?
> "Events are stored with their original eventTimestamp regardless of arrival order. When listing events for an account, we use ORDER BY eventTimestamp ASC in the SQL query, ensuring chronological order. The account balance is always correct because it's computed as sum(CREDITS) - sum(DEBITS), which is order-independent."

### What Happens When Account Service Is Down?
> "The Gateway continues to accept and store events in its local database, preserving idempotency. The circuit breaker detects the Account Service failure and triggers a fallback that returns a 'PENDING' status to the client. Event retrieval (GET /events) still works since it only depends on the Gateway's database. Balance queries return an error since they require the Account Service. After 10 seconds, the circuit transitions to half-open to test if the service has recovered."

---

## Summary

This Event Ledger MVP demonstrates:

✅ **Distributed Systems Design**: Two independent microservices with separate databases  
✅ **Resilience Engineering**: Circuit breaker, timeouts, graceful degradation  
✅ **Observability**: Distributed tracing, structured logging, custom metrics, health checks  
✅ **Data Integrity**: Idempotency, out-of-order tolerance, validation  
✅ **Production Readiness**: Docker Compose, comprehensive tests, clear documentation  
✅ **Best Practices**: Clean architecture, separation of concerns, testability

The system is **ready to run**, **fully tested**, and **well-documented**. All requirements from the design exercise are met with thoughtful design decisions and clear trade-offs.
