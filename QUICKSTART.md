# Event Ledger - Quick Start Guide

## Start Services

```bash
# Using Docker Compose (recommended)
cd event-ledger-system
docker-compose up --build

# Manual startup
# Terminal 1: Account Service
cd account-service && mvn spring-boot:run

# Terminal 2: Event Gateway
cd event-gateway-api && mvn spring-boot:run
```

## Quick API Tests

```bash
# Create event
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

# Get event
curl http://localhost:8080/events/evt-001

# List events by account
curl "http://localhost:8080/events?account=acct-123"

# Check account balance
curl http://localhost:8081/accounts/acct-123/balance

# Health checks
curl http://localhost:8080/health
curl http://localhost:8081/health
```

## Run Tests

```bash
# Event Gateway tests
cd event-gateway-api && mvn test

# Account Service tests
cd account-service && mvn test
```

## Key Endpoints

| Service | Method | Endpoint | Description |
|---------|--------|----------|-------------|
| Gateway | POST | `/events` | Submit transaction event |
| Gateway | GET | `/events/{id}` | Get event by ID |
| Gateway | GET | `/events?account={id}` | List events for account |
| Gateway | GET | `/health` | Health check |
| Account | POST | `/accounts/{id}/transactions` | Apply transaction |
| Account | GET | `/accounts/{id}/balance` | Get balance |
| Account | GET | `/accounts/{id}` | Get account details |
| Account | GET | `/health` | Health check |

## Ports

- **Event Gateway API**: 8080
- **Account Service**: 8081

## Key Features Demonstrated

✅ Idempotency (duplicate eventId handling)  
✅ Out-of-order tolerance (chronological ordering)  
✅ Distributed tracing (trace ID propagation)  
✅ Circuit breaker (resilience pattern)  
✅ Graceful degradation  
✅ Structured logging  
✅ Custom metrics  
✅ Comprehensive tests

See [README.md](README.md) for complete documentation.
